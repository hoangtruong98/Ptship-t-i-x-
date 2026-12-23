package com.example.ptship.model

import java.text.NumberFormat
import java.util.Locale

enum class VehicleType(val code: String, val labelVi: String, val icon: String) {
    BIKE("bike", "Xe máy", "🛵"),
    CAR("car", "Ô tô", "🚗")
}

enum class VehicleApprovalStatus(val labelVi: String) {
    OK("Đã duyệt"),
    PENDING("Chờ duyệt")
}

data class DriverVehicle(
    val type: VehicleType,
    val plate: String,
    val status: VehicleApprovalStatus
)

data class ProvinceItem(
    val id: String,
    val name: String
)

data class DriverAccount(
    val phone: String,
    val pass: String,
    val name: String,
    val vehicles: List<DriverVehicle>,
    val status: String, // "approved", "pending", "rejected"
    val cccdFront: Boolean = true,
    val cccdBack: Boolean = true,
    val licenseFront: Boolean = true,
    val licenseBack: Boolean = true,
    val id: String = phone,
    val provinceId: String = "hanoi",
    val zoneName: String = "Hoàn Kiếm",
    val dataId: String = id
)

enum class AuthScreenType {
    LOGIN,
    REGISTER,
    WAIT_APPROVAL
}

enum class ScreenDestination {
    HOME,
    PROFILE,
    INFO,
    WALLET,
    NOTIF,
    CREATE,
    FAV,
    TRIPS,
    SETTINGS,
    PERF,
    INC,
    INSUR,
    MAPC,
    VEH,
    SOS
}

enum class TripStage(val labelVi: String) {
    GOING_TO_PICKUP("Đang đến điểm đón"),
    ARRIVED_PICKUP("Đã đến điểm đón"),
    PICKED_UP("Đang chở khách đến điểm đến")
}

data class TripOffer(
    val id: Int,
    val vt: VehicleType,
    val a: String, // Pickup
    val b: String, // Dropoff
    val mult: Float, // e.g. 1.5 during peak hours
    val amt: Long, // Total original fare
    val firestoreOrderId: String = "",
    val code: String = "",
    val driverId: String = "",
    val driverName: String = "",
    val provinceId: String = "hanoi",
    val zoneName: String = "",
    val customCommission: Long? = null,
    val customDriverNet: Long? = null,
    val serviceType: String = "bike", // "bike", "delivery_2h", "car"
    val pickupLat: Double? = null,
    val pickupLng: Double? = null,
    val dropoffLat: Double? = null,
    val dropoffLng: Double? = null,
    val distanceToCustomerMeters: Int? = null,
    val tripDistanceMeters: Int? = null,
    val discountAmount: Long = 0L,
    val promoCode: String = "",
    val storeName: String = ""
) {
    val customerPayAmount: Long
        get() = (amt - discountAmount.coerceAtLeast(0L)).coerceAtLeast(0L)

    fun resolvedTripDistanceMeters(): Int? {
        if (tripDistanceMeters != null && tripDistanceMeters > 0) return tripDistanceMeters
        if (pickupLat != null && pickupLng != null && dropoffLat != null && dropoffLng != null &&
            !(pickupLat == 0.0 && pickupLng == 0.0) && !(dropoffLat == 0.0 && dropoffLng == 0.0)
        ) {
            return calculateDistanceMeters(pickupLat, pickupLng, dropoffLat, dropoffLng).toInt().coerceAtLeast(1)
        }
        return null
    }

    fun netAmount(commissionRate: Int): Long {
        if (customDriverNet != null) return customDriverNet.coerceAtLeast(0L)
        val commission = Math.round(amt * commissionRate / 100.0)
        return (amt - commission).coerceAtLeast(0L)
    }

    fun commissionAmount(commissionRate: Int): Long {
        if (customCommission != null) return customCommission.coerceAtLeast(0L)
        return Math.round(amt * commissionRate / 100.0)
    }

    val serviceLabelVi: String
        get() = when {
            storeName.isNotEmpty() -> "Đơn cửa hàng"
            serviceType == "delivery_2h" -> "Chuyển hàng 2h"
            vt == VehicleType.CAR -> "Ô tô"
            else -> "Biker"
        }

    val serviceIcon: String
        get() = when {
            serviceType == "delivery_2h" -> "📦"
            vt == VehicleType.CAR -> "🚗"
            else -> "🛵"
        }
}

data class CompletedTrip(
    val id: Int,
    val time: String,
    val a: String,
    val b: String,
    val amt: Long,
    val net: Long,
    val vt: VehicleType,
    val firestoreOrderId: String = "",
    val code: String = "",
    val discountAmount: Long = 0L,
    val promoCode: String = "",
    val pickupDistanceMeters: Int? = null,
    val tripDistanceMeters: Int? = null
)

data class WalletHistory(
    val time: String,
    val title: String,
    val amount: Long // positive for earnings/deposit, negative for withdrawal
)

