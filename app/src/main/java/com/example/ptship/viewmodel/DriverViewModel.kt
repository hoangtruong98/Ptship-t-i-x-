package com.example.ptship.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ptship.data.FirestoreRestClient
import com.example.ptship.data.PtShipFirebase
import com.example.ptship.data.PtshipOrderBridge
import com.example.ptship.model.*
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val OFFER_ACTIVE_STATUSES = setOf(
    "going",
    "pending",
    "assigned",
    "ready",
    "confirmed",
    "waiting_driver"
)

class DriverViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(DriverUiState())
    val uiState: StateFlow<DriverUiState> = _uiState.asStateFlow()

    private var tickerJob: Job? = null
    private var registerFallbackJob: Job? = null
    private var loginFallbackJob: Job? = null
    private var approvalCheckFallbackJob: Job? = null
    private var ordersPollJob: Job? = null
    private var ordersWatchdogJob: Job? = null
    private var approvalPollJob: Job? = null
    private var demandPollJob: Job? = null
    private var sequenceId = 101

    private var injectedDb: FirebaseFirestore? = null
    private var useCloudRestFallback: Boolean = false
    private val firestoreDb: FirebaseFirestore?
        get() = injectedDb

    private var ordersListener: ListenerRegistration? = null
    private var openOrdersListener: ListenerRegistration? = null
    private var approvalListener: ListenerRegistration? = null
    private var demandListener: ListenerRegistration? = null

    fun attachFirestore(db: FirebaseFirestore?, enableCloudFallback: Boolean = false) {
        useCloudRestFallback = useCloudRestFallback || enableCloudFallback
        if (db != null && injectedDb !== db) {
            injectedDb = db
        }
        loadActiveProvinces()
        startDemandHeatmapListener()
        if (_uiState.value.isAuthenticated && _uiState.value.isOnline) {
            startRealtimeOrdersListener(_uiState.value.currentAccount)
        }
    }

    private fun startDemandHeatmapListener() {
        demandListener?.remove()
        demandPollJob?.cancel()
        val db = firestoreDb
        if (db != null) {
            demandListener = db.collection("orders")
                .limit(150)
                .addSnapshotListener { snap, err ->
                    if (err != null) {
                        if (useCloudRestFallback && (demandPollJob == null || demandPollJob?.isActive != true)) {
                            startDemandHeatmapRestPolling()
                        }
                        return@addSnapshotListener
                    }
                    demandPollJob?.cancel()
                    if (snap == null) return@addSnapshotListener
                    val counts = mutableMapOf<Pair<Int, Int>, Int>()
                    for (doc in snap.documents) {
                        val status = (safeFieldString(doc, "status") ?: "").lowercase(Locale.ROOT)
                        if (status == "cancelled" || status == "rejected") continue
                        val lat = doc.getDouble("pickupLat") ?: doc.getDouble("lat") ?: continue
                        val lng = doc.getDouble("pickupLng") ?: doc.getDouble("lng") ?: continue
                        if (lat == 0.0 && lng == 0.0) continue
                        val cell = demandCellKey(lat, lng)
                        counts[cell] = (counts[cell] ?: 0) + 1
                    }
                    _uiState.value = _uiState.value.copy(demandZoneCounts = counts)
                }
        } else if (useCloudRestFallback) {
            startDemandHeatmapRestPolling()
        }
    }

    private fun startDemandHeatmapRestPolling() {
        demandPollJob?.cancel()
        demandPollJob = viewModelScope.launch {
            while (isActive) {
                val counts = FirestoreRestClient.fetchDemandZoneCounts()
                _uiState.value = _uiState.value.copy(demandZoneCounts = counts)
                delay(15_000L)
            }
        }
    }

    private fun safeFieldString(doc: DocumentSnapshot, key: String): String? {
        val value = doc.get(key) ?: return null
        return when (value) {
            is String -> value
            is Number -> {
                val d = value.toDouble()
                if (d % 1.0 == 0.0) value.toLong().toString() else value.toString()
            }
            is Boolean -> value.toString()
            else -> value.toString()
        }
    }

    private fun safeStringList(doc: DocumentSnapshot, key: String): List<String> {
        val raw = doc.get(key) ?: return emptyList()
        return when (raw) {
            is List<*> -> raw.mapNotNull { it?.toString()?.takeIf { s -> s.isNotEmpty() } }
            is String -> if (raw.isNotEmpty()) listOf(raw) else emptyList()
            else -> emptyList()
        }
    }

    private fun loadActiveProvinces() {
        val db = firestoreDb
        if (db != null) {
            db.collection("provinces")
                .whereEqualTo("status", "active")
                .get()
                .addOnSuccessListener { snap ->
                    val list = snap.documents.mapNotNull { doc ->
                        val id = safeFieldString(doc, "id") ?: doc.id
                        val name = safeFieldString(doc, "name") ?: id
                        ProvinceItem(id = id, name = name)
                    }
                    if (list.isNotEmpty()) {
                        _uiState.value = _uiState.value.copy(activeProvinces = list)
                    }
                }
                .addOnFailureListener {
                    if (useCloudRestFallback) loadProvincesViaRest()
                }
        } else if (useCloudRestFallback) {
            loadProvincesViaRest()
        }
    }

    private fun loadProvincesViaRest() {
        viewModelScope.launch {
            val list = FirestoreRestClient.fetchActiveProvinces()
            if (list.isNotEmpty()) {
                _uiState.value = _uiState.value.copy(activeProvinces = list)
            }
        }
    }

    fun sendDriverLocation(driverId: String, lat: Double, lng: Double, isOnline: Boolean? = null) {
        if (_uiState.value.isTestMode) return
        val db = firestoreDb
        val shouldAlsoSyncRest = useCloudRestFallback && (db == null || !_uiState.value.isRealtimeConnected || isOnline != null)
        if (db != null) {
            val roundedLat = Math.round(lat * 100000.0) / 100000.0
            val roundedLng = Math.round(lng * 100000.0) / 100000.0
            val data = mutableMapOf<String, Any>(
                "lat" to roundedLat,
                "lng" to roundedLng,
                "locUpdatedAt" to System.currentTimeMillis(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isOnline != null) {
                data["online"] = isOnline
                data["status"] = if (isOnline) "active" else "offline"
            }
            db.collection("drivers").document(driverId)
                .set(data, SetOptions.merge())
                .addOnFailureListener {
                    if (useCloudRestFallback && !shouldAlsoSyncRest) {
                        viewModelScope.launch {
                            FirestoreRestClient.updateDriverPresence(driverId, lat, lng, isOnline)
                        }
                    }
                }
        }
        if (shouldAlsoSyncRest) {
            viewModelScope.launch {
                FirestoreRestClient.updateDriverPresence(driverId, lat, lng, isOnline)
            }
        }
    }

    fun updateLocationPermission(granted: Boolean) {
        val s = _uiState.value
        _uiState.value = s.copy(
            hasLocationPermission = granted,
            locationStatusText = when {
                !granted -> "Chưa cấp quyền vị trí • Chạm để bật GPS"
                s.hasLocationFix -> s.locationStatusText
                else -> "Đang xác định vị trí bạn đứng..."
            },
            isLocating = granted && !s.hasLocationFix
        )
    }

    fun setLocating(locating: Boolean) {
        val s = _uiState.value
        _uiState.value = s.copy(
            isLocating = locating,
            locationStatusText = if (locating && !s.hasLocationFix) "Đang lấy tọa độ GPS chính xác..." else s.locationStatusText
        )
    }

    fun updateDeviceLocation(lat: Double, lng: Double, accuracyMeters: Float = 0f, isRealFix: Boolean = true) {
        val s = _uiState.value
        val accText = if (accuracyMeters > 0f) " (±${accuracyMeters.toInt()}m)" else ""
        val coordText = String.format(Locale.US, "%.5f, %.5f", lat, lng)
        val isFirstFix = !s.hasLocationFix && isRealFix
        _uiState.value = s.copy(
            currentLat = lat,
            currentLng = lng,
            hasLocationFix = s.hasLocationFix || isRealFix,
            isLocating = false,
            locationAccuracyMeters = if (accuracyMeters > 0f) accuracyMeters else s.locationAccuracyMeters,
            locationStatusText = "Vị trí hiện tại$accText • $coordText",
            lastLocationUpdatedAtMs = System.currentTimeMillis(),
            mapPanX = if (isFirstFix) 0f else s.mapPanX,
            mapPanY = if (isFirstFix) 0f else s.mapPanY
        )
        if (s.isAuthenticated && s.isOnline) {
            sendDriverLocation(s.currentAccount.id, lat, lng, isOnline = true)
        }
    }

    private fun shouldAcceptOfferByPreferences(offer: TripOffer, s: DriverUiState): Pair<Boolean, Int?> {
        // Service toggle checks
        if (offer.serviceType == "delivery_2h" && !s.delivery2hEnabled) return false to null
        if (offer.serviceType == "bike" && offer.vt == VehicleType.BIKE && !s.bikerEnabled) return false to null

        // Distance check (500m - 800m) when pickup coordinates are present
        if (offer.pickupLat != null && offer.pickupLng != null) {
            val dist = calculateDistanceMeters(s.currentLat, s.currentLng, offer.pickupLat, offer.pickupLng).toInt()
            if (s.hasLocationFix && dist > s.pickupRadiusMeters) {
                return false to dist
            }
            return true to dist
        }
        return true to offer.distanceToCustomerMeters
    }

    private fun deliverMatchedOffer(offer: TripOffer, s: DriverUiState) {
        val (allowed, distMeters) = shouldAcceptOfferByPreferences(offer, s)
        if (!allowed) return
        val tripDist = offer.resolvedTripDistanceMeters()
        val enrichedOffer = offer.copy(
            distanceToCustomerMeters = distMeters,
            tripDistanceMeters = tripDist
        )
        if (s.effectiveAutoAcceptEnabled) {
            val reasonTag = if (s.isAutoAcceptForced) " (tỷ lệ ${s.acceptanceRatePercent}% < 67%)" else ""
            val notif = DriverNotificationItem(
                title = "⚡ Tự động nhận đơn ${enrichedOffer.code.ifEmpty { "#${enrichedOffer.id}" }}",
                message = "${enrichedOffer.serviceLabelVi} • Đón tại ${enrichedOffer.a}" +
                    (if (distMeters != null) " (cách ${distMeters}m)" else "") + reasonTag
            )
            _uiState.value = _uiState.value.copy(
                activeOffer = enrichedOffer,
                offerCountdownSec = 30,
                offeredTripCount = _uiState.value.offeredTripCount + 1,
                notifications = listOf(notif) + _uiState.value.notifications
            )
            acceptOffer()
        } else {
            _uiState.value = _uiState.value.copy(
                activeOffer = enrichedOffer,
                offerCountdownSec = 30,
                offeredTripCount = _uiState.value.offeredTripCount + 1
            )
        }
    }

    private fun startRealtimeOrdersListener(account: DriverAccount) {
        ordersListener?.remove()
        openOrdersListener?.remove()
        ordersPollJob?.cancel()
        ordersWatchdogJob?.cancel()
        val matchIds = (listOf(account.id, account.dataId) + phoneVariants(account.phone))
            .distinct()
            .filter { it.isNotEmpty() }
            .take(10)
        if (matchIds.isEmpty()) return

        val db = firestoreDb
        if (db == null) {
            if (useCloudRestFallback) startOrdersRestPolling(account, matchIds)
            return
        }

        if (useCloudRestFallback) {
            ordersWatchdogJob = viewModelScope.launch {
                delay(5000L)
                if (_uiState.value.isAuthenticated && _uiState.value.isOnline && !_uiState.value.isRealtimeConnected) {
                    if (ordersPollJob == null || ordersPollJob?.isActive != true) {
                        startOrdersRestPolling(account, matchIds)
                    }
                }
            }
        }

        ordersListener = db.collection("orders")
            .whereIn("driverId", matchIds)
            .limit(50)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    _uiState.value = _uiState.value.copy(isRealtimeConnected = false)
                    if (useCloudRestFallback && (ordersPollJob == null || ordersPollJob?.isActive != true)) {
                        startOrdersRestPolling(account, matchIds)
                    }
                    return@addSnapshotListener
                }
                ordersWatchdogJob?.cancel()
                ordersPollJob?.cancel()
                _uiState.value = _uiState.value.copy(isRealtimeConnected = true)
                if (snapshot == null) return@addSnapshotListener

                var s = _uiState.value
                val docMap = snapshot.documents.associateBy { it.id }

                val activeOffer = s.activeOffer
                val activeOfferId = activeOffer?.firestoreOrderId
                if (!activeOfferId.isNullOrEmpty()) {
                    val offerDoc = docMap[activeOfferId]
                    val remoteStatus = offerDoc?.let { safeFieldString(it, "status") }
                    val isAssignedToMe = activeOffer.driverId in matchIds
                    if ((offerDoc == null && isAssignedToMe) ||
                        (remoteStatus != null && remoteStatus !in OFFER_ACTIVE_STATUSES)
                    ) {
                        s = s.copy(activeOffer = null)
                    }
                }

                val currentTripId = s.currentTrip?.firestoreOrderId
                if (!currentTripId.isNullOrEmpty()) {
                    val tripDoc = docMap[currentTripId]
                    val remoteStatus = tripDoc?.let { safeFieldString(it, "status") }
                    if (remoteStatus == "cancelled") {
                        val notif = DriverNotificationItem(
                            title = "Đơn ${s.currentTrip?.code ?: ""} đã bị hủy",
                            message = "Khách hàng hoặc quản trị viên đã hủy chuyến này."
                        )
                        s = s.copy(
                            currentTrip = null,
                            currentTripStage = TripStage.GOING_TO_PICKUP,
                            pendingCompleteTrip = null,
                            rejectedOrderIds = s.rejectedOrderIds + currentTripId,
                            notifications = listOf(notif) + s.notifications
                        )
                    }
                }

                _uiState.value = s

                if (!snapshot.isEmpty && s.currentTrip == null && s.activeOffer == null) {
                    for (doc in snapshot.documents) {
                        val status = safeFieldString(doc, "status") ?: "going"
                        if (status == "going" || status == "pending" || status == "assigned" || status == "ready" || status == "confirmed" || status == "waiting_driver") {
                            val docId = doc.id
                            if (docId in s.rejectedOrderIds) continue
                            if (s.tripHistory.any { it.firestoreOrderId == docId }) continue

                            val code = safeFieldString(doc, "code") ?: ("ORD-" + docId.takeLast(4))
                            val amt = doc.getLong("amount")
                                ?: doc.getDouble("amount")?.toLong()
                                ?: doc.getLong("shippingFee")
                                ?: doc.getDouble("shippingFee")?.toLong()
                                ?: doc.getLong("deliveryFee")
                                ?: doc.getDouble("deliveryFee")?.toLong()
                                ?: doc.getLong("total")
                                ?: doc.getDouble("total")?.toLong()
                                ?: 50000L
                            val customComm = doc.getLong("commissionAmount") ?: doc.getDouble("commissionAmount")?.toLong()
                            val customNet = doc.getLong("driverNet") ?: doc.getDouble("driverNet")?.toLong()
                            val mult = doc.getDouble("multiplier")?.toFloat() ?: 1.0f
                            val provinceId = safeFieldString(doc, "provinceId") ?: account.provinceId
                            val zoneName = safeFieldString(doc, "zoneName") ?: account.zoneName
                            val storeName = safeFieldString(doc, "storeName")
                                ?: safeFieldString(doc, "shopName")
                                ?: safeFieldString(doc, "merchantName")
                                ?: ""
                            val rawPickup = safeFieldString(doc, "pickupAddress")
                                ?: safeFieldString(doc, "pickup")
                                ?: safeFieldString(doc, "storeAddress")
                                ?: safeFieldString(doc, "shopAddress")
                                ?: safeFieldString(doc, "merchantAddress")
                                ?: zoneName
                            val pickup = if (storeName.isNotEmpty() && !rawPickup.contains(storeName, ignoreCase = true)) {
                                "$storeName — $rawPickup"
                            } else {
                                rawPickup
                            }
                            val dropoff = safeFieldString(doc, "dropoffAddress")
                                ?: safeFieldString(doc, "dropoff")
                                ?: safeFieldString(doc, "deliveryAddress")
                                ?: safeFieldString(doc, "customerAddress")
                                ?: "Điểm đến khách hàng (${provinceDisplayName(provinceId)})"
                            val vtStr = (safeFieldString(doc, "vehicleType") ?: s.selectedVehicleType.code).lowercase(Locale.ROOT)
                            val rawService = (safeFieldString(doc, "serviceType") ?: vtStr).lowercase(Locale.ROOT)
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
                            val pickupLat = doc.getDouble("pickupLat")
                                ?: doc.getDouble("storeLat")
                                ?: doc.getDouble("lat")
                            val pickupLng = doc.getDouble("pickupLng")
                                ?: doc.getDouble("storeLng")
                                ?: doc.getDouble("lng")
                            val dropoffLat = doc.getDouble("dropoffLat") ?: doc.getDouble("customerLat")
                            val dropoffLng = doc.getDouble("dropoffLng") ?: doc.getDouble("customerLng")
                            val dId = safeFieldString(doc, "driverId") ?: account.id
                            val dName = safeFieldString(doc, "driverName") ?: account.name
                            val discountAmount = (doc.getLong("discountAmount")
                                ?: doc.getDouble("discountAmount")?.toLong()
                                ?: doc.getLong("discount")
                                ?: doc.getDouble("discount")?.toLong()
                                ?: doc.getLong("voucherAmount")
                                ?: doc.getDouble("voucherAmount")?.toLong()
                                ?: doc.getLong("promoDiscount")
                                ?: doc.getDouble("promoDiscount")?.toLong()
                                ?: doc.getLong("couponDiscount")
                                ?: doc.getDouble("couponDiscount")?.toLong()
                                ?: doc.getLong("promoAmount")
                                ?: doc.getDouble("promoAmount")?.toLong()
                                ?: 0L).coerceAtLeast(0L)
                            val promoCode = safeFieldString(doc, "promoCode")
                                ?: safeFieldString(doc, "voucherCode")
                                ?: safeFieldString(doc, "couponCode")
                                ?: safeFieldString(doc, "discountCode")
                                ?: ""
                            val tripDistMeters = doc.getLong("tripDistanceMeters")?.toInt()
                                ?: doc.getLong("distanceMeters")?.toInt()
                                ?: doc.getDouble("distanceKm")?.let { (it * 1000.0).toInt() }
                                ?: doc.getDouble("distance")?.let { if (it in 0.05..500.0) (it * 1000.0).toInt() else it.toInt() }

                            val offer = TripOffer(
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
                                tripDistanceMeters = tripDistMeters?.takeIf { it > 0 },
                                discountAmount = discountAmount,
                                promoCode = promoCode,
                                storeName = storeName
                            )
                            val (allowed, _) = shouldAcceptOfferByPreferences(offer, _uiState.value)
                            if (allowed) {
                                deliverMatchedOffer(offer, _uiState.value)
                                break
                            }
                        }
                    }
                }
            }

        // Nghe thêm các đơn chờ nhận trong tỉnh (driverId == "") từ App Khách hàng / App Cửa hàng
        if (account.provinceId.isNotBlank()) {
            openOrdersListener = PtshipOrderBridge.listenOpenOrders(db, account.provinceId) { openOrders ->
                val s = _uiState.value
                if (!s.isAuthenticated || !s.isOnline) return@listenOpenOrders
                if (s.currentTrip != null || s.activeOffer != null) return@listenOpenOrders
                for (data in openOrders) {
                    val docId = data["id"] as? String ?: continue
                    if (docId in s.rejectedOrderIds) continue
                    if (s.tripHistory.any { it.firestoreOrderId == docId }) continue
                    val offer = parseTripOfferFromMap(docId, data, account, s)
                    val (allowed, _) = shouldAcceptOfferByPreferences(offer, _uiState.value)
                    if (allowed) {
                        deliverMatchedOffer(offer, _uiState.value)
                        break
                    }
                }
            }
        }
    }

    private fun parseTripOfferFromMap(
        docId: String,
        data: Map<String, Any>,
        account: DriverAccount,
        s: DriverUiState
    ): TripOffer {
        fun str(key: String): String? = (data[key] as? String)?.takeIf { it.isNotBlank() }
        fun numLong(key: String): Long? = (data[key] as? Number)?.toLong()
        fun numDouble(key: String): Double? = (data[key] as? Number)?.toDouble()

        val code = str("code") ?: ("ORD-" + docId.takeLast(4))
        val amt = numLong("amount")
            ?: numLong("shippingFee")
            ?: numLong("deliveryFee")
            ?: numLong("total")
            ?: 50000L
        val customComm = numLong("commissionAmount")
        val customNet = numLong("driverNet")
        val mult = (numDouble("multiplier") ?: 1.0).toFloat()
        val provinceId = str("provinceId") ?: account.provinceId
        val zoneName = str("zoneName") ?: account.zoneName
        val storeName = str("storeName")
            ?: str("shopName")
            ?: str("merchantName")
            ?: ""
        val rawPickup = str("pickupAddress")
            ?: str("pickup")
            ?: str("storeAddress")
            ?: str("shopAddress")
            ?: str("merchantAddress")
            ?: zoneName
        val pickup = if (storeName.isNotEmpty() && !rawPickup.contains(storeName, ignoreCase = true)) {
            "$storeName — $rawPickup"
        } else {
            rawPickup
        }
        val dropoff = str("dropoffAddress")
            ?: str("dropoff")
            ?: str("deliveryAddress")
            ?: str("customerAddress")
            ?: "Điểm đến khách hàng (${provinceDisplayName(provinceId)})"
        val vtStr = (str("vehicleType") ?: s.selectedVehicleType.code).lowercase(Locale.ROOT)
        val rawService = (str("serviceType") ?: vtStr).lowercase(Locale.ROOT)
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
        val pickupLat = numDouble("pickupLat") ?: numDouble("storeLat") ?: numDouble("lat")
        val pickupLng = numDouble("pickupLng") ?: numDouble("storeLng") ?: numDouble("lng")
        val dropoffLat = numDouble("dropoffLat") ?: numDouble("customerLat")
        val dropoffLng = numDouble("dropoffLng") ?: numDouble("customerLng")
        val dId = str("driverId").orEmpty()
        val dName = str("driverName").orEmpty()
        val discountAmount = (numLong("discountAmount")
            ?: numLong("discount")
            ?: numLong("voucherAmount")
            ?: numLong("promoDiscount")
            ?: numLong("couponDiscount")
            ?: numLong("promoAmount")
            ?: 0L).coerceAtLeast(0L)
        val promoCode = str("promoCode")
            ?: str("voucherCode")
            ?: str("couponCode")
            ?: str("discountCode")
            ?: ""
        val tripDistMeters = numLong("tripDistanceMeters")?.toInt()
            ?: numLong("distanceMeters")?.toInt()
            ?: numDouble("distanceKm")?.let { (it * 1000.0).toInt() }
            ?: numDouble("distance")?.let { if (it in 0.05..500.0) (it * 1000.0).toInt() else it.toInt() }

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
            tripDistanceMeters = tripDistMeters?.takeIf { it > 0 },
            discountAmount = discountAmount,
            promoCode = promoCode,
            storeName = storeName
        )
    }

    private fun startOrdersRestPolling(account: DriverAccount, matchIds: List<String>) {
        ordersPollJob?.cancel()
        ordersPollJob = viewModelScope.launch {
            while (isActive && _uiState.value.isAuthenticated && _uiState.value.isOnline) {
                val res = FirestoreRestClient.fetchDriverOrders(matchIds)
                val openRes = FirestoreRestClient.fetchOpenProvinceOrders(account.provinceId)
                if (res.isSuccess || openRes.isSuccess) {
                    _uiState.value = _uiState.value.copy(isRealtimeConnected = true)
                    val assignedDocs = res.getOrNull().orEmpty()
                    val openDocs = openRes.getOrNull().orEmpty()
                    val docs = (assignedDocs + openDocs).distinctBy { it.first }
                    val docMap = docs.toMap()
                    var s = _uiState.value

                    val activeOfferId = s.activeOffer?.firestoreOrderId
                    if (!activeOfferId.isNullOrEmpty()) {
                        val fields = docMap[activeOfferId]
                        val remoteStatus = fields?.let { FirestoreRestClient.readFieldString(it, "status") }
                        if (fields == null || (remoteStatus != null && remoteStatus !in OFFER_ACTIVE_STATUSES)) {
                            s = s.copy(activeOffer = null)
                        }
                    }

                    val currentTripId = s.currentTrip?.firestoreOrderId
                    if (!currentTripId.isNullOrEmpty()) {
                        val fields = docMap[currentTripId]
                        val remoteStatus = fields?.let { FirestoreRestClient.readFieldString(it, "status") }
                        if (remoteStatus == "cancelled") {
                            val notif = DriverNotificationItem(
                                title = "Đơn ${s.currentTrip?.code ?: ""} đã bị hủy",
                                message = "Khách hàng hoặc quản trị viên đã hủy chuyến này."
                            )
                            s = s.copy(
                                currentTrip = null,
                                currentTripStage = TripStage.GOING_TO_PICKUP,
                                pendingCompleteTrip = null,
                                rejectedOrderIds = s.rejectedOrderIds + currentTripId,
                                notifications = listOf(notif) + s.notifications
                            )
                        }
                    }
                    _uiState.value = s

                    if (s.currentTrip == null && s.activeOffer == null) {
                        for ((docId, fields) in docs) {
                            val status = FirestoreRestClient.readFieldString(fields, "status") ?: "going"
                            if (status == "going" || status == "pending" || status == "assigned") {
                                if (docId in s.rejectedOrderIds) continue
                                if (s.tripHistory.any { it.firestoreOrderId == docId }) continue
                                val offer = FirestoreRestClient.parseTripOfferFromRest(
                                    docId = docId,
                                    fields = fields,
                                    account = account,
                                    defaultVehicleType = s.selectedVehicleType,
                                    provinceNameResolver = ::provinceDisplayName
                                )
                                val (allowed, _) = shouldAcceptOfferByPreferences(offer, _uiState.value)
                                if (allowed) {
                                    deliverMatchedOffer(offer, _uiState.value)
                                    break
                                }
                            }
                        }
                    }
                } else {
                    _uiState.value = _uiState.value.copy(isRealtimeConnected = false)
                }
                delay(3000L)
            }
        }
    }

    private fun provinceDisplayName(provinceId: String): String {
        return _uiState.value.activeProvinces.firstOrNull { it.id == provinceId }?.name ?: provinceId
    }

    init {
        startTicker()
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = viewModelScope.launch {
            while (isActive) {
                delay(1000L)
                onSecondTick()
            }
        }
    }

    private fun onSecondTick() {
        val s = _uiState.value
        if (!s.isAuthenticated || !s.isOnline) return

        val nextTicks = s.sessionTicks + 1
        val nextOnlineSec = s.onlineSeconds + 1

        var offer = s.activeOffer
        var cd = s.offerCountdownSec

        if (offer != null) {
            cd -= 1
            if (cd <= 0) {
                offer = null
                cd = 0
            }
        }

        // Cập nhật GPS tài xế định kỳ lên Firestore (drivers/{driverId})
        if (nextTicks % 10 == 0) {
            sendDriverLocation(s.currentAccount.id, s.currentLat, s.currentLng, isOnline = true)
        }

        _uiState.value = s.copy(
            sessionTicks = nextTicks,
            onlineSeconds = nextOnlineSec,
            activeOffer = offer,
            offerCountdownSec = cd
        )
    }

    private fun currentTimeString(): String {
        val sdf = SimpleDateFormat("HH:mm dd/MM/yyyy", Locale("vi", "VN"))
        return sdf.format(Date())
    }

    // --- Authentication ---

    private fun normalizePhone(raw: String): String {
        var clean = raw.trim().replace(" ", "").replace("-", "").replace(".", "")
        if (clean.startsWith("+84")) {
            clean = "0" + clean.removePrefix("+84")
        } else if (clean.startsWith("84") && clean.length >= 10) {
            clean = "0" + clean.removePrefix("84")
        }
        return clean
    }

    private fun phoneVariants(raw: String): List<String> {
        val trimmed = raw.trim()
        val stripped = trimmed.replace(" ", "").replace("-", "").replace(".", "")
        val normalized = normalizePhone(raw)
        val noLeadingZero = normalized.removePrefix("0")
        return listOfNotNull(
            normalized.takeIf { it.isNotEmpty() },
            noLeadingZero.takeIf { it.isNotEmpty() }?.let { "+84$it" },
            noLeadingZero.takeIf { it.isNotEmpty() }?.let { "84$it" },
            stripped.takeIf { it.isNotEmpty() },
            trimmed.takeIf { it.isNotEmpty() }
        ).distinct().take(10)
    }

    private fun handleSdkDriverDoc(
        doc: DocumentSnapshot,
        cleanPhone: String,
        cleanPass: String
    ) {
        val status = (safeFieldString(doc, "status") ?: "approved").lowercase(Locale.ROOT)
        if (status == "rejected" || status == "blocked") {
            _uiState.value = _uiState.value.copy(
                isAuthLoading = false,
                authError = "Tài khoản đang bị khóa hoặc từ chối. Vui lòng liên hệ quản trị viên."
            )
            return
        }

        val remotePass = safeFieldString(doc, "pass") ?: safeFieldString(doc, "password")
        if (!remotePass.isNullOrEmpty() && remotePass != cleanPass) {
            val msg = if (cleanPass.isEmpty()) "Vui lòng nhập mật khẩu." else "Sai mật khẩu."
            _uiState.value = _uiState.value.copy(
                isAuthLoading = false,
                authError = msg
            )
            return
        }

        val name = safeFieldString(doc, "name") ?: "Tài xế PTship"
        val provinceId = safeFieldString(doc, "provinceId") ?: "hanoi"
        val zoneName = safeFieldString(doc, "zoneName") ?: "Hoàn Kiếm"
        val rawTypes = safeStringList(doc, "vehicleTypes").ifEmpty { listOf("bike") }
        val rawPlates = safeStringList(doc, "vehiclePlates")
        val fallbackPlate = safeFieldString(doc, "vehiclePlate") ?: "Chưa cập nhật"

        if (status == "pending") {
            val vehicles = rawTypes.mapIndexed { idx, code ->
                DriverVehicle(
                    if (code == "car") VehicleType.CAR else VehicleType.BIKE,
                    rawPlates.getOrNull(idx) ?: fallbackPlate,
                    VehicleApprovalStatus.PENDING
                )
            }
            val pendAcc = DriverAccount(
                id = doc.id,
                phone = safeFieldString(doc, "phone") ?: cleanPhone,
                pass = cleanPass,
                name = name,
                vehicles = vehicles,
                status = "pending",
                provinceId = provinceId,
                zoneName = zoneName,
                dataId = safeFieldString(doc, "id") ?: doc.id
            )
            _uiState.value = _uiState.value.copy(
                isAuthLoading = false,
                pendingRegisteredAccount = pendAcc,
                authScreen = AuthScreenType.WAIT_APPROVAL,
                authError = "",
                authInfo = ""
            )
            startApprovalListener(pendAcc.phone)
            return
        }

        val vehicles = rawTypes.mapIndexed { idx, code ->
            val vt = if (code == "car") VehicleType.CAR else VehicleType.BIKE
            val plate = rawPlates.getOrNull(idx) ?: fallbackPlate
            DriverVehicle(vt, plate, VehicleApprovalStatus.OK)
        }.ifEmpty {
            listOf(DriverVehicle(VehicleType.BIKE, fallbackPlate, VehicleApprovalStatus.OK))
        }

        val account = DriverAccount(
            id = doc.id,
            phone = safeFieldString(doc, "phone") ?: cleanPhone,
            pass = cleanPass,
            name = name,
            vehicles = vehicles,
            status = "approved",
            provinceId = provinceId,
            zoneName = zoneName,
            dataId = safeFieldString(doc, "id") ?: doc.id
        )

        _uiState.value = _uiState.value.copy(
            isAuthLoading = false,
            isAuthenticated = true,
            currentAccount = account,
            selectedVehicleType = vehicles.first().type,
            authError = "",
            authInfo = "",
            currentScreen = ScreenDestination.HOME
        )
    }

    fun login(phoneInput: String, passInput: String) {
        val cleanPhone = normalizePhone(phoneInput)
        val cleanPass = passInput.trim()

        if (cleanPhone.isEmpty()) {
            _uiState.value = _uiState.value.copy(authError = "Vui lòng nhập số điện thoại.", authInfo = "")
            return
        }

        val variants = phoneVariants(phoneInput)
        val db = firestoreDb
        if (db == null) {
            if (useCloudRestFallback) {
                loginViaRest(cleanPhone, cleanPass, variants)
            } else {
                completeLocalLogin(cleanPhone, cleanPass)
            }
            return
        }

        loginFallbackJob?.cancel()
        _uiState.value = _uiState.value.copy(isAuthLoading = true, authError = "", authInfo = "")
        var settled = false

        if (useCloudRestFallback) {
            loginFallbackJob = viewModelScope.launch {
                delay(5000L)
                if (!settled) {
                    settled = true
                    loginViaRest(cleanPhone, cleanPass, variants)
                }
            }
        }

        fun checkPendingCollectionViaSdk() {
            db.collection("pendingDrivers")
                .whereIn("phone", variants)
                .limit(1)
                .get(Source.SERVER)
                .addOnSuccessListener { pendSnap ->
                    if (settled) return@addOnSuccessListener
                    settled = true
                    loginFallbackJob?.cancel()
                    if (!pendSnap.isEmpty) {
                        val pDoc = pendSnap.documents.first()
                        val pStatus = (safeFieldString(pDoc, "status") ?: "pending").lowercase(Locale.ROOT)
                        if (pStatus == "rejected") {
                            _uiState.value = _uiState.value.copy(
                                isAuthLoading = false,
                                authError = "Hồ sơ của bạn bị từ chối. Vui lòng liên hệ quản trị viên."
                            )
                        } else {
                            val pName = safeFieldString(pDoc, "name") ?: cleanPhone
                            val pProvince = safeFieldString(pDoc, "provinceId") ?: "hanoi"
                            val pZone = safeFieldString(pDoc, "zoneName") ?: "Hoàn Kiếm"
                            val rawTypes = safeStringList(pDoc, "vehicleTypes").ifEmpty { listOf("bike") }
                            val rawPlates = safeStringList(pDoc, "vehiclePlates")
                            val fallbackPlate = safeFieldString(pDoc, "vehiclePlate") ?: ""
                            val vehicles = rawTypes.mapIndexed { idx, code ->
                                DriverVehicle(
                                    if (code == "car") VehicleType.CAR else VehicleType.BIKE,
                                    rawPlates.getOrNull(idx) ?: fallbackPlate,
                                    VehicleApprovalStatus.PENDING
                                )
                            }
                            val pendAcc = DriverAccount(
                                id = pDoc.id,
                                phone = safeFieldString(pDoc, "phone") ?: cleanPhone,
                                pass = cleanPass,
                                name = pName,
                                vehicles = vehicles,
                                status = "pending",
                                provinceId = pProvince,
                                zoneName = pZone,
                                dataId = safeFieldString(pDoc, "id") ?: pDoc.id
                            )
                            _uiState.value = _uiState.value.copy(
                                isAuthLoading = false,
                                pendingRegisteredAccount = pendAcc,
                                authScreen = AuthScreenType.WAIT_APPROVAL,
                                authError = "",
                                authInfo = ""
                            )
                            startApprovalListener(pendAcc.phone)
                        }
                    } else {
                        _uiState.value = _uiState.value.copy(
                            isAuthLoading = false,
                            authError = "Số điện thoại chưa được đăng ký trên hệ thống hoặc chưa được quản trị viên duyệt."
                        )
                    }
                }
                .addOnFailureListener { e ->
                    if (settled) return@addOnFailureListener
                    settled = true
                    loginFallbackJob?.cancel()
                    if (useCloudRestFallback) {
                        loginViaRest(cleanPhone, cleanPass, variants)
                    } else {
                        _uiState.value = _uiState.value.copy(
                            isAuthLoading = false,
                            authError = "Lỗi kết nối máy chủ Firebase: ${e.localizedMessage ?: "Vui lòng thử lại"}"
                        )
                    }
                }
        }

        db.collection("drivers")
            .whereIn("phone", variants)
            .limit(1)
            .get(Source.SERVER)
            .addOnSuccessListener { driverSnap ->
                if (settled) return@addOnSuccessListener
                if (!driverSnap.isEmpty) {
                    settled = true
                    loginFallbackJob?.cancel()
                    handleSdkDriverDoc(driverSnap.documents.first(), cleanPhone, cleanPass)
                } else {
                    // Fallback: check direct doc lookup by normalized phone ID before checking pendingDrivers
                    db.collection("drivers").document(cleanPhone).get(Source.SERVER)
                        .addOnSuccessListener { directDoc ->
                            if (settled) return@addOnSuccessListener
                            if (directDoc.exists()) {
                                settled = true
                                loginFallbackJob?.cancel()
                                handleSdkDriverDoc(directDoc, cleanPhone, cleanPass)
                            } else {
                                checkPendingCollectionViaSdk()
                            }
                        }
                        .addOnFailureListener {
                            if (!settled) {
                                checkPendingCollectionViaSdk()
                            }
                        }
                }
            }
            .addOnFailureListener { e ->
                if (settled) return@addOnFailureListener
                settled = true
                loginFallbackJob?.cancel()
                if (useCloudRestFallback) {
                    loginViaRest(cleanPhone, cleanPass, variants)
                } else {
                    _uiState.value = _uiState.value.copy(
                        isAuthLoading = false,
                        authError = "Không thể kết nối máy chủ Firebase: ${e.localizedMessage ?: "Vui lòng thử lại"}"
                    )
                }
            }
    }

    private fun loginViaRest(
        cleanPhone: String,
        cleanPass: String,
        variants: List<String> = listOf(cleanPhone)
    ) {
        _uiState.value = _uiState.value.copy(isAuthLoading = true, authError = "", authInfo = "")
        viewModelScope.launch {
            val driverRes = FirestoreRestClient.findDriverByPhoneVariants("drivers", variants, cleanPass)
            if (driverRes.isFailure) {
                val err = driverRes.exceptionOrNull()?.localizedMessage ?: PtShipFirebase.lastInitError ?: "Vui lòng kiểm tra mạng"
                _uiState.value = _uiState.value.copy(
                    isAuthLoading = false,
                    authError = "Không thể kết nối máy chủ Firebase: $err"
                )
                return@launch
            }

            val foundDriver = driverRes.getOrNull()
            if (foundDriver != null) {
                val (docId, fields) = foundDriver
                val status = (FirestoreRestClient.readFieldString(fields, "status") ?: "approved").lowercase(Locale.ROOT)
                if (status == "rejected" || status == "blocked") {
                    _uiState.value = _uiState.value.copy(
                        isAuthLoading = false,
                        authError = "Tài khoản đang bị khóa hoặc từ chối. Vui lòng liên hệ quản trị viên."
                    )
                    return@launch
                }
                val remotePass = FirestoreRestClient.readFieldString(fields, "pass")
                    ?: FirestoreRestClient.readFieldString(fields, "password")
                if (!remotePass.isNullOrEmpty() && remotePass != cleanPass) {
                    val msg = if (cleanPass.isEmpty()) "Vui lòng nhập mật khẩu." else "Sai mật khẩu."
                    _uiState.value = _uiState.value.copy(isAuthLoading = false, authError = msg)
                    return@launch
                }
                val account = FirestoreRestClient.parseApprovedDriver(docId, cleanPhone, cleanPass, fields)
                if (status == "pending") {
                    val pendAcc = account.copy(
                        status = "pending",
                        vehicles = account.vehicles.map { it.copy(status = VehicleApprovalStatus.PENDING) }
                    )
                    _uiState.value = _uiState.value.copy(
                        isAuthLoading = false,
                        pendingRegisteredAccount = pendAcc,
                        authScreen = AuthScreenType.WAIT_APPROVAL,
                        authError = "",
                        authInfo = ""
                    )
                    startApprovalListener(pendAcc.phone)
                    return@launch
                }
                _uiState.value = _uiState.value.copy(
                    isAuthLoading = false,
                    isAuthenticated = true,
                    currentAccount = account,
                    selectedVehicleType = account.vehicles.firstOrNull()?.type ?: VehicleType.BIKE,
                    authError = "",
                    authInfo = "",
                    currentScreen = ScreenDestination.HOME
                )
                return@launch
            }

            val pendRes = FirestoreRestClient.findDriverByPhoneVariants("pendingDrivers", variants, cleanPass)
            if (pendRes.isFailure) {
                val err = pendRes.exceptionOrNull()?.localizedMessage ?: "Vui lòng kiểm tra mạng"
                _uiState.value = _uiState.value.copy(
                    isAuthLoading = false,
                    authError = "Lỗi kết nối máy chủ Firebase: $err"
                )
                return@launch
            }

            val foundPend = pendRes.getOrNull()
            if (foundPend != null) {
                val (pId, pFields) = foundPend
                val pStatus = (FirestoreRestClient.readFieldString(pFields, "status") ?: "pending").lowercase(Locale.ROOT)
                if (pStatus == "rejected") {
                    _uiState.value = _uiState.value.copy(
                        isAuthLoading = false,
                        authError = "Hồ sơ của bạn bị từ chối. Vui lòng liên hệ quản trị viên."
                    )
                } else {
                    val pName = FirestoreRestClient.readFieldString(pFields, "name") ?: cleanPhone
                    val pProvince = FirestoreRestClient.readFieldString(pFields, "provinceId") ?: "hanoi"
                    val pZone = FirestoreRestClient.readFieldString(pFields, "zoneName") ?: "Hoàn Kiếm"
                    val rawTypes = FirestoreRestClient.readFieldStringList(pFields, "vehicleTypes").ifEmpty { listOf("bike") }
                    val rawPlates = FirestoreRestClient.readFieldStringList(pFields, "vehiclePlates")
                    val fallbackPlate = FirestoreRestClient.readFieldString(pFields, "vehiclePlate") ?: ""
                    val vehicles = rawTypes.mapIndexed { idx, code ->
                        DriverVehicle(
                            if (code == "car") VehicleType.CAR else VehicleType.BIKE,
                            rawPlates.getOrNull(idx) ?: fallbackPlate,
                            VehicleApprovalStatus.PENDING
                        )
                    }
                    val pendAcc = DriverAccount(
                        id = pId,
                        phone = FirestoreRestClient.readFieldString(pFields, "phone") ?: cleanPhone,
                        pass = cleanPass,
                        name = pName,
                        vehicles = vehicles,
                        status = "pending",
                        provinceId = pProvince,
                        zoneName = pZone,
                        dataId = FirestoreRestClient.readFieldString(pFields, "id") ?: pId
                    )
                    _uiState.value = _uiState.value.copy(
                        isAuthLoading = false,
                        pendingRegisteredAccount = pendAcc,
                        authScreen = AuthScreenType.WAIT_APPROVAL,
                        authError = "",
                        authInfo = ""
                    )
                    startApprovalListener(pendAcc.phone)
                }
            } else {
                _uiState.value = _uiState.value.copy(
                    isAuthLoading = false,
                    authError = "Số điện thoại chưa được đăng ký trên hệ thống hoặc chưa được quản trị viên duyệt."
                )
            }
        }
    }

    private fun completeLocalLogin(cleanPhone: String, cleanPass: String) {
        val found = _uiState.value.registeredAccounts.find {
            it.phone == cleanPhone && it.pass == cleanPass
        }

        if (found == null) {
            _uiState.value = _uiState.value.copy(
                authError = "Không tìm thấy tài khoản trên hệ thống hoặc sai mật khẩu.",
                authInfo = ""
            )
            return
        }

        if (found.status == "pending") {
            _uiState.value = _uiState.value.copy(
                pendingRegisteredAccount = found,
                authScreen = AuthScreenType.WAIT_APPROVAL,
                authError = "",
                authInfo = ""
            )
            startApprovalListener(cleanPhone)
            return
        }

        if (found.status == "rejected") {
            _uiState.value = _uiState.value.copy(
                authError = "Hồ sơ của bạn bị từ chối. Vui lòng liên hệ quản trị viên.",
                authInfo = ""
            )
            return
        }

        val firstApprovedVt = found.vehicles.firstOrNull { it.status == VehicleApprovalStatus.OK }?.type ?: VehicleType.BIKE

        _uiState.value = _uiState.value.copy(
            isAuthenticated = true,
            currentAccount = found,
            selectedVehicleType = firstApprovedVt,
            authError = "",
            authInfo = "",
            currentScreen = ScreenDestination.HOME
        )
    }

    fun register(
        name: String,
        phone: String,
        pass: String,
        registerBike: Boolean,
        bikePlate: String,
        registerCar: Boolean,
        carPlate: String,
        cccdFront: Boolean,
        cccdBack: Boolean,
        licenseFront: Boolean,
        licenseBack: Boolean,
        provinceId: String = "hanoi",
        zoneName: String = "Hoàn Kiếm"
    ) {
        val cleanName = name.trim()
        val cleanPhone = normalizePhone(phone)
        val cleanPass = pass.trim()
        val cleanZone = formatVietnameseZoneName(zoneName).ifEmpty { provinceDisplayName(provinceId) }

        if (cleanName.length < 2 || !cleanPhone.matches(Regex("^0\\d{8,10}$")) || cleanPass.length < 6) {
            _uiState.value = _uiState.value.copy(
                authError = "Kiểm tra lại họ tên, số điện thoại hợp lệ (VD: 0901234567) và mật khẩu từ 6 ký tự."
            )
            return
        }

        if (!cccdFront || !cccdBack || !licenseFront || !licenseBack) {
            _uiState.value = _uiState.value.copy(
                authError = "Vui lòng nhấn chọn đủ 4 ảnh: CCCD (Trước/Sau) và Bằng lái xe (Trước/Sau)."
            )
            return
        }

        val vehicles = mutableListOf<DriverVehicle>()
        if (registerBike) {
            vehicles.add(DriverVehicle(VehicleType.BIKE, bikePlate.trim().uppercase(), VehicleApprovalStatus.PENDING))
        }
        if (registerCar) {
            vehicles.add(DriverVehicle(VehicleType.CAR, carPlate.trim().uppercase(), VehicleApprovalStatus.PENDING))
        }

        if (vehicles.isEmpty() || vehicles.any { it.plate.length < 4 }) {
            _uiState.value = _uiState.value.copy(authError = "Chọn ít nhất một loại xe và nhập biển số xe hợp lệ.")
            return
        }

        if (!useCloudRestFallback && _uiState.value.registeredAccounts.any { it.phone == cleanPhone }) {
            _uiState.value = _uiState.value.copy(authError = "Số điện thoại này đã được đăng ký.")
            return
        }

        val pendingId = "pend_" + Date().time.toString(36)
        val newAcc = DriverAccount(
            id = pendingId,
            phone = cleanPhone,
            pass = cleanPass,
            name = cleanName,
            vehicles = vehicles,
            status = "pending",
            cccdFront = cccdFront,
            cccdBack = cccdBack,
            licenseFront = licenseFront,
            licenseBack = licenseBack,
            provinceId = provinceId,
            zoneName = cleanZone
        )

        val db = firestoreDb
        if (db != null) {
            registerFallbackJob?.cancel()
            _uiState.value = _uiState.value.copy(isAuthLoading = true, authError = "", authInfo = "")
            var settled = false

            val onSuccessPending: () -> Unit = {
                if (!settled) {
                    settled = true
                    registerFallbackJob?.cancel()
                    startApprovalListener(cleanPhone)
                    _uiState.value = _uiState.value.copy(
                        isAuthLoading = false,
                        registeredAccounts = _uiState.value.registeredAccounts.filterNot { it.phone == cleanPhone } + newAcc,
                        pendingRegisteredAccount = newAcc,
                        authScreen = AuthScreenType.WAIT_APPROVAL,
                        authError = "",
                        authInfo = "Đã gửi hồ sơ lên mục Phê duyệt quản trị."
                    )
                }
            }

            val tryRestFallback: (String?) -> Unit = { sdkReason ->
                viewModelScope.launch {
                    val restRes = FirestoreRestClient.submitPendingDriver(
                        pendingId = pendingId,
                        name = cleanName,
                        phone = cleanPhone,
                        pass = cleanPass,
                        provinceId = provinceId,
                        zoneName = cleanZone,
                        vehicleTypes = vehicles.map { it.type.code },
                        vehiclePlates = vehicles.map { it.plate },
                        cccdFront = cccdFront,
                        cccdBack = cccdBack,
                        licenseFront = licenseFront,
                        licenseBack = licenseBack
                    )
                    if (!settled) {
                        if (restRes.isSuccess) {
                            onSuccessPending()
                        } else {
                            settled = true
                            val restErr = restRes.exceptionOrNull()?.localizedMessage ?: sdkReason ?: "Lỗi kết nối mạng"
                            _uiState.value = _uiState.value.copy(
                                isAuthLoading = false,
                                authError = "Không thể gửi hồ sơ lên quản trị viên: $restErr"
                            )
                        }
                    }
                }
            }

            val driverData = mapOf(
                "id" to pendingId,
                "name" to cleanName,
                "phone" to cleanPhone,
                "pass" to cleanPass,
                "provinceId" to provinceId,
                "zoneName" to cleanZone,
                "vehicleTypes" to vehicles.map { it.type.code },
                "vehiclePlates" to vehicles.map { it.plate },
                "vehiclePlate" to (vehicles.firstOrNull()?.plate ?: ""),
                "cccdFront" to cccdFront,
                "cccdBack" to cccdBack,
                "licenseFront" to licenseFront,
                "licenseBack" to licenseBack,
                "status" to "pending",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            if (useCloudRestFallback) {
                registerFallbackJob = viewModelScope.launch {
                    delay(5000L)
                    if (!settled) {
                        tryRestFallback("Quá thời gian chờ SDK")
                    }
                }
            }

            db.collection("pendingDrivers").document(pendingId)
                .set(driverData)
                .addOnSuccessListener {
                    onSuccessPending()
                }
                .addOnFailureListener { e ->
                    if (useCloudRestFallback) {
                        tryRestFallback(e.localizedMessage)
                    } else if (!settled) {
                        settled = true
                        _uiState.value = _uiState.value.copy(
                            isAuthLoading = false,
                            authError = "Không thể gửi hồ sơ lên Firebase: ${e.localizedMessage ?: "Vui lòng kiểm tra mạng"}"
                        )
                    }
                }
        } else if (useCloudRestFallback) {
            _uiState.value = _uiState.value.copy(isAuthLoading = true, authError = "", authInfo = "")
            viewModelScope.launch {
                val restRes = FirestoreRestClient.submitPendingDriver(
                    pendingId = pendingId,
                    name = cleanName,
                    phone = cleanPhone,
                    pass = cleanPass,
                    provinceId = provinceId,
                    zoneName = cleanZone,
                    vehicleTypes = vehicles.map { it.type.code },
                    vehiclePlates = vehicles.map { it.plate },
                    cccdFront = cccdFront,
                    cccdBack = cccdBack,
                    licenseFront = licenseFront,
                    licenseBack = licenseBack
                )
                if (restRes.isSuccess) {
                    startApprovalListener(cleanPhone)
                    _uiState.value = _uiState.value.copy(
                        isAuthLoading = false,
                        registeredAccounts = _uiState.value.registeredAccounts.filterNot { it.phone == cleanPhone } + newAcc,
                        pendingRegisteredAccount = newAcc,
                        authScreen = AuthScreenType.WAIT_APPROVAL,
                        authError = "",
                        authInfo = "Đã gửi hồ sơ lên mục Phê duyệt quản trị."
                    )
                } else {
                    val err = restRes.exceptionOrNull()?.localizedMessage ?: "Lỗi kết nối mạng"
                    _uiState.value = _uiState.value.copy(
                        isAuthLoading = false,
                        authError = "Không thể gửi hồ sơ lên quản trị viên: $err"
                    )
                }
            }
        } else {
            _uiState.value = _uiState.value.copy(
                registeredAccounts = _uiState.value.registeredAccounts + newAcc,
                pendingRegisteredAccount = newAcc,
                authScreen = AuthScreenType.WAIT_APPROVAL,
                authError = "",
                authInfo = ""
            )
        }
    }

    private fun startApprovalListener(phone: String) {
        approvalListener?.remove()
        approvalPollJob?.cancel()
        val variants = phoneVariants(phone)
        val db = firestoreDb
        if (db == null) {
            if (useCloudRestFallback) startApprovalRestPolling(phone)
            return
        }
        approvalListener = db.collection("drivers")
            .whereIn("phone", variants)
            .limit(1)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    if (useCloudRestFallback && (approvalPollJob == null || approvalPollJob?.isActive != true)) {
                        startApprovalRestPolling(phone)
                    }
                    return@addSnapshotListener
                }
                if (snapshot != null && !snapshot.isEmpty) {
                    val doc = snapshot.documents.first()
                    val status = (safeFieldString(doc, "status") ?: "approved").lowercase(Locale.ROOT)
                    if (status != "rejected" && status != "blocked" && status != "pending") {
                        val pending = _uiState.value.pendingRegisteredAccount
                        if (pending != null && normalizePhone(pending.phone) == normalizePhone(phone)) {
                            val approvedAcc = pending.copy(
                                id = doc.id,
                                dataId = safeFieldString(doc, "id") ?: doc.id,
                                status = "approved",
                                vehicles = pending.vehicles.map { it.copy(status = VehicleApprovalStatus.OK) }
                            )
                            _uiState.value = _uiState.value.copy(
                                registeredAccounts = _uiState.value.registeredAccounts.map {
                                    if (normalizePhone(it.phone) == normalizePhone(phone)) approvedAcc else it
                                },
                                pendingRegisteredAccount = approvedAcc,
                                authScreen = AuthScreenType.LOGIN,
                                authError = "",
                                authInfo = "Hồ sơ của bạn đã được quản trị viên phê duyệt! Hãy đăng nhập để nhận chuyến."
                            )
                            approvalListener?.remove()
                            approvalPollJob?.cancel()
                        }
                    }
                }
            }
    }

    private fun startApprovalRestPolling(phone: String) {
        approvalPollJob?.cancel()
        val variants = phoneVariants(phone)
        approvalPollJob = viewModelScope.launch {
            while (isActive && !_uiState.value.isAuthenticated && _uiState.value.authScreen == AuthScreenType.WAIT_APPROVAL) {
                val res = FirestoreRestClient.findDriverByPhoneVariants("drivers", variants)
                val found = res.getOrNull()
                if (found != null) {
                    val (docId, fields) = found
                    val status = (FirestoreRestClient.readFieldString(fields, "status") ?: "approved").lowercase(Locale.ROOT)
                    if (status != "rejected" && status != "blocked" && status != "pending") {
                        val pending = _uiState.value.pendingRegisteredAccount
                        if (pending != null && normalizePhone(pending.phone) == normalizePhone(phone)) {
                            val approvedAcc = pending.copy(
                                id = docId,
                                dataId = FirestoreRestClient.readFieldString(fields, "id") ?: docId,
                                status = "approved",
                                vehicles = pending.vehicles.map { it.copy(status = VehicleApprovalStatus.OK) }
                            )
                            _uiState.value = _uiState.value.copy(
                                registeredAccounts = _uiState.value.registeredAccounts.map {
                                    if (normalizePhone(it.phone) == normalizePhone(phone)) approvedAcc else it
                                },
                                pendingRegisteredAccount = approvedAcc,
                                authScreen = AuthScreenType.LOGIN,
                                authError = "",
                                authInfo = "Hồ sơ của bạn đã được quản trị viên phê duyệt! Hãy đăng nhập để nhận chuyến."
                            )
                            break
                        }
                    }
                }
                delay(5000L)
            }
        }
    }

    fun checkApprovalStatus() {
        val pending = _uiState.value.pendingRegisteredAccount ?: return
        val variants = phoneVariants(pending.phone)
        val db = firestoreDb
        if (db == null) {
            if (useCloudRestFallback) {
                checkApprovalViaRest(pending)
            } else {
                _uiState.value = _uiState.value.copy(authInfo = "Đang chờ kết nối máy chủ phê duyệt...")
            }
            return
        }

        approvalCheckFallbackJob?.cancel()
        _uiState.value = _uiState.value.copy(isAuthLoading = true, authInfo = "", authError = "")
        var settled = false

        if (useCloudRestFallback) {
            approvalCheckFallbackJob = viewModelScope.launch {
                delay(5000L)
                if (!settled) {
                    settled = true
                    checkApprovalViaRest(pending)
                }
            }
        }

        db.collection("drivers")
            .whereIn("phone", variants)
            .limit(1)
            .get(Source.SERVER)
            .addOnSuccessListener { snap ->
                if (settled) return@addOnSuccessListener
                settled = true
                approvalCheckFallbackJob?.cancel()
                if (!snap.isEmpty) {
                    val doc = snap.documents.first()
                    val status = (safeFieldString(doc, "status") ?: "approved").lowercase(Locale.ROOT)
                    if (status == "rejected" || status == "blocked") {
                        _uiState.value = _uiState.value.copy(
                            isAuthLoading = false,
                            authError = "Hồ sơ của bạn đã bị từ chối hoặc khóa. Vui lòng liên hệ quản trị viên."
                        )
                    } else if (status == "pending") {
                        _uiState.value = _uiState.value.copy(
                            isAuthLoading = false,
                            authInfo = "Hồ sơ vẫn đang chờ quản trị viên phê duyệt."
                        )
                    } else {
                        val approvedAcc = pending.copy(
                            id = doc.id,
                            dataId = safeFieldString(doc, "id") ?: doc.id,
                            status = "approved",
                            vehicles = pending.vehicles.map { it.copy(status = VehicleApprovalStatus.OK) }
                        )
                        _uiState.value = _uiState.value.copy(
                            isAuthLoading = false,
                            registeredAccounts = _uiState.value.registeredAccounts.map {
                                if (normalizePhone(it.phone) == normalizePhone(pending.phone)) approvedAcc else it
                            },
                            pendingRegisteredAccount = approvedAcc,
                            authScreen = AuthScreenType.LOGIN,
                            authError = "",
                            authInfo = "Hồ sơ đã được phê duyệt! Hãy đăng nhập để bắt đầu."
                        )
                    }
                } else {
                    _uiState.value = _uiState.value.copy(
                        isAuthLoading = false,
                        authInfo = "Hồ sơ vẫn đang chờ quản trị viên phê duyệt."
                    )
                }
            }
            .addOnFailureListener {
                if (settled) return@addOnFailureListener
                settled = true
                approvalCheckFallbackJob?.cancel()
                if (useCloudRestFallback) {
                    checkApprovalViaRest(pending)
                } else {
                    _uiState.value = _uiState.value.copy(
                        isAuthLoading = false,
                        authError = "Không thể kiểm tra lúc này. Vui lòng thử lại."
                    )
                }
            }
    }

    private fun checkApprovalViaRest(pending: DriverAccount) {
        _uiState.value = _uiState.value.copy(isAuthLoading = true, authInfo = "", authError = "")
        val variants = phoneVariants(pending.phone)
        viewModelScope.launch {
            val res = FirestoreRestClient.findDriverByPhoneVariants("drivers", variants, pending.pass)
            if (res.isFailure) {
                _uiState.value = _uiState.value.copy(
                    isAuthLoading = false,
                    authError = "Không thể kiểm tra lúc này: ${res.exceptionOrNull()?.localizedMessage ?: "Vui lòng thử lại"}"
                )
                return@launch
            }
            val found = res.getOrNull()
            if (found != null) {
                val (docId, fields) = found
                val status = (FirestoreRestClient.readFieldString(fields, "status") ?: "approved").lowercase(Locale.ROOT)
                if (status == "rejected" || status == "blocked") {
                    _uiState.value = _uiState.value.copy(
                        isAuthLoading = false,
                        authError = "Hồ sơ của bạn đã bị từ chối hoặc khóa. Vui lòng liên hệ quản trị viên."
                    )
                } else if (status == "pending") {
                    _uiState.value = _uiState.value.copy(
                        isAuthLoading = false,
                        authInfo = "Hồ sơ vẫn đang chờ quản trị viên phê duyệt."
                    )
                } else {
                    val approvedAcc = pending.copy(
                        id = docId,
                        dataId = FirestoreRestClient.readFieldString(fields, "id") ?: docId,
                        status = "approved",
                        vehicles = pending.vehicles.map { it.copy(status = VehicleApprovalStatus.OK) }
                    )
                    _uiState.value = _uiState.value.copy(
                        isAuthLoading = false,
                        registeredAccounts = _uiState.value.registeredAccounts.map {
                            if (normalizePhone(it.phone) == normalizePhone(pending.phone)) approvedAcc else it
                        },
                        pendingRegisteredAccount = approvedAcc,
                        authScreen = AuthScreenType.LOGIN,
                        authError = "",
                        authInfo = "Hồ sơ đã được phê duyệt! Hãy đăng nhập để bắt đầu."
                    )
                }
            } else {
                _uiState.value = _uiState.value.copy(
                    isAuthLoading = false,
                    authInfo = "Hồ sơ vẫn đang chờ quản trị viên phê duyệt."
                )
            }
        }
    }

    fun setAuthScreen(screen: AuthScreenType) {
        registerFallbackJob?.cancel()
        loginFallbackJob?.cancel()
        approvalCheckFallbackJob?.cancel()
        _uiState.value = _uiState.value.copy(
            authScreen = screen,
            isAuthLoading = false,
            authError = "",
            authInfo = ""
        )
    }

    fun enterQuickTestMode() {
        registerFallbackJob?.cancel()
        loginFallbackJob?.cancel()
        approvalCheckFallbackJob?.cancel()
        val testAccount = DriverAccount(
            id = "test_driver_closed",
            phone = "0900000000",
            pass = "",
            name = "Tài xế Dùng Thử",
            vehicles = listOf(
                DriverVehicle(VehicleType.BIKE, "29X1-888.88", VehicleApprovalStatus.OK),
                DriverVehicle(VehicleType.CAR, "30A-999.99", VehicleApprovalStatus.OK)
            ),
            status = "approved",
            provinceId = "hanoi",
            zoneName = "Quận Hoàn Kiếm",
            dataId = "test_driver_closed"
        )
        val notif = DriverNotificationItem(
            title = "Chế độ dùng thử (Closed Test)",
            message = "Nhấn 'Tạo chuyến mẫu (Test)' trên bản đồ để kiểm tra nhận chuyến, Google Maps, hoàn thành và cộng mã giảm giá vào ví."
        )
        _uiState.value = _uiState.value.copy(
            isAuthLoading = false,
            isAuthenticated = true,
            isTestMode = true,
            currentAccount = testAccount,
            selectedVehicleType = VehicleType.BIKE,
            isOnline = false,
            isRealtimeConnected = false,
            onlineSeconds = 0,
            activeOffer = null,
            currentTrip = null,
            currentTripStage = TripStage.GOING_TO_PICKUP,
            pendingCompleteTrip = null,
            authError = "",
            authInfo = "",
            currentScreen = ScreenDestination.HOME,
            notifications = listOf(notif) + _uiState.value.notifications
        )
    }

    fun triggerTestTripOffer() {
        val s = _uiState.value
        if (!s.isTestMode || s.activeOffer != null || s.currentTrip != null) return
        val baseLat = s.currentLat
        val baseLng = s.currentLng
        // Pickup ~350m north-east of current GPS, dropoff ~4.2km south-east
        val pickupLat = baseLat + 0.0024
        val pickupLng = baseLng + 0.0021
        val dropoffLat = baseLat + 0.0315
        val dropoffLng = baseLng + 0.0245
        val pickupDist = calculateDistanceMeters(baseLat, baseLng, pickupLat, pickupLng).toInt().coerceAtLeast(150)
        val tripDist = calculateDistanceMeters(pickupLat, pickupLng, dropoffLat, dropoffLng).toInt().coerceAtLeast(1000)
        val offerId = sequenceId++
        val offer = TripOffer(
            id = offerId,
            vt = s.selectedVehicleType,
            a = "15 Tràng Tiền, Hoàn Kiếm, Hà Nội",
            b = "AEON Mall Long Biên, Hà Nội",
            mult = 1.0f,
            amt = 60000L,
            firestoreOrderId = "",
            code = "TEST-${(1000..9999).random()}",
            provinceId = s.currentAccount.provinceId,
            zoneName = s.currentAccount.zoneName,
            serviceType = if (s.selectedVehicleType == VehicleType.CAR) "car" else "bike",
            pickupLat = pickupLat,
            pickupLng = pickupLng,
            dropoffLat = dropoffLat,
            dropoffLng = dropoffLng,
            distanceToCustomerMeters = pickupDist,
            tripDistanceMeters = tripDist,
            discountAmount = 15000L,
            promoCode = "PTSHIP15"
        )
        _uiState.value = s.copy(
            activeOffer = offer,
            offerCountdownSec = 30,
            offeredTripCount = s.offeredTripCount + 1,
            feedbackMessage = "Đã tạo chuyến mẫu (mã giảm giá -15.000đ)."
        )
    }

    fun logout() {
        ordersListener?.remove()
        ordersListener = null
        openOrdersListener?.remove()
        openOrdersListener = null
        ordersPollJob?.cancel()
        ordersWatchdogJob?.cancel()
        approvalPollJob?.cancel()
        loginFallbackJob?.cancel()
        registerFallbackJob?.cancel()
        approvalCheckFallbackJob?.cancel()
        val acc = _uiState.value.currentAccount
        if (_uiState.value.isOnline && !_uiState.value.isTestMode) {
            sendDriverLocation(acc.id, _uiState.value.currentLat, _uiState.value.currentLng, isOnline = false)
        }
        _uiState.value = _uiState.value.copy(
            isAuthenticated = false,
            isTestMode = false,
            isOnline = false,
            isRealtimeConnected = false,
            onlineSeconds = 0,
            activeOffer = null,
            currentTrip = null,
            currentTripStage = TripStage.GOING_TO_PICKUP,
            pendingCompleteTrip = null,
            authScreen = AuthScreenType.LOGIN,
            currentScreen = ScreenDestination.HOME,
            authError = "",
            authInfo = ""
        )
    }

    // --- Vehicle Type Selection ---

    fun setVehicleType(vt: VehicleType) {
        if (_uiState.value.isOnline) return
        _uiState.value = _uiState.value.copy(selectedVehicleType = vt)
    }

    fun approveVehicle(index: Int) {
        val acc = _uiState.value.currentAccount
        if (index !in acc.vehicles.indices) return
        val updatedVehicles = acc.vehicles.toMutableList()
        updatedVehicles[index] = updatedVehicles[index].copy(status = VehicleApprovalStatus.OK)
        val updatedAcc = acc.copy(vehicles = updatedVehicles)

        _uiState.value = _uiState.value.copy(
            currentAccount = updatedAcc,
            registeredAccounts = _uiState.value.registeredAccounts.map { if (it.phone == acc.phone) updatedAcc else it }
        )
    }

    fun addVehicle(vt: VehicleType, plateInput: String) {
        val p = plateInput.trim().uppercase()
        if (p.length < 4) {
            _uiState.value = _uiState.value.copy(walletMessage = "Vui lòng nhập biển số xe hợp lệ.")
            return
        }
        val acc = _uiState.value.currentAccount
        val newVehicles = acc.vehicles + DriverVehicle(vt, p, VehicleApprovalStatus.PENDING)
        val updatedAcc = acc.copy(vehicles = newVehicles)

        val db = firestoreDb
        if (db != null) {
            db.collection("drivers").document(acc.id).set(
                mapOf(
                    "pendingVehicleType" to vt.code,
                    "pendingVehiclePlate" to p,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).addOnFailureListener {
                if (useCloudRestFallback) {
                    viewModelScope.launch {
                        FirestoreRestClient.syncPendingVehicleRequest(acc.id, acc.phone, vt.code, p)
                    }
                }
            }
        } else if (useCloudRestFallback) {
            viewModelScope.launch {
                FirestoreRestClient.syncPendingVehicleRequest(acc.id, acc.phone, vt.code, p)
            }
        }

        _uiState.value = _uiState.value.copy(
            currentAccount = updatedAcc,
            registeredAccounts = _uiState.value.registeredAccounts.map { if (it.phone == acc.phone) updatedAcc else it },
            walletMessage = "Đã gửi yêu cầu đăng ký phương tiện mới cho quản trị viên."
        )
    }

    // --- Online & Trip Flow ---

    fun toggleOnline() {
        val nextOnline = !_uiState.value.isOnline
        val acc = _uiState.value.currentAccount
        _uiState.value = _uiState.value.copy(
            isOnline = nextOnline,
            onlineSeconds = 0,
            activeOffer = null,
            isRealtimeConnected = if (nextOnline) _uiState.value.isRealtimeConnected else false
        )
        if (nextOnline) {
            if (_uiState.value.isTestMode) {
                _uiState.value = _uiState.value.copy(
                    isRealtimeConnected = false,
                    feedbackMessage = "Chế độ Test đang bật nhận chuyến. Nhấn 'Tạo chuyến mẫu (Test)' để thử ngay."
                )
                return
            }
            val vehicleCodes = _uiState.value.approvedVehicles.map { it.type.code }.distinct()
            val db = firestoreDb
            val roundedLat = Math.round(_uiState.value.currentLat * 100000.0) / 100000.0
            val roundedLng = Math.round(_uiState.value.currentLng * 100000.0) / 100000.0
            if (db != null) {
                db.collection("drivers").document(acc.id).set(
                    mapOf(
                        "id" to acc.id,
                        "name" to acc.name,
                        "phone" to acc.phone,
                        "provinceId" to acc.provinceId,
                        "zoneName" to acc.zoneName,
                        "vehicleTypes" to vehicleCodes,
                        "online" to true,
                        "status" to "active",
                        "lat" to roundedLat,
                        "lng" to roundedLng,
                        "pickupRadiusMeters" to _uiState.value.pickupRadiusMeters,
                        "autoAcceptEnabled" to _uiState.value.effectiveAutoAcceptEnabled,
                        "acceptanceRatePercent" to _uiState.value.acceptanceRatePercent,
                        "bikerEnabled" to _uiState.value.bikerEnabled,
                        "delivery2hEnabled" to _uiState.value.delivery2hEnabled,
                        "locUpdatedAt" to System.currentTimeMillis(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                )
            }
            if (useCloudRestFallback) {
                viewModelScope.launch {
                    FirestoreRestClient.updateDriverPresence(
                        driverId = acc.id,
                        lat = roundedLat,
                        lng = roundedLng,
                        isOnline = true,
                        account = acc,
                        approvedVehicleCodes = vehicleCodes
                    )
                    FirestoreRestClient.syncDriverDispatchPreferences(
                        driverId = acc.id,
                        phone = acc.phone,
                        pickupRadiusMeters = _uiState.value.pickupRadiusMeters,
                        autoAcceptEnabled = _uiState.value.effectiveAutoAcceptEnabled,
                        bikerEnabled = _uiState.value.bikerEnabled,
                        delivery2hEnabled = _uiState.value.delivery2hEnabled
                    )
                }
            }
            startRealtimeOrdersListener(acc)
        } else {
            ordersListener?.remove()
            ordersListener = null
            openOrdersListener?.remove()
            openOrdersListener = null
            ordersPollJob?.cancel()
            ordersWatchdogJob?.cancel()
            sendDriverLocation(acc.id, _uiState.value.currentLat, _uiState.value.currentLng, isOnline = false)
        }
    }

    fun acceptOffer() {
        val currentState = _uiState.value
        val offer = currentState.activeOffer ?: return
        val acc = currentState.currentAccount
        val rate = currentState.commissionRate.toLong()

        _uiState.value = currentState.copy(
            currentTrip = offer,
            currentTripStage = TripStage.GOING_TO_PICKUP,
            pendingCompleteTrip = null,
            activeOffer = null,
            acceptedTripCount = currentState.acceptedTripCount + 1
        )

        if (offer.firestoreOrderId.isNotEmpty()) {
            val db = firestoreDb
            if (db != null) {
                PtshipOrderBridge.acceptOrder(
                    db = db,
                    orderId = offer.firestoreOrderId,
                    driverId = acc.id,
                    driverName = acc.name,
                    driverRate = rate,
                    onSuccess = {
                        // Claimed atomically via Firestore transaction
                    },
                    onError = { err ->
                        val msg = err.message.orEmpty()
                        val isConflict = err is IllegalStateException ||
                            msg.contains("tài xế khác", ignoreCase = true) ||
                            msg.contains("không còn khả dụng", ignoreCase = true)
                        if (isConflict) {
                            val now = _uiState.value
                            val notif = DriverNotificationItem(
                                title = "Không thể nhận đơn ${offer.code}",
                                message = msg.ifBlank { "Đơn đã được tài xế khác nhận." }
                            )
                            _uiState.value = now.copy(
                                currentTrip = if (now.currentTrip?.firestoreOrderId == offer.firestoreOrderId) null else now.currentTrip,
                                acceptedTripCount = (now.acceptedTripCount - 1).coerceAtLeast(0),
                                rejectedOrderIds = now.rejectedOrderIds + offer.firestoreOrderId,
                                feedbackMessage = notif.message,
                                notifications = listOf(notif) + now.notifications
                            )
                        } else if (useCloudRestFallback) {
                            viewModelScope.launch {
                                FirestoreRestClient.acceptOrderRest(
                                    orderId = offer.firestoreOrderId,
                                    driverId = acc.id,
                                    driverName = acc.name,
                                    driverRate = rate,
                                    amount = offer.amt
                                )
                            }
                        }
                    }
                )
            }
            if (useCloudRestFallback && (db == null || !currentState.isRealtimeConnected)) {
                viewModelScope.launch {
                    FirestoreRestClient.acceptOrderRest(
                        orderId = offer.firestoreOrderId,
                        driverId = acc.id,
                        driverName = acc.name,
                        driverRate = rate,
                        amount = offer.amt
                    )
                }
            }
        }
    }

    fun rejectOffer() {
        val offer = _uiState.value.activeOffer
        val updatedRejected = if (offer != null && offer.firestoreOrderId.isNotEmpty()) {
            _uiState.value.rejectedOrderIds + offer.firestoreOrderId
        } else {
            _uiState.value.rejectedOrderIds
        }
        val current = _uiState.value
        val forceAuto = current.isAutoAcceptForced
        val nextNotifications = if (forceAuto && !current.autoAcceptEnabled) {
            listOf(
                DriverNotificationItem(
                    title = "Đã bật tự động nhận đơn bắt buộc",
                    message = "Tỷ lệ nhận chuyến hiện là ${current.acceptanceRatePercent}% (dưới 67%). Vui lòng đạt từ 67% trở lên để tắt chế độ này."
                )
            ) + current.notifications
        } else {
            current.notifications
        }
        _uiState.value = current.copy(
            activeOffer = null,
            rejectedOrderIds = updatedRejected,
            autoAcceptEnabled = if (forceAuto) true else current.autoAcceptEnabled,
            notifications = nextNotifications
        )
        if (forceAuto) {
            syncDispatchPreferencesToCloud()
        }
    }

    fun markArrivedPickup() {
        val current = _uiState.value
        val trip = current.currentTrip ?: return
        _uiState.value = current.copy(currentTripStage = TripStage.ARRIVED_PICKUP)
        if (trip.firestoreOrderId.isNotEmpty()) {
            val db = firestoreDb
            if (db != null) {
                db.collection("orders").document(trip.firestoreOrderId)
                    .update("status", "arrived", "arrivedAt", FieldValue.serverTimestamp(), "updatedAt", FieldValue.serverTimestamp())
                    .addOnFailureListener {
                        if (useCloudRestFallback) {
                            viewModelScope.launch {
                                FirestoreRestClient.updateOrderStatus(trip.firestoreOrderId, "arrived")
                            }
                        }
                    }
            } else if (useCloudRestFallback) {
                viewModelScope.launch {
                    FirestoreRestClient.updateOrderStatus(trip.firestoreOrderId, "arrived")
                }
            }
        }
    }

    fun markPickedUp() {
        val current = _uiState.value
        val trip = current.currentTrip ?: return
        _uiState.value = current.copy(currentTripStage = TripStage.PICKED_UP)
        if (trip.firestoreOrderId.isNotEmpty()) {
            val db = firestoreDb
            if (db != null) {
                db.collection("orders").document(trip.firestoreOrderId)
                    .update("status", "picked_up", "pickedUpAt", FieldValue.serverTimestamp(), "updatedAt", FieldValue.serverTimestamp())
                    .addOnFailureListener {
                        if (useCloudRestFallback) {
                            viewModelScope.launch {
                                FirestoreRestClient.updateOrderStatus(trip.firestoreOrderId, "picked_up")
                            }
                        }
                    }
            } else if (useCloudRestFallback) {
                viewModelScope.launch {
                    FirestoreRestClient.updateOrderStatus(trip.firestoreOrderId, "picked_up")
                }
            }
        }
    }

    fun openCompleteSummary() {
        val current = _uiState.value
        val trip = current.currentTrip ?: return
        _uiState.value = current.copy(pendingCompleteTrip = trip)
    }

    fun dismissCompleteSummary() {
        _uiState.value = _uiState.value.copy(pendingCompleteTrip = null)
    }

    fun completeTrip() {
        val trip = _uiState.value.pendingCompleteTrip ?: _uiState.value.currentTrip ?: return
        val discount = trip.discountAmount.coerceAtLeast(0L)
        val net = trip.netAmount(_uiState.value.commissionRate)
        val comm = trip.commissionAmount(_uiState.value.commissionRate)
        val acc = _uiState.value.currentAccount

        val db = if (_uiState.value.isTestMode) null else firestoreDb
        if (db != null) {
            if (trip.firestoreOrderId.isNotEmpty()) {
                val orderId = trip.firestoreOrderId
                val orderRef = db.collection("orders").document(orderId)
                var settled = false
                val triggerRestComplete: () -> Unit = {
                    if (!settled && useCloudRestFallback) {
                        settled = true
                        viewModelScope.launch {
                            FirestoreRestClient.completeOrderWithLedger(
                                orderId = orderId,
                                driverId = trip.driverId.ifEmpty { acc.id },
                                driverName = trip.driverName.ifEmpty { acc.name },
                                provinceId = trip.provinceId,
                                amount = trip.amt,
                                commissionAmount = comm,
                                driverNet = net
                            )
                        }
                    }
                }
                val timeoutJob = if (useCloudRestFallback) {
                    viewModelScope.launch {
                        delay(5000L)
                        triggerRestComplete()
                    }
                } else null

                orderRef.get(Source.SERVER).addOnSuccessListener { snap ->
                    timeoutJob?.cancel()
                    if (settled) return@addOnSuccessListener
                    if (!snap.exists()) {
                        triggerRestComplete()
                        return@addOnSuccessListener
                    }
                    val currentStatus = (safeFieldString(snap, "status") ?: "going").lowercase(Locale.ROOT)
                    if (currentStatus == "done" || currentStatus == "completed" || currentStatus == "cancelled") {
                        settled = true
                        return@addOnSuccessListener
                    }
                    val orderAmt = snap.getLong("amount") ?: snap.getDouble("amount")?.toLong() ?: trip.amt
                    val orderComm = snap.getLong("commissionAmount") ?: snap.getDouble("commissionAmount")?.toLong() ?: comm
                    val orderNet = snap.getLong("driverNet") ?: snap.getDouble("driverNet")?.toLong() ?: net
                    val batch = db.batch()
                    batch.update(orderRef, mapOf("status" to "done", "updatedAt" to FieldValue.serverTimestamp()))
                    batch.set(
                        db.collection("ledger").document("led_" + orderId),
                        mapOf(
                            "id" to "led_" + orderId,
                            "orderId" to (safeFieldString(snap, "id") ?: orderId),
                            "driverId" to (safeFieldString(snap, "driverId") ?: if (trip.driverId.isNotEmpty()) trip.driverId else acc.id),
                            "driverName" to (safeFieldString(snap, "driverName") ?: if (trip.driverName.isNotEmpty()) trip.driverName else acc.name),
                            "provinceId" to (safeFieldString(snap, "provinceId") ?: trip.provinceId),
                            "amount" to orderAmt,
                            "discountAmount" to discount,
                            "promoCode" to trip.promoCode,
                            "commissionAmount" to orderComm,
                            "driverNet" to orderNet,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                    batch.commit().addOnSuccessListener {
                        settled = true
                    }.addOnFailureListener {
                        if (!settled && useCloudRestFallback) {
                            settled = true
                            viewModelScope.launch {
                                FirestoreRestClient.completeOrderWithLedger(
                                    orderId = orderId,
                                    driverId = trip.driverId.ifEmpty { acc.id },
                                    driverName = trip.driverName.ifEmpty { acc.name },
                                    provinceId = trip.provinceId,
                                    amount = orderAmt,
                                    commissionAmount = orderComm,
                                    driverNet = orderNet
                                )
                            }
                        }
                    }
                }.addOnFailureListener {
                    timeoutJob?.cancel()
                    triggerRestComplete()
                }
            } else {
                val manualOrderId = "ord_man_" + Date().time.toString(36)
                val batch = db.batch()
                batch.set(
                    db.collection("orders").document(manualOrderId),
                    mapOf(
                        "id" to manualOrderId,
                        "code" to "ORD-${trip.id}",
                        "driverId" to acc.id,
                        "driverName" to acc.name,
                        "provinceId" to acc.provinceId,
                        "zoneName" to trip.a,
                        "amount" to trip.amt,
                        "commissionRate" to _uiState.value.commissionRate,
                        "commissionAmount" to comm,
                        "driverNet" to net,
                        "status" to "done",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    db.collection("ledger").document("led_" + manualOrderId),
                    mapOf(
                        "id" to "led_" + manualOrderId,
                        "orderId" to manualOrderId,
                        "driverId" to acc.id,
                        "driverName" to acc.name,
                        "provinceId" to acc.provinceId,
                        "amount" to trip.amt,
                        "commissionAmount" to comm,
                        "driverNet" to net,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.commit()
            }
        } else if (useCloudRestFallback && trip.firestoreOrderId.isNotEmpty()) {
            viewModelScope.launch {
                FirestoreRestClient.completeOrderWithLedger(
                    orderId = trip.firestoreOrderId,
                    driverId = trip.driverId.ifEmpty { acc.id },
                    driverName = trip.driverName.ifEmpty { acc.name },
                    provinceId = trip.provinceId,
                    amount = trip.amt,
                    commissionAmount = comm,
                    driverNet = net
                )
            }
        }

        val completed = CompletedTrip(
            id = trip.id,
            time = currentTimeString(),
            a = trip.a,
            b = trip.b,
            amt = trip.amt,
            net = net,
            vt = trip.vt,
            firestoreOrderId = trip.firestoreOrderId,
            code = trip.code,
            discountAmount = discount,
            promoCode = trip.promoCode,
            pickupDistanceMeters = trip.distanceToCustomerMeters,
            tripDistanceMeters = trip.resolvedTripDistanceMeters()
        )

        val walletTx = WalletHistory(
            time = currentTimeString(),
            title = if (trip.code.isNotEmpty()) "Thu nhập đơn ${trip.code}" else "Thu nhập chuyến #${trip.id}",
            amount = net
        )

        val addedWalletItems = buildList {
            if (discount > 0L) {
                val promoLabel = if (trip.promoCode.isNotEmpty()) " (${trip.promoCode})" else ""
                val orderLabel = if (trip.code.isNotEmpty()) " đơn ${trip.code}" else " chuyến #${trip.id}"
                add(
                    WalletHistory(
                        time = currentTimeString(),
                        title = "Cộng tiền giảm giá$promoLabel$orderLabel",
                        amount = discount
                    )
                )
            }
            add(walletTx)
        }

        val notifMessage = if (discount > 0L) {
            "Thực nhận ${formatVnd(net)} • Cộng ví mã giảm giá +${formatVnd(discount)}."
        } else {
            "Bạn nhận ${formatVnd(net)} sau chiết khấu ${_uiState.value.commissionRate}%."
        }

        val notif = DriverNotificationItem(
            title = if (trip.code.isNotEmpty()) "Hoàn thành đơn ${trip.code}" else "Hoàn thành chuyến #${trip.id}",
            message = notifMessage
        )

        _uiState.value = _uiState.value.copy(
            currentTrip = null,
            currentTripStage = TripStage.GOING_TO_PICKUP,
            pendingCompleteTrip = null,
            walletBalance = _uiState.value.walletBalance + net + discount,
            todayIncome = _uiState.value.todayIncome + net,
            totalCommissionPaid = _uiState.value.totalCommissionPaid + comm,
            tripHistory = listOf(completed) + _uiState.value.tripHistory,
            walletHistory = addedWalletItems + _uiState.value.walletHistory,
            notifications = listOf(notif) + _uiState.value.notifications
        )
    }

    fun cancelTrip() {
        val trip = _uiState.value.currentTrip
        val updatedRejected = if (trip != null && trip.firestoreOrderId.isNotEmpty()) {
            val db = firestoreDb
            if (db != null) {
                db.collection("orders").document(trip.firestoreOrderId)
                    .update("status", "cancelled", "updatedAt", FieldValue.serverTimestamp())
                    .addOnFailureListener {
                        if (useCloudRestFallback) {
                            viewModelScope.launch { FirestoreRestClient.updateOrderStatus(trip.firestoreOrderId, "cancelled") }
                        }
                    }
            } else if (useCloudRestFallback) {
                viewModelScope.launch { FirestoreRestClient.updateOrderStatus(trip.firestoreOrderId, "cancelled") }
            }
            _uiState.value.rejectedOrderIds + trip.firestoreOrderId
        } else {
            _uiState.value.rejectedOrderIds
        }
        _uiState.value = _uiState.value.copy(
            currentTrip = null,
            currentTripStage = TripStage.GOING_TO_PICKUP,
            pendingCompleteTrip = null,
            rejectedOrderIds = updatedRejected
        )
    }

    override fun onCleared() {
        super.onCleared()
        tickerJob?.cancel()
        registerFallbackJob?.cancel()
        loginFallbackJob?.cancel()
        approvalCheckFallbackJob?.cancel()
        ordersPollJob?.cancel()
        ordersWatchdogJob?.cancel()
        approvalPollJob?.cancel()
        demandPollJob?.cancel()
        ordersListener?.remove()
        openOrdersListener?.remove()
        approvalListener?.remove()
        demandListener?.remove()
    }

    fun createManualRide(pickup: String, dropoff: String, priceStr: String) {
        if (_uiState.value.currentTrip != null) return
        val p = priceStr.trim().toLongOrNull()
        if (p == null || p <= 0L) {
            _uiState.value = _uiState.value.copy(walletMessage = "Vui lòng nhập giá cuốc hợp lệ.")
            return
        }

        val a = pickup.trim().ifEmpty { "Điểm đón trực tiếp" }
        val b = dropoff.trim().ifEmpty { "Điểm đến" }

        val trip = TripOffer(
            id = sequenceId++,
            vt = _uiState.value.selectedVehicleType,
            a = a,
            b = b,
            mult = 1.0f,
            amt = p
        )

        _uiState.value = _uiState.value.copy(
            currentTrip = trip,
            currentScreen = ScreenDestination.HOME,
            walletMessage = ""
        )
    }

    // --- Navigation & Views ---

    fun navigateTo(screen: ScreenDestination) {
        _uiState.value = _uiState.value.copy(
            backScreen = _uiState.value.currentScreen,
            currentScreen = screen,
            walletMessage = ""
        )
    }

    fun navigateBack() {
        _uiState.value = _uiState.value.copy(
            currentScreen = _uiState.value.backScreen,
            backScreen = ScreenDestination.HOME,
            walletMessage = ""
        )
    }

    // --- Wallet & Features ---

    fun deposit(amountStr: String) {
        val amt = amountStr.trim().toLongOrNull()
        if (amt == null || amt <= 0L) {
            _uiState.value = _uiState.value.copy(walletMessage = "Vui lòng nhập số tiền cần nạp.")
            return
        }

        val tx = WalletHistory(
            time = currentTimeString(),
            title = "Nạp tiền vào ví",
            amount = amt
        )

        _uiState.value = _uiState.value.copy(
            walletBalance = _uiState.value.walletBalance + amt,
            walletHistory = listOf(tx) + _uiState.value.walletHistory,
            walletMessage = "Nạp thành công ${formatVnd(amt)} vào ví."
        )
    }

    fun withdraw(amountStr: String) {
        val amt = amountStr.trim().toLongOrNull()
        if (amt == null || amt <= 0L) {
            _uiState.value = _uiState.value.copy(walletMessage = "Vui lòng nhập số tiền cần rút.")
            return
        }

        if (amt > _uiState.value.walletBalance) {
            _uiState.value = _uiState.value.copy(walletMessage = "Số dư không đủ để rút ${formatVnd(amt)}.")
            return
        }

        val tx = WalletHistory(
            time = currentTimeString(),
            title = "Rút tiền về tài khoản",
            amount = -amt
        )

        _uiState.value = _uiState.value.copy(
            walletBalance = _uiState.value.walletBalance - amt,
            walletHistory = listOf(tx) + _uiState.value.walletHistory,
            walletMessage = "Đã gửi yêu cầu rút ${formatVnd(amt)} thành công."
        )
    }

    fun toggleWalletEye() {
        _uiState.value = _uiState.value.copy(isWalletEyeHidden = !_uiState.value.isWalletEyeHidden)
    }

    fun toggleSound() {
        _uiState.value = _uiState.value.copy(soundEnabled = !_uiState.value.soundEnabled)
    }

    private fun syncDispatchPreferencesToCloud() {
        val s = _uiState.value
        if (!s.isAuthenticated) return
        val acc = s.currentAccount
        val db = firestoreDb
        if (db != null) {
            db.collection("drivers").document(acc.id).set(
                mapOf(
                    "pickupRadiusMeters" to s.pickupRadiusMeters,
                    "autoAcceptEnabled" to s.effectiveAutoAcceptEnabled,
                    "acceptanceRatePercent" to s.acceptanceRatePercent,
                    "bikerEnabled" to s.bikerEnabled,
                    "delivery2hEnabled" to s.delivery2hEnabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).addOnFailureListener {
                if (useCloudRestFallback) {
                    viewModelScope.launch {
                        FirestoreRestClient.syncDriverDispatchPreferences(
                            driverId = acc.id,
                            phone = acc.phone,
                            pickupRadiusMeters = s.pickupRadiusMeters,
                            autoAcceptEnabled = s.effectiveAutoAcceptEnabled,
                            bikerEnabled = s.bikerEnabled,
                            delivery2hEnabled = s.delivery2hEnabled
                        )
                    }
                }
            }
        } else if (useCloudRestFallback) {
            viewModelScope.launch {
                FirestoreRestClient.syncDriverDispatchPreferences(
                    driverId = acc.id,
                    phone = acc.phone,
                    pickupRadiusMeters = s.pickupRadiusMeters,
                    autoAcceptEnabled = s.effectiveAutoAcceptEnabled,
                    bikerEnabled = s.bikerEnabled,
                    delivery2hEnabled = s.delivery2hEnabled
                )
            }
        }
    }

    fun setPickupRadius(meters: Int) {
        val clamped = meters.coerceIn(500, 800)
        _uiState.value = _uiState.value.copy(pickupRadiusMeters = clamped)
        syncDispatchPreferencesToCloud()
    }

    fun recordAcceptanceStatsForTesting(offered: Int, accepted: Int) {
        val next = _uiState.value.copy(
            offeredTripCount = offered.coerceAtLeast(0),
            acceptedTripCount = accepted.coerceIn(0, offered.coerceAtLeast(0))
        )
        _uiState.value = next.copy(
            autoAcceptEnabled = if (next.isAutoAcceptForced) true else next.autoAcceptEnabled
        )
    }

    fun toggleAutoAccept() {
        val s = _uiState.value
        if (s.isAutoAcceptForced) {
            _uiState.value = s.copy(
                autoAcceptEnabled = true,
                walletMessage = "Tỷ lệ nhận chuyến dưới 67% (${s.acceptanceRatePercent}%) — bắt buộc bật tự động nhận đơn."
            )
            syncDispatchPreferencesToCloud()
            return
        }
        _uiState.value = s.copy(autoAcceptEnabled = !s.autoAcceptEnabled)
        syncDispatchPreferencesToCloud()
    }

    fun toggleBiker() {
        val s = _uiState.value
        _uiState.value = s.copy(bikerEnabled = !s.bikerEnabled)
        syncDispatchPreferencesToCloud()
    }

    fun toggleDelivery2h() {
        val s = _uiState.value
        _uiState.value = s.copy(delivery2hEnabled = !s.delivery2hEnabled)
        syncDispatchPreferencesToCloud()
    }

    fun updateLinkedBank(name: String, number: String, bank: String) {
        val cleanName = name.trim().uppercase()
        val cleanNum = number.trim().filter { it.isDigit() }
        val cleanBank = bank.trim()
        if (cleanName.length < 3 || cleanNum.length < 8) {
            _uiState.value = _uiState.value.copy(walletMessage = "Vui lòng nhập tên chủ tài khoản và số tài khoản ngân hàng hợp lệ.")
            return
        }
        val acc = _uiState.value.currentAccount
        val db = firestoreDb
        if (db != null) {
            db.collection("drivers").document(acc.id).set(
                mapOf(
                    "bankName" to cleanBank,
                    "bankNumber" to cleanNum,
                    "bankAccountName" to cleanName,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).addOnFailureListener {
                if (useCloudRestFallback) {
                    viewModelScope.launch {
                        FirestoreRestClient.syncDriverBankRequest(acc.id, acc.phone, cleanBank, cleanNum, cleanName)
                    }
                }
            }
        } else if (useCloudRestFallback) {
            viewModelScope.launch {
                FirestoreRestClient.syncDriverBankRequest(acc.id, acc.phone, cleanBank, cleanNum, cleanName)
            }
        }

        _uiState.value = _uiState.value.copy(
            bankAccountName = cleanName,
            bankNumber = cleanNum,
            bankName = cleanBank.ifEmpty { "Ngân hàng liên kết" },
            walletMessage = "Đã cập nhật liên kết tài khoản ngân hàng và gửi thông tin về quản trị viên thành công."
        )
    }

    fun toggleAutoDepositWithdraw(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(
            isAutoDepositWithdrawEnabled = enabled,
            walletMessage = if (enabled) "Đã bật tính năng nạp rút tự động qua ngân hàng liên kết." else "Đã tắt tính năng tự động."
        )
    }

    fun addFavorite(dest: String) {
        val trimmed = dest.trim()
        if (trimmed.isNotEmpty()) {
            _uiState.value = _uiState.value.copy(
                favoriteDestinations = _uiState.value.favoriteDestinations + trimmed
            )
        }
    }

    fun deleteFavorite(index: Int) {
        if (index in _uiState.value.favoriteDestinations.indices) {
            val list = _uiState.value.favoriteDestinations.toMutableList()
            list.removeAt(index)
            _uiState.value = _uiState.value.copy(favoriteDestinations = list)
        }
    }

    fun submitMapContribution(desc: String) {
        if (desc.trim().isNotEmpty()) {
            _uiState.value = _uiState.value.copy(walletMessage = "Đã gửi đóng góp, cảm ơn bạn.")
        }
    }

    // --- Map Controls ---

    fun zoomIn() {
        val z = (_uiState.value.mapZoom * 1.35f).coerceIn(0.25f, 4.0f)
        _uiState.value = _uiState.value.copy(mapZoom = z)
    }

    fun zoomOut() {
        val z = (_uiState.value.mapZoom * 0.74f).coerceIn(0.25f, 4.0f)
        _uiState.value = _uiState.value.copy(mapZoom = z)
    }

    fun pinchZoom(scaleChange: Float) {
        val z = (_uiState.value.mapZoom * scaleChange).coerceIn(0.25f, 4.0f)
        _uiState.value = _uiState.value.copy(mapZoom = z)
    }

    fun recenterMap() {
        _uiState.value = _uiState.value.copy(mapPanX = 0f, mapPanY = 0f, mapZoom = 1.0f)
    }

    fun panMap(dx: Float, dy: Float) {
        _uiState.value = _uiState.value.copy(
            mapPanX = (_uiState.value.mapPanX + dx).coerceIn(-2500f, 2500f),
            mapPanY = (_uiState.value.mapPanY + dy).coerceIn(-2500f, 2500f)
        )
    }
}
