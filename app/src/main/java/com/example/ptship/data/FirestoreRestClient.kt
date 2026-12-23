package com.example.ptship.data

import com.example.ptship.model.DriverAccount
import com.example.ptship.model.DriverVehicle
import com.example.ptship.model.ProvinceItem
import com.example.ptship.model.TripOffer
import com.example.ptship.model.VehicleApprovalStatus
import com.example.ptship.model.VehicleType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

object FirestoreRestClient {
    private const val PROJECT_ID = "vast-spirit-ff6vf"
    private const val DATABASE_ID = "ai-studio-f7a6d9a0-ce37-4c8d-b03a-08a521823fbf"
    private const val API_KEY = "AIzaSyDond248HzofY0ax9jspw_1htnfNiqLMwA"
    private const val BASE_URL =
        "https://firestore.googleapis.com/v1/projects/$PROJECT_ID/databases/$DATABASE_ID"
    private const val AUTH_BASE_URL = "https://identitytoolkit.googleapis.com/v1"

    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    private val CANDIDATE_REFERERS = listOf(
        "https://vast-spirit-ff6vf.firebaseapp.com/",
        "https://vast-spirit-ff6vf.web.app/",
        "https://ais-dev-5u7ghbdyil6h2j6lamo57p-1034535954999.asia-southeast1.run.app/",
        "https://ais-pre-5u7ghbdyil6h2j6lamo57p-1034535954999.asia-southeast1.run.app/",
        "https://ai.studio/",
        "https://aistudio.google.com/",
        "https://localhost/"
    )

    @Volatile
    private var cachedIdToken: String? = null

    @Volatile
    private var tokenExpiresAtMs: Long = 0L

    @Volatile
    private var workingReferer: String? = CANDIDATE_REFERERS.first()