data class DriverNotificationItem(
    val title: String,
    val message: String
)

data class DriverUiState(
    val isAuthenticated: Boolean = false,
    val isTestMode: Boolean = false,
    val authScreen: AuthScreenType = AuthScreenType.LOGIN,
    val isAuthLoading: Boolean = false,
    val authError: String = "",
    val authInfo: String = "",
    val currentAccount: DriverAccount = SampleData.defaultAccount,
    val registeredAccounts: List<DriverAccount> = listOf(SampleData.defaultAccount),
    val pendingRegisteredAccount: DriverAccount? = null,
    val activeProvinces: List<ProvinceItem> = SampleData.defaultProvinces,

    val currentScreen: ScreenDestination = ScreenDestination.HOME,
    val backScreen: ScreenDestination = ScreenDestination.HOME,

    // Vehicle & Online State
    val selectedVehicleType: VehicleType = VehicleType.BIKE,
    val isOnline: Boolean = false,
    val onlineSeconds: Int = 0,
    val sessionTicks: Int = 0,

    // Financials
    val todayIncome: Long = 0L,
    val walletBalance: Long = 1000000L,
    val totalCommissionPaid: Long = 0L,
    val isWalletEyeHidden: Boolean = true,
    val walletMessage: String = "",

    // Trip Matching
    val activeOffer: TripOffer? = null,
    val offerCountdownSec: Int = 15,
    val currentTrip: TripOffer? = null,
    val currentTripStage: TripStage = TripStage.GOING_TO_PICKUP,
    val pendingCompleteTrip: TripOffer? = null,

    // Performance & Stats
    val offeredTripCount: Int = 0,
    val acceptedTripCount: Int = 0,

    // Lists
    val tripHistory: List<CompletedTrip> = emptyList(),
    val walletHistory: List<WalletHistory> = listOf(
        WalletHistory("Hôm nay, 08:00", "Nạp khởi tạo ví", 1000000L)
    ),
    val notifications: List<DriverNotificationItem> = SampleData.defaultNotifications,
    val favoriteDestinations: List<String> = SampleData.defaultFavorites,

    // App Settings & Dispatch Preferences
    val soundEnabled: Boolean = true,
    val pickupRadiusMeters: Int = 500, // 500m - 800m
    val autoAcceptEnabled: Boolean = false,
    val bikerEnabled: Boolean = true,
    val delivery2hEnabled: Boolean = true,
    val commissionRate: Int = 20,
    val bankAccountName: String = "HOANG VAN TRUONG",
    val bankNumber: String = "102871347018",
    val bankName: String = "VietinBank",
    val isAutoDepositWithdrawEnabled: Boolean = true,

    // Map Pan / Zoom
    val mapPanX: Float = 0f,
    val mapPanY: Float = 0f,
    val mapZoom: Float = 1.0f,

    // Status / Feedback toast & Live GPS
    val feedbackMessage: String = "",
    val currentLat: Double = 21.0285,
    val currentLng: Double = 105.8542,
    val hasLocationFix: Boolean = false,
    val isLocating: Boolean = false,
    val hasLocationPermission: Boolean = false,
    val locationAccuracyMeters: Float = 0f,
    val locationStatusText: String = "Đang xác định vị trí GPS...",
    val lastLocationUpdatedAtMs: Long = 0L,
    val isRealtimeConnected: Boolean = false,
    val rejectedOrderIds: Set<String> = emptySet(),
    val demandZoneCounts: Map<Pair<Int, Int>, Int> = emptyMap()
) {
    val approvedVehicles: List<DriverVehicle>
        get() = currentAccount.vehicles.filter { it.status == VehicleApprovalStatus.OK }

    val acceptanceRatePercent: Int
        get() = if (offeredTripCount > 0) {
            Math.round((acceptedTripCount.toDouble() / offeredTripCount) * 100).toInt()
        } else {
            100
        }

    val isAutoAcceptForced: Boolean
        get() = offeredTripCount > 0 && acceptanceRatePercent < AUTO_ACCEPT_MIN_RATE_PERCENT

    val effectiveAutoAcceptEnabled: Boolean
        get() = isAutoAcceptForced || autoAcceptEnabled
}

const val AUTO_ACCEPT_MIN_RATE_PERCENT = 67
const val DEMAND_GRID_STEP_DEG = 0.006 // ~660m x 660m grid zones
const val HIGH_DEMAND_ORDER_THRESHOLD = 3

fun demandCellKey(lat: Double, lng: Double): Pair<Int, Int> {
    val row = kotlin.math.floor(lat / DEMAND_GRID_STEP_DEG).toInt()
    val col = kotlin.math.floor(lng / DEMAND_GRID_STEP_DEG).toInt()
    return row to col
}

