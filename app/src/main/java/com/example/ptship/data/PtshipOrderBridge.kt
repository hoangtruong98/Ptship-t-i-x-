package com.example.ptship.data

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration

// ===== KẾT NỐI TRỰC TIẾP KHÁCH HÀNG ⇄ TÀI XẾ (ANDROID KOTLIN) =====
// Dùng chung cơ sở dữ liệu Firestore với App Khách hàng, App Tài xế & App Cửa hàng
object PtshipOrderBridge {
    const val SHARED_DB_ID = PtShipFirebase.DATABASE_ID

    private val OPEN_ORDER_STATUSES = setOf(
        "going",
        "pending",
        "assigned",
        "ready",
        "confirmed",
        "waiting_driver"
    )

    fun getDb(context: Context): FirebaseFirestore {
        PtShipFirebase.init(context)?.let { return it }
        val app = FirebaseApp.getApps(context).firstOrNull()
            ?: FirebaseApp.initializeApp(context)
            ?: FirebaseApp.getInstance()
        return FirebaseFirestore.getInstance(app, SHARED_DB_ID)
    }

    // APP KHÁCH: Tạo chuyến gửi tới tài xế (driverId = "" nếu để tài xế trong tỉnh tự nhận)
    fun bookTrip(
        db: FirebaseFirestore,
        provinceId: String,
        zoneName: String,
        baseAmount: Long,
        multiplier: Double = 1.0,
        driverId: String = "",
        driverName: String = "Chờ tài xế nhận",
        commissionRate: Long = 20L,
        onDone: (String) -> Unit,
        onError: (Exception) -> Unit
    ) {
        val orderId = "ord_" + java.lang.Long.toString(System.currentTimeMillis(), 36)
        val amount = kotlin.math.round(baseAmount * multiplier.coerceAtLeast(1.0)).toLong()
        val commission = (amount * commissionRate) / 100
        val data = hashMapOf<String, Any>(
            "id" to orderId,
            "code" to "ORD-" + (1000..9999).random(),
            "driverId" to driverId,
            "driverName" to driverName,
            "provinceId" to provinceId,
            "zoneName" to zoneName.ifBlank { "Trung tâm" },
            "baseAmount" to baseAmount,
            "multiplier" to multiplier.coerceAtLeast(1.0),
            "amount" to amount,
            "commissionRate" to commissionRate,
            "commissionAmount" to commission,
            "driverNet" to (amount - commission),
            "status" to "going",
            "source" to "customer",
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        db.collection("orders").document(orderId).set(data)
            .addOnSuccessListener { onDone(orderId) }
            .addOnFailureListener { onError(it) }
    }

    // APP KHÁCH: Lắng nghe đơn + GPS tài xế nhận chuyến theo thời gian thực
    fun listenTripAndDriverGps(
        db: FirebaseFirestore,
        orderId: String,
        onOrder: (Map<String, Any>) -> Unit,
        onDriverGps: (Double, Double, String) -> Unit
    ): Pair<ListenerRegistration, () -> Unit> {
        var driverReg: ListenerRegistration? = null
        var currentDriverId = ""
        val orderReg = db.collection("orders").document(orderId)
            .addSnapshotListener { snap, _ ->
                val data = snap?.data ?: return@addSnapshotListener
                onOrder(data)
                val nextId = data["driverId"] as? String ?: ""
                if (nextId.isNotEmpty() && nextId != currentDriverId) {
                    driverReg?.remove()
                    currentDriverId = nextId
                    driverReg = db.collection("drivers").document(nextId)
                        .addSnapshotListener { dSnap, _ ->
                            val d = dSnap?.data ?: return@addSnapshotListener
                            val lat = (d["lat"] as? Number)?.toDouble() ?: return@addSnapshotListener
                            val lng = (d["lng"] as? Number)?.toDouble() ?: return@addSnapshotListener
                            val name = d["name"] as? String ?: "Tài xế"
                            onDriverGps(lat, lng, name)
                        }
                }
            }
        return orderReg to { orderReg.remove(); driverReg?.remove() }
    }

    // APP TÀI XẾ: Nghe các đơn chờ nhận trong tỉnh (driverId == "")
    fun listenOpenOrders(
        db: FirebaseFirestore,
        provinceId: String,
        onOrders: (List<Map<String, Any>>) -> Unit
    ): ListenerRegistration {
        return db.collection("orders")
            .whereEqualTo("provinceId", provinceId)
            .whereEqualTo("driverId", "")
            .limit(30)
            .addSnapshotListener { snap, _ ->
                val list = snap?.documents
                    ?.mapNotNull { it.data?.plus("id" to it.id) }
                    ?.filter {
                        val status = (it["status"] as? String ?: "going").lowercase()
                        status in OPEN_ORDER_STATUSES
                    }
                    .orEmpty()
                onOrders(list)
            }
    }

    // APP TÀI XẾ: Nhận chuyến an toàn bằng Transaction (tránh 2 tài xế nhận trùng)
    fun acceptOrder(
        db: FirebaseFirestore,
        orderId: String,
        driverId: String,
        driverName: String,
        driverRate: Long = 20L,
        onSuccess: () -> Unit,
        onError: (Exception) -> Unit
    ) {
        val ref = db.collection("orders").document(orderId)
        db.runTransaction { tx ->
            val snap = tx.get(ref)
            val status = (snap.getString("status") ?: "").lowercase()
            val currentDriver = snap.getString("driverId") ?: ""
            if (status !in OPEN_ORDER_STATUSES) {
                throw IllegalStateException("Đơn không còn khả dụng")
            }
            if (currentDriver.isNotEmpty() && currentDriver != driverId) {
                throw IllegalStateException("Đã có tài xế khác nhận đơn")
            }
            val amount = snap.getLong("amount")
                ?: snap.getDouble("amount")?.toLong()
                ?: snap.getLong("shippingFee")
                ?: snap.getDouble("shippingFee")?.toLong()
                ?: snap.getLong("deliveryFee")
                ?: snap.getDouble("deliveryFee")?.toLong()
                ?: snap.getLong("total")
                ?: snap.getDouble("total")?.toLong()
                ?: 0L
            val commission = (amount * driverRate) / 100
            tx.update(
                ref,
                mapOf(
                    "driverId" to driverId,
                    "driverName" to driverName,
                    "commissionRate" to driverRate,
                    "commissionAmount" to commission,
                    "driverNet" to (amount - commission),
                    "status" to "going",
                    "acceptedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }.addOnSuccessListener { onSuccess() }.addOnFailureListener { onError(it) }
    }
}