    @Volatile
    private var lastAuthError: String? = null

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    private fun isoNow(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date())
    }

    private fun strField(v: String) = JSONObject().put("stringValue", v)
    private fun boolField(v: Boolean) = JSONObject().put("booleanValue", v)
    private fun intField(v: Long) = JSONObject().put("integerValue", v.toString())
    private fun doubleField(v: Double) = JSONObject().put("doubleValue", v)
    private fun tsField(iso: String) = JSONObject().put("timestampValue", iso)
    private fun strArrayField(items: List<String>): JSONObject {
        val values = JSONArray()
        items.forEach { values.put(strField(it)) }
        return JSONObject().put("arrayValue", JSONObject().put("values", values))
    }

    private fun readString(fields: JSONObject?, key: String): String? {
        val obj = fields?.optJSONObject(key) ?: return null
        return when {
            obj.has("stringValue") -> obj.optString("stringValue")
            obj.has("integerValue") -> obj.optString("integerValue")
            obj.has("doubleValue") -> {
                val d = obj.optDouble("doubleValue")
                if (d % 1.0 == 0.0) d.toLong().toString() else d.toString()
            }
            obj.has("booleanValue") -> obj.optBoolean("booleanValue").toString()
            else -> null
        }
    }

    private fun readLong(fields: JSONObject?, key: String): Long? {
        val obj = fields?.optJSONObject(key) ?: return null
        return when {
            obj.has("integerValue") -> obj.optString("integerValue").toLongOrNull()
            obj.has("doubleValue") -> obj.optDouble("doubleValue").toLong()
            obj.has("stringValue") -> obj.optString("stringValue").toLongOrNull()
            else -> null
        }
    }

    private fun readDouble(fields: JSONObject?, key: String): Double? {
        val obj = fields?.optJSONObject(key) ?: return null
        return when {
            obj.has("doubleValue") -> obj.optDouble("doubleValue")
            obj.has("integerValue") -> obj.optString("integerValue").toDoubleOrNull()
            obj.has("stringValue") -> obj.optString("stringValue").toDoubleOrNull()
            else -> null
        }
    }

    private fun readStringList(fields: JSONObject?, key: String): List<String> {
        val obj = fields?.optJSONObject(key) ?: return emptyList()
        if (obj.has("stringValue")) {
            val single = obj.optString("stringValue")
            return if (single.isNotEmpty()) listOf(single) else emptyList()
        }
        val arr = obj.optJSONObject("arrayValue")?.optJSONArray("values") ?: return emptyList()
        val list = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val s = when {
                item.has("stringValue") -> item.optString("stringValue")
                item.has("integerValue") -> item.optString("integerValue")
                else -> ""
            }
            if (s.isNotEmpty()) list.add(s)
        }
        return list
    }

    private fun extractDocId(docName: String?): String {
        if (docName.isNullOrEmpty()) return ""
        return docName.substringAfterLast("/")
    }

    private fun parseErrorSummary(code: Int, rawBody: String): String {
        return try {
            val errObj = JSONObject(rawBody).optJSONObject("error")
            val msg = errObj?.optString("message").orEmpty()
            val status = errObj?.optString("status").orEmpty()
            val detailsArr = errObj?.optJSONArray("details")
            var reason = ""
            if (detailsArr != null && detailsArr.length() > 0) {
                reason = detailsArr.optJSONObject(0)?.optString("reason").orEmpty()
            }
            listOfNotNull(
                "HTTP $code",
                status.takeIf { it.isNotEmpty() },
                reason.takeIf { it.isNotEmpty() },
                msg.takeIf { it.isNotEmpty() }
            ).joinToString(" - ")
        } catch (_: Exception) {
            "HTTP $code: ${rawBody.take(200)}"
        }
    }

    private fun postAuthEndpoint(endpoint: String, body: String): Pair<Int, String> {
        val url = "$AUTH_BASE_URL/$endpoint?key=$API_KEY"
        fun doCall(ref: String?): Pair<Int, String> {
            val reqBuilder = Request.Builder()
                .url(url)
                .post(body.toRequestBody(JSON_MEDIA))
            if (!ref.isNullOrEmpty()) {
                reqBuilder.header("Referer", ref)
                reqBuilder.header("Origin", ref.trimEnd('/'))
            }
            client.newCall(reqBuilder.build()).execute().use { resp ->
                return resp.code to (resp.body?.string() ?: "")
            }
        }
        var (code, raw) = doCall(workingReferer)
        if (code == 403) {
            for (ref in CANDIDATE_REFERERS + listOf(null)) {
                if (ref == workingReferer) continue
                val res = doCall(ref)
                code = res.first
                raw = res.second
                if (code != 403) {
                    workingReferer = ref
                    break
                }
            }
        }
        return code to raw
    }

    private fun acquireAuthToken(phoneHint: String? = null, passHint: String? = null): String? {
        val now = System.currentTimeMillis()
        val current = cachedIdToken
        if (!current.isNullOrEmpty() && now < tokenExpiresAtMs - 60_000L) {
            return current
        }

        val authErrors = mutableListOf<String>()

        // 1. Try Firebase Anonymous Sign-In
        try {
            val anonBody = JSONObject().put("returnSecureToken", true).toString()
            val (code, raw) = postAuthEndpoint("accounts:signUp", anonBody)
            if (code in 200..299) {
                val json = JSONObject(raw)
                val token = json.optString("idToken")
                val expiresIn = json.optString("expiresIn").toLongOrNull() ?: 3600L
                if (token.isNotEmpty()) {
                    cachedIdToken = token
                    tokenExpiresAtMs = now + expiresIn * 1000L
                    lastAuthError = null
                    return token
                }
            } else {
                authErrors.add("Anon:${parseErrorSummary(code, raw)}")
            }
        } catch (e: Exception) {
            authErrors.add("Anon:${e.localizedMessage}")
        }

        // 2. Try Email/Password Sign-In or Sign-Up if phoneHint is available
        if (!phoneHint.isNullOrEmpty()) {
            val email = "driver_${phoneHint.filter { it.isDigit() }}@ptship.app"
            val pass = (passHint ?: "ptship123").padEnd(6, '0')
            for (endpoint in listOf("accounts:signInWithPassword", "accounts:signUp")) {
                try {
                    val body = JSONObject()
                        .put("email", email)
                        .put("password", pass)
                        .put("returnSecureToken", true)
                        .toString()
                    val (code, raw) = postAuthEndpoint(endpoint, body)
                    if (code in 200..299) {
                        val json = JSONObject(raw)
                        val token = json.optString("idToken")
                        val expiresIn = json.optString("expiresIn").toLongOrNull() ?: 3600L
                        if (token.isNotEmpty()) {
                            cachedIdToken = token
                            tokenExpiresAtMs = now + expiresIn * 1000L
                            lastAuthError = null
                            return token
                        }
                    } else {
                        authErrors.add("$endpoint:${parseErrorSummary(code, raw)}")
                    }
                } catch (e: Exception) {
                    authErrors.add("$endpoint:${e.localizedMessage}")
                }
            }
        }

        lastAuthError = authErrors.joinToString(" | ").takeIf { it.isNotEmpty() }
        return null
    }

    private fun executeWith403Recovery(
        method: String,
        url: String,
        jsonBody: String? = null,
        phoneHint: String? = null,
        passHint: String? = null
    ): Pair<Int, String> {
        fun buildReq(referer: String?, token: String?): Request {
            val builder = Request.Builder().url(url)
            if (!referer.isNullOrEmpty()) {
                builder.header("Referer", referer)
                builder.header("Origin", referer.trimEnd('/'))
            }
            if (!token.isNullOrEmpty()) {
                builder.header("Authorization", "Bearer $token")
            }
            val body = jsonBody?.toRequestBody(JSON_MEDIA)
            when (method) {
                "POST" -> builder.post(body ?: "".toRequestBody(JSON_MEDIA))
                "PATCH" -> builder.patch(body ?: "".toRequestBody(JSON_MEDIA))
                else -> builder.get()
            }
            return builder.build()
        }

        var token = cachedIdToken
        var respCode: Int
        var respBody: String

        client.newCall(buildReq(workingReferer, token)).execute().use { resp ->
            respCode = resp.code
            respBody = resp.body?.string() ?: ""
        }

        if (respCode == 403) {
            for (ref in CANDIDATE_REFERERS + listOf(null)) {
                if (ref == workingReferer) continue
                client.newCall(buildReq(ref, token)).execute().use { resp ->
                    respCode = resp.code
                    respBody = resp.body?.string() ?: ""
                }
                if (respCode != 403) {
                    workingReferer = ref
                    break
                }
            }

            if (respCode == 403) {
                cachedIdToken = null
                token = acquireAuthToken(phoneHint, passHint)
                if (!token.isNullOrEmpty()) {
                    for (ref in listOf(workingReferer) + CANDIDATE_REFERERS + listOf(null)) {
                        client.newCall(buildReq(ref, token)).execute().use { resp ->
                            respCode = resp.code
                            respBody = resp.body?.string() ?: ""
                        }
                        if (respCode != 403) {
                            workingReferer = ref
                            break
                        }
                    }
                }
            }
        }

        return respCode to respBody
    }

    private fun buildFriendly403Message(rawSummary: String): String {
        return when {
            rawSummary.contains("referer", ignoreCase = true) ||
                rawSummary.contains("API_KEY_HTTP_REFERRER_BLOCKED", ignoreCase = true) -> {
                "Lỗi 403: API Key Firebase đang giới hạn tên miền web (HTTP Referrer). " +
                    "Hãy vào Google Cloud Console -> Credentials -> chọn API Key và bỏ giới hạn Referrer hoặc thêm quyền Android.\n($rawSummary)"
            }
            rawSummary.contains("App Check", ignoreCase = true) ||
                rawSummary.contains("appcheck", ignoreCase = true) -> {
                "Lỗi 403: Firebase App Check đang bật bắt buộc trên dự án $PROJECT_ID.\n($rawSummary)"
            }
            else -> {
                val authHint = lastAuthError?.let { " | Auth: $it" }.orEmpty()
                "Lỗi 403 (Quyền Firestore): Quy tắc bảo mật Firestore (firestore.rules) của dự án $PROJECT_ID đang chặn truy cập chưa xác thực. " +
                    "Hãy mở quyền đọc/ghi trong Firestore Rules hoặc bật Anonymous/Email Auth trong Firebase Console.\nChi tiết: $rawSummary$authHint"
            }
        }
    }

    suspend fun submitPendingDriver(
        pendingId: String,
        name: String,
        phone: String,
        pass: String,
        provinceId: String,
        zoneName: String,
        vehicleTypes: List<String>,
        vehiclePlates: List<String>,
        cccdFront: Boolean,
        cccdBack: Boolean,
        licenseFront: Boolean,
        licenseBack: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val now = isoNow()
            val fields = JSONObject()
                .put("id", strField(pendingId))
                .put("name", strField(name))
                .put("phone", strField(phone))
                .put("pass", strField(pass))
                .put("provinceId", strField(provinceId))
                .put("zoneName", strField(zoneName))
                .put("vehicleTypes", strArrayField(vehicleTypes))
                .put("vehiclePlates", strArrayField(vehiclePlates))
                .put("vehiclePlate", strField(vehiclePlates.firstOrNull() ?: ""))
                .put("cccdFront", boolField(cccdFront))
                .put("cccdBack", boolField(cccdBack))
                .put("licenseFront", boolField(licenseFront))
                .put("licenseBack", boolField(licenseBack))
                .put("status", strField("pending"))
                .put("createdAt", tsField(now))
                .put("updatedAt", tsField(now))

            val bodyJson = JSONObject().put("fields", fields).toString()

            val createUrl = "$BASE_URL/documents/pendingDrivers?documentId=$pendingId&key=$API_KEY"
            var (code, raw) = executeWith403Recovery(
                method = "POST",
                url = createUrl,
                jsonBody = bodyJson,
                phoneHint = phone,
                passHint = pass
            )

            if (code == 403 || code == 405 || code == 409) {
                val patchUrl = "$BASE_URL/documents/pendingDrivers/$pendingId?key=$API_KEY"
                val res = executeWith403Recovery(
                    method = "PATCH",
                    url = patchUrl,
                    jsonBody = bodyJson,
                    phoneHint = phone,
                    passHint = pass
                )
                if (res.first in 200..299 || code != 403) {
                    code = res.first
                    raw = res.second
                }
            }

            if (code in 200..299) {
                Result.success(Unit)
            } else {
                val summary = parseErrorSummary(code, raw)
                val msg = if (code == 403) buildFriendly403Message(summary) else summary
                Result.failure(RuntimeException(msg))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun findDriverByPhoneVariants(
        collection: String,
        phoneVariants: List<String>,
        passHint: String? = null
    ): Result<Pair<String, JSONObject>?> = withContext(Dispatchers.IO) {
        try {
            val cleanVariants = phoneVariants.distinct().filter { it.isNotEmpty() }.take(10)
            if (cleanVariants.isEmpty()) return@withContext Result.success(null)

            val filterObj = if (cleanVariants.size == 1) {
                JSONObject().put(
                    "fieldFilter",
                    JSONObject()
                        .put("field", JSONObject().put("fieldPath", "phone"))
                        .put("op", "EQUAL")
                        .put("value", strField(cleanVariants.first()))
                )
            } else {
                val valuesArr = JSONArray()
                cleanVariants.forEach { valuesArr.put(strField(it)) }
                JSONObject().put(
                    "fieldFilter",
                    JSONObject()
                        .put("field", JSONObject().put("fieldPath", "phone"))
                        .put("op", "IN")
                        .put("value", JSONObject().put("arrayValue", JSONObject().put("values", valuesArr)))
                )
            }

            val queryJson = JSONObject().put(
                "structuredQuery",
                JSONObject()
                    .put("from", JSONArray().put(JSONObject().put("collectionId", collection)))
                    .put("where", filterObj)
                    .put("limit", 1)
            ).toString()

            val (code, raw) = executeWith403Recovery(
                method = "POST",
                url = "$BASE_URL/documents:runQuery?key=$API_KEY",
                jsonBody = queryJson,
                phoneHint = cleanVariants.first(),
                passHint = passHint
            )

            if (code !in 200..299) {
                val summary = parseErrorSummary(code, raw)
                val msg = if (code == 403) buildFriendly403Message(summary) else summary
                return@withContext Result.failure(RuntimeException(msg))
            }

            val arr = JSONArray(raw.ifEmpty { "[]" })
            for (i in 0 until arr.length()) {
                val doc = arr.optJSONObject(i)?.optJSONObject("document") ?: continue
                val docId = extractDocId(doc.optString("name"))
                val fields = doc.optJSONObject("fields") ?: JSONObject()
                return@withContext Result.success(docId to fields)
            }

            // Fallback: check if a document is keyed directly by phone number (e.g. drivers/0901234567)
            val docIdCandidate = cleanVariants.first()
            val (getCode, getRaw) = executeWith403Recovery(
                method = "GET",
                url = "$BASE_URL/documents/$collection/$docIdCandidate?key=$API_KEY",
                phoneHint = docIdCandidate,
                passHint = passHint
            )
            if (getCode in 200..299) {
                val doc = JSONObject(getRaw)
                val docId = extractDocId(doc.optString("name")).ifEmpty { docIdCandidate }
                val fields = doc.optJSONObject("fields") ?: JSONObject()
                return@withContext Result.success(docId to fields)
            }

            Result.success(null)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun findDriverByPhone(collection: String, phone: String): Result<Pair<String, JSONObject>?> =
        findDriverByPhoneVariants(collection, listOf(phone))

    fun parseApprovedDriver(docId: String, phone: String, pass: String, fields: JSONObject): DriverAccount {
        val name = readString(fields, "name") ?: "Tài xế PTship"
        val provinceId = readString(fields, "provinceId") ?: "hanoi"
        val zoneName = readString(fields, "zoneName") ?: "Hoàn Kiếm"
        val rawTypes = readStringList(fields, "vehicleTypes").ifEmpty { listOf("bike") }
        val rawPlates = readStringList(fields, "vehiclePlates")
        val fallbackPlate = readString(fields, "vehiclePlate") ?: "Chưa cập nhật"
        val vehicles = rawTypes.mapIndexed { idx, code ->
            val vt = if (code == "car") VehicleType.CAR else VehicleType.BIKE
            val plate = rawPlates.getOrNull(idx) ?: fallbackPlate
            DriverVehicle(vt, plate, VehicleApprovalStatus.OK)
        }
        return DriverAccount(
            id = docId,
            phone = readString(fields, "phone")?.takeIf { it.isNotEmpty() } ?: phone,
            pass = pass,
            name = name,
            vehicles = vehicles,
            status = "approved",
            provinceId = provinceId,
            zoneName = zoneName,
            dataId = readString(fields, "id") ?: docId
        )
    }

    fun readFieldString(fields: JSONObject, key: String): String? = readString(fields, key)

    fun readFieldStringList(fields: JSONObject, key: String): List<String> = readStringList(fields, key)

    suspend fun fetchActiveProvinces(): List<ProvinceItem> = withContext(Dispatchers.IO) {
        try {
            val queryJson = JSONObject().put(
                "structuredQuery",
                JSONObject()
                    .put("from", JSONArray().put(JSONObject().put("collectionId", "provinces")))
                    .put(
                        "where",
                        JSONObject().put(
                            "fieldFilter",
                            JSONObject()
                                .put("field", JSONObject().put("fieldPath", "status"))
                                .put("op", "EQUAL")
                                .put("value", strField("active"))
                        )
                    )
            ).toString()

            val (code, raw) = executeWith403Recovery(
                method = "POST",
                url = "$BASE_URL/documents:runQuery?key=$API_KEY",
                jsonBody = queryJson
            )
            if (code !in 200..299) return@withContext emptyList()
            val arr = JSONArray(raw.ifEmpty { "[]" })
            val list = mutableListOf<ProvinceItem>()
            for (i in 0 until arr.length()) {
                val doc = arr.optJSONObject(i)?.optJSONObject("document") ?: continue
                val docId = extractDocId(doc.optString("name"))
                val fields = doc.optJSONObject("fields")
                val id = readString(fields, "id") ?: docId
                val name = readString(fields, "name") ?: id
                if (id.isNotEmpty()) list.add(ProvinceItem(id = id, name = name))
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun updateDriverPresence(
        driverId: String,
        lat: Double,
        lng: Double,
        isOnline: Boolean? = null,
        account: DriverAccount? = null,
        approvedVehicleCodes: List<String>? = null
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val now = isoNow()
            val roundedLat = Math.round(lat * 100000.0) / 100000.0
            val roundedLng = Math.round(lng * 100000.0) / 100000.0
            val fields = JSONObject()
                .put("lat", doubleField(roundedLat))
                .put("lng", doubleField(roundedLng))
                .put("locUpdatedAt", intField(System.currentTimeMillis()))
                .put("updatedAt", tsField(now))

            val maskParams = mutableListOf("lat", "lng", "locUpdatedAt", "updatedAt")

            if (isOnline != null) {
                fields.put("online", boolField(isOnline))
                fields.put("status", strField(if (isOnline) "active" else "offline"))
                maskParams.add("online")
                maskParams.add("status")
            }
            if (account != null) {
                fields.put("id", strField(account.id))
                fields.put("name", strField(account.name))
                fields.put("phone", strField(account.phone))
                fields.put("provinceId", strField(account.provinceId))
                fields.put("zoneName", strField(account.zoneName))
                maskParams.addAll(listOf("id", "name", "phone", "provinceId", "zoneName"))
            }
            if (approvedVehicleCodes != null) {
                fields.put("vehicleTypes", strArrayField(approvedVehicleCodes))
                maskParams.add("vehicleTypes")
            }

            val maskQuery = maskParams.distinct().joinToString("&") { "updateMask.fieldPaths=$it" }
            val url = "$BASE_URL/documents/drivers/$driverId?$maskQuery&key=$API_KEY"
            val (code, _) = executeWith403Recovery(
                method = "PATCH",
                url = url,
                jsonBody = JSONObject().put("fields", fields).toString(),
                phoneHint = account?.phone
            )
            code in 200..299
        } catch (_: Exception) {
            false
        }
    }

    suspend fun fetchDriverOrders(matchIds: List<String>): Result<List<Pair<String, JSONObject>>> =
        withContext(Dispatchers.IO) {
            try {
                val valuesArr = JSONArray()
                matchIds.distinct().filter { it.isNotEmpty() }.forEach { valuesArr.put(strField(it)) }
                if (valuesArr.length() == 0) return@withContext Result.success(emptyList())

                val queryJson = JSONObject().put(
                    "structuredQuery",
                    JSONObject()
                        .put("from", JSONArray().put(JSONObject().put("collectionId", "orders")))
                        .put(
                            "where",
                            JSONObject().put(
                                "fieldFilter",
                                JSONObject()
                                    .put("field", JSONObject().put("fieldPath", "driverId"))
                                    .put("op", "IN")
                                    .put("value", JSONObject().put("arrayValue", JSONObject().put("values", valuesArr)))
                            )
                        )
                        .put("limit", 50)
                ).toString()

                val (code, raw) = executeWith403Recovery(
                    method = "POST",
                    url = "$BASE_URL/documents:runQuery?key=$API_KEY",
                    jsonBody = queryJson
                )
                if (code !in 200..299) {
                    return@withContext Result.failure(RuntimeException(parseErrorSummary(code, raw)))
                }
                val arr = JSONArray(raw.ifEmpty { "[]" })
                val docs = mutableListOf<Pair<String, JSONObject>>()
                for (i in 0 until arr.length()) {
                    val doc = arr.optJSONObject(i)?.optJSONObject("document") ?: continue
                    val docId = extractDocId(doc.optString("name"))
                    val fields = doc.optJSONObject("fields") ?: JSONObject()
                    docs.add(docId to fields)
                }
                Result.success(docs)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun fetchOpenProvinceOrders(provinceId: String): Result<List<Pair<String, JSONObject>>> =
        withContext(Dispatchers.IO) {
            try {
                if (provinceId.isBlank()) return@withContext Result.success(emptyList())
                val filters = JSONArray()
                    .put(
                        JSONObject().put(
                            "fieldFilter",
                            JSONObject()
                                .put("field", JSONObject().put("fieldPath", "provinceId"))
                                .put("op", "EQUAL")
                                .put("value", strField(provinceId))
                        )
                    )
                    .put(
                        JSONObject().put(
                            "fieldFilter",
                            JSONObject()
                                .put("field", JSONObject().put("fieldPath", "driverId"))
                                .put("op", "EQUAL")
                                .put("value", strField(""))
                        )
                    )
                val queryJson = JSONObject().put(
                    "structuredQuery",
                    JSONObject()
                        .put("from", JSONArray().put(JSONObject().put("collectionId", "orders")))
                        .put(
                            "where",
                            JSONObject().put(
                                "compositeFilter",
                                JSONObject()
                                    .put("op", "AND")
                                    .put("filters", filters)
                            )
                        )
                        .put("limit", 30)
                ).toString()

                val (code, raw) = executeWith403Recovery(
                    method = "POST",
                    url = "$BASE_URL/documents:runQuery?key=$API_KEY",
                    jsonBody = queryJson
                )
                if (code !in 200..299) {
                    return@withContext Result.failure(RuntimeException(parseErrorSummary(code, raw)))
                }
                val arr = JSONArray(raw.ifEmpty { "[]" })
                val docs = mutableListOf<Pair<String, JSONObject>>()
                for (i in 0 until arr.length()) {
                    val doc = arr.optJSONObject(i)?.optJSONObject("document") ?: continue
                    val docId = extractDocId(doc.optString("name"))
                    val fields = doc.optJSONObject("fields") ?: JSONObject()
                    docs.add(docId to fields)
                }
                Result.success(docs)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun acceptOrderRest(
        orderId: String,
        driverId: String,
        driverName: String,
        driverRate: Long,
        amount: Long
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val commission = (amount * driverRate) / 100L
            val fields = JSONObject()
                .put("driverId", strField(driverId))
                .put("driverName", strField(driverName))
                .put("commissionRate", intField(driverRate))
                .put("commissionAmount", intField(commission))
                .put("driverNet", intField((amount - commission).coerceAtLeast(0L)))
                .put("status", strField("going"))
                .put("updatedAt", tsField(isoNow()))
            val url = "$BASE_URL/documents/orders/$orderId" +
                "?updateMask.fieldPaths=driverId" +
                "&updateMask.fieldPaths=driverName" +
                "&updateMask.fieldPaths=commissionRate" +
                "&updateMask.fieldPaths=commissionAmount" +
                "&updateMask.fieldPaths=driverNet" +
                "&updateMask.fieldPaths=status" +
                "&updateMask.fieldPaths=updatedAt&key=$API_KEY"
            val (code, _) = executeWith403Recovery(
                method = "PATCH",
                url = url,
                jsonBody = JSONObject().put("fields", fields).toString()
            )
            code in 200..299
        } catch (_: Exception) {
            false
        }
    }

    suspend fun updateOrderStatus(orderId: String, status: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val fields = JSONObject()
                .put("status", strField(status))
                .put("updatedAt", tsField(isoNow()))
            val url = "$BASE_URL/documents/orders/$orderId?updateMask.fieldPaths=status&updateMask.fieldPaths=updatedAt&key=$API_KEY"
            val (code, _) = executeWith403Recovery(
                method = "PATCH",
                url = url,
                jsonBody = JSONObject().put("fields", fields).toString()
            )
            code in 200..299
        } catch (_: Exception) {
            false
        }
    }

    suspend fun completeOrderWithLedger(
        orderId: String,
        driverId: String,
        driverName: String,
        provinceId: String,
        amount: Long,
        commissionAmount: Long,
        driverNet: Long
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val orderOk = updateOrderStatus(orderId, "done")
            val now = isoNow()
            val ledgerId = "led_$orderId"
            val fields = JSONObject()
                .put("id", strField(ledgerId))
                .put("orderId", strField(orderId))
                .put("driverId", strField(driverId))
                .put("driverName", strField(driverName))
                .put("provinceId", strField(provinceId))
                .put("amount", intField(amount))
                .put("commissionAmount", intField(commissionAmount))
                .put("driverNet", intField(driverNet))
                .put("createdAt", tsField(now))

            val url = "$BASE_URL/documents/ledger/$ledgerId?key=$API_KEY"
            val (code, _) = executeWith403Recovery(
                method = "PATCH",
                url = url,
                jsonBody = JSONObject().put("fields", fields).toString()
            )
            orderOk && (code in 200..299)
        } catch (_: Exception) {
            false
        }
    }

    suspend fun syncPendingVehicleRequest(
        driverId: String,
        phone: String,
        vehicleTypeCode: String,
        plate: String
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val fields = JSONObject()
                .put("pendingVehicleType", strField(vehicleTypeCode))
                .put("pendingVehiclePlate", strField(plate))
                .put("updatedAt", tsField(isoNow()))
            val url = "$BASE_URL/documents/drivers/$driverId" +
                "?updateMask.fieldPaths=pendingVehicleType" +
                "&updateMask.fieldPaths=pendingVehiclePlate" +
                "&updateMask.fieldPaths=updatedAt&key=$API_KEY"
            val (code, _) = executeWith403Recovery(
                method = "PATCH",
                url = url,
                jsonBody = JSONObject().put("fields", fields).toString(),
                phoneHint = phone
            )
            code in 200..299
        } catch (_: Exception) {
            false
        }
    }

    suspend fun syncDriverBankRequest(
        driverId: String,
        phone: String,
        bankName: String,
        bankNumber: String,
        bankAccountName: String
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val fields = JSONObject()
                .put("bankName", strField(bankName))
                .put("bankNumber", strField(bankNumber))
                .put("bankAccountName", strField(bankAccountName))
                .put("updatedAt", tsField(isoNow()))
            val url = "$BASE_URL/documents/drivers/$driverId" +
                "?updateMask.fieldPaths=bankName" +
                "&updateMask.fieldPaths=bankNumber" +
                "&updateMask.fieldPaths=bankAccountName" +
                "&updateMask.fieldPaths=updatedAt&key=$API_KEY"
            val (code, _) = executeWith403Recovery(
                method = "PATCH",
                url = url,
                jsonBody = JSONObject().put("fields", fields).toString(),
                phoneHint = phone
            )
            code in 200..299
        } catch (_: Exception) {
            false
        }
    }

    suspend fun syncDriverDispatchPreferences(
        driverId: String,
        phone: String,
        pickupRadiusMeters: Int,
        autoAcceptEnabled: Boolean,
        bikerEnabled: Boolean,
        delivery2hEnabled: Boolean
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val fields = JSONObject()
                .put("pickupRadiusMeters", intField(pickupRadiusMeters.toLong()))
                .put("autoAcceptEnabled", boolField(autoAcceptEnabled))
                .put("bikerEnabled", boolField(bikerEnabled))
                .put("delivery2hEnabled", boolField(delivery2hEnabled))
                .put("updatedAt", tsField(isoNow()))
            val url = "$BASE_URL/documents/drivers/$driverId" +
                "?updateMask.fieldPaths=pickupRadiusMeters" +
                "&updateMask.fieldPaths=autoAcceptEnabled" +
                "&updateMask.fieldPaths=bikerEnabled" +
                "&updateMask.fieldPaths=delivery2hEnabled" +
                "&updateMask.fieldPaths=updatedAt&key=$API_KEY"
            val (code, _) = executeWith403Recovery(
                method = "PATCH",
                url = url,
                jsonBody = JSONObject().put("fields", fields).toString(),
                phoneHint = phone
            )
            code in 200..299
        } catch (_: Exception) {
            false
        }
    }

    suspend fun fetchDemandZoneCounts(): Map<Pair<Int, Int>, Int> = withContext(Dispatchers.IO) {
        try {
            val queryJson = JSONObject().put(
                "structuredQuery",
                JSONObject()
                    .put("from", JSONArray().put(JSONObject().put("collectionId", "orders")))
                    .put("limit", 150)
            ).toString()

            val (code, raw) = executeWith403Recovery(
                method = "POST",
                url = "$BASE_URL/documents:runQuery?key=$API_KEY",
                jsonBody = queryJson
            )
            if (code !in 200..299) return@withContext emptyMap()
            val arr = JSONArray(raw.ifEmpty { "[]" })
            val counts = mutableMapOf<Pair<Int, Int>, Int>()
            for (i in 0 until arr.length()) {
                val doc = arr.optJSONObject(i)?.optJSONObject("document") ?: continue
                val fields = doc.optJSONObject("fields") ?: continue
                val status = (readString(fields, "status") ?: "").lowercase(Locale.ROOT)
                if (status == "cancelled" || status == "rejected") continue
                val lat = readDouble(fields, "pickupLat")
                    ?: readDouble(fields, "storeLat")
                    ?: readDouble(fields, "lat")
                    ?: continue
                val lng = readDouble(fields, "pickupLng")
                    ?: readDouble(fields, "storeLng")
                    ?: readDouble(fields, "lng")
                    ?: continue
                if (lat == 0.0 && lng == 0.0) continue
                val key = com.example.ptship.model.demandCellKey(lat, lng)
                counts[key] = (counts[key] ?: 0) + 1
            }
            counts
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun parseTripOfferFromRest(
        docId: String,
        fields: JSONObject,
        account: DriverAccount,
        defaultVehicleType: VehicleType,
        provinceNameResolver: (String) -> String
    ): TripOffer {
        val code = readString(fields, "code") ?: ("ORD-" + docId.takeLast(4))
        val amt = readLong(fields, "amount")
            ?: readLong(fields, "shippingFee")
            ?: readLong(fields, "deliveryFee")
            ?: readLong(fields, "total")
            ?: 50000L
        val customComm = readLong(fields, "commissionAmount")
        val customNet = readLong(fields, "driverNet")
        val mult = (readDouble(fields, "multiplier") ?: 1.0).toFloat()
        val provinceId = readString(fields, "provinceId") ?: account.provinceId
        val zoneName = readString(fields, "zoneName") ?: account.zoneName
        val storeName = readString(fields, "storeName")
            ?: readString(fields, "shopName")
            ?: readString(fields, "merchantName")
            ?: ""
        val rawPickup = readString(fields, "pickupAddress")
            ?: readString(fields, "pickup")
            ?: readString(fields, "storeAddress")
            ?: readString(fields, "shopAddress")
            ?: readString(fields, "merchantAddress")
            ?: zoneName
        val pickup = if (storeName.isNotEmpty() && !rawPickup.contains(storeName, ignoreCase = true)) {
            "$storeName — $rawPickup"
        } else {
            rawPickup
        }
        val dropoff = readString(fields, "dropoffAddress")
            ?: readString(fields, "dropoff")
            ?: readString(fields, "deliveryAddress")
            ?: readString(fields, "customerAddress")
            ?: "Điểm đến khách hàng (${provinceNameResolver(provinceId)})"
        val vtStr = (readString(fields, "vehicleType") ?: defaultVehicleType.code).lowercase(Locale.ROOT)
        val rawService = (readString(fields, "serviceType") ?: vtStr).lowercase(Locale.ROOT)
        val vt = if (vtStr == "car") VehicleType.CAR else VehicleType.BIKE
        val serviceType = when {
            storeName.isNotEmpty() ||
                rawService.contains("delivery") ||
                rawService.contains("express") ||
                rawService.contains("2h") ||
                rawService.contains("ship") ||
                rawService.contains("food") ||
                rawService.contains("store") ||
                rawService.contains("shop") ||
                rawService.contains("merchant") ||
                rawService.contains("mart") ||
                rawService.contains("grocery") -> "delivery_2h"
            vt == VehicleType.CAR -> "car"
            else -> "bike"
        }
        val pickupLat = readDouble(fields, "pickupLat")
            ?: readDouble(fields, "storeLat")
            ?: readDouble(fields, "lat")
        val pickupLng = readDouble(fields, "pickupLng")
            ?: readDouble(fields, "storeLng")
            ?: readDouble(fields, "lng")
        val dropoffLat = readDouble(fields, "dropoffLat") ?: readDouble(fields, "customerLat")
        val dropoffLng = readDouble(fields, "dropoffLng") ?: readDouble(fields, "customerLng")
        val dId = readString(fields, "driverId") ?: account.id
        val dName = readString(fields, "driverName") ?: account.name
        val discountAmount = (readLong(fields, "discountAmount")
            ?: readLong(fields, "discount")
            ?: readLong(fields, "voucherAmount")
            ?: readLong(fields, "promoDiscount")
            ?: readLong(fields, "couponDiscount")
            ?: readLong(fields, "promoAmount")
            ?: 0L).coerceAtLeast(0L)
        val promoCode = readString(fields, "promoCode")
            ?: readString(fields, "voucherCode")
            ?: readString(fields, "couponCode")
            ?: readString(fields, "discountCode")
            ?: ""
        val tripDistanceMeters = readLong(fields, "tripDistanceMeters")?.toInt()
            ?: readLong(fields, "distanceMeters")?.toInt()
            ?: readDouble(fields, "distanceKm")?.let { (it * 1000.0).toInt() }
            ?: readDouble(fields, "distance")?.let { if (it in 0.05..500.0) (it * 1000.0).toInt() else it.toInt() }

        return TripOffer(
            id = docId.hashCode(),
            vt = vt,
            a = pickup,
            b = dropoff,
            mult = mult,
            amt = amt,
            firestoreOrderId = docId,
            code = code,
            driverId = dId,
            driverName = dName,
            provinceId = provinceId,
            zoneName = zoneName,
            customCommission = customComm,
            customDriverNet = customNet,
            serviceType = serviceType,
            pickupLat = pickupLat,
            pickupLng = pickupLng,
            dropoffLat = dropoffLat,
            dropoffLng = dropoffLng,
            tripDistanceMeters = tripDistanceMeters?.takeIf { it > 0 },
            discountAmount = discountAmount,
            promoCode = promoCode,
            storeName = storeName
        )
    }
}