fun calculateDistanceMeters(
    lat1: Double,
    lng1: Double,
    lat2: Double,
    lng2: Double
): Double {
    val earthRadiusMeters = 6_371_000.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLng = Math.toRadians(lng2 - lng1)
    val a = kotlin.math.sin(dLat / 2) * kotlin.math.sin(dLat / 2) +
        kotlin.math.cos(Math.toRadians(lat1)) * kotlin.math.cos(Math.toRadians(lat2)) *
        kotlin.math.sin(dLng / 2) * kotlin.math.sin(dLng / 2)
    val c = 2 * kotlin.math.atan2(kotlin.math.sqrt(a), kotlin.math.sqrt(1 - a))
    return earthRadiusMeters * c
}

fun formatVnd(amount: Long): String {
    val formatter = NumberFormat.getInstance(Locale("vi", "VN"))
    return "${formatter.format(amount)}đ"
}

fun formatDistanceVi(meters: Int?): String {
    if (meters == null || meters <= 0) return "--"
    return if (meters < 1000) {
        "$meters m"
    } else {
        String.format(Locale.US, "%.1f km", meters / 1000.0)
    }
}

object SampleData {
    val defaultProvinces = listOf(
        ProvinceItem("hanoi", "Hà Nội"),
        ProvinceItem("phutho", "Phú Thọ"),
        ProvinceItem("hoabinh", "Hòa Bình"),
        ProvinceItem("vinhphuc", "Vĩnh Phúc"),
        ProvinceItem("hungyen", "Hưng Yên"),
        ProvinceItem("bacninh", "Bắc Ninh"),
        ProvinceItem("bacgiang", "Bắc Giang")
    )

    val defaultAccount = DriverAccount(
        phone = "0901234567",
        pass = "123456",
        name = "Nguyễn Văn An",
        vehicles = listOf(
            DriverVehicle(VehicleType.BIKE, "59X1-123.45", VehicleApprovalStatus.OK),
            DriverVehicle(VehicleType.CAR, "51A-678.90", VehicleApprovalStatus.OK)
        ),
        status = "approved"
    )

    val popularDestinations = listOf(
        "Chợ Bến Thành",
        "Sân bay Tân Sơn Nhất",
        "Landmark 81",
        "ĐH Bách Khoa",
        "Bến xe Miền Đông",
        "Crescent Mall"
    )

    val defaultFavorites = listOf(
        "Sân bay Tân Sơn Nhất",
        "Chợ Bến Thành"
    )

    val defaultNotifications = listOf(
        DriverNotificationItem(
            title = "Chào mừng tài xế",
            message = "Bật nhận chuyến để bắt đầu nhận đơn."
        )
    )

    val standardZonesByProvince: Map<String, List<String>> = mapOf(
        "hanoi" to listOf("Quận Hoàn Kiếm", "Quận Ba Đình", "Quận Cầu Giấy", "Quận Đống Đa", "Quận Hai Bà Trưng", "Quận Thanh Xuân", "Quận Hà Đông", "Quận Nam Từ Liêm", "Quận Bắc Từ Liêm", "Quận Hoàng Mai", "Quận Long Biên", "Quận Tây Hồ"),
        "phutho" to listOf("TP. Việt Trì", "TX. Phú Thọ", "Huyện Lâm Thao", "Huyện Phù Ninh", "Huyện Thanh Ba", "Huyện Cẩm Khê", "Huyện Tam Nông", "Huyện Đoan Hùng"),
        "bacninh" to listOf("TX. Quế Võ", "TP. Bắc Ninh", "TX. Từ Sơn", "TX. Thuận Thành", "Huyện Yên Phong", "Huyện Tiên Du", "KCN Quế Võ", "KCN Yên Phong"),
        "vinhphuc" to listOf("TP. Vĩnh Yên", "TP. Phúc Yên", "Huyện Bình Xuyên", "Huyện Vĩnh Tường", "Huyện Yên Lạc", "Huyện Tam Dương"),
        "bacgiang" to listOf("TP. Bắc Giang", "TX. Việt Yên", "Huyện Hiệp Hòa", "Huyện Lạng Giang", "Huyện Yên Dũng", "Huyện Tân Yên"),
        "hungyen" to listOf("TP. Hưng Yên", "TX. Mỹ Hào", "Huyện Văn Giang", "Huyện Văn Lâm", "Huyện Yên Mỹ", "Huyện Khoái Châu"),
        "hoabinh" to listOf("TP. Hòa Bình", "Huyện Lương Sơn", "Huyện Kim Bôi", "Huyện Lạc Thủy")
    )
}

fun formatVietnameseZoneName(raw: String): String {
    val clean = raw.trim().replace(Regex("\\s+"), " ")
    if (clean.isEmpty()) return ""
    return clean.split(" ").joinToString(" ") { word ->
        val lower = word.lowercase()
        when {
            lower == "tp." || lower == "tp" -> "TP."
            lower == "tx." || lower == "tx" -> "TX."
            lower == "kcn" -> "KCN"
            lower == "q." || lower == "q" -> "Quận"
            lower == "h." || lower == "h" -> "Huyện"
            else -> word.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale("vi", "VN")) else it.toString() }
        }
    }
}

