package com.example.ptship.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.example.R
import com.example.ptship.model.*
import com.example.ui.theme.*

private val FrostedSurface = Color(0xF5FFFFFF)
private val SoftGlassBorder = Color(0xFFE5EAF0)

@Composable
fun HomeMapScreen(
    state: DriverUiState,
    onPanMap: (Float, Float) -> Unit,
    onPinchZoom: (Float) -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onRecenter: () -> Unit,
    onRequestLocationRefresh: () -> Unit,
    onToggleOnline: () -> Unit,
    onSelectVehicleType: (VehicleType) -> Unit,
    onSetPickupRadius: (Int) -> Unit,
    onToggleAutoAccept: () -> Unit,
    onToggleBiker: () -> Unit,
    onToggleDelivery2h: () -> Unit,
    onToggleWalletEye: () -> Unit,
    onNavigate: (ScreenDestination) -> Unit,
    onAcceptOffer: () -> Unit,
    onRejectOffer: () -> Unit,
    onCompleteTrip: () -> Unit,
    onCancelTrip: () -> Unit
) {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val controller = if (window != null) WindowCompat.getInsetsController(window, view) else null
        val previousLight = controller?.isAppearanceLightStatusBars ?: true
        controller?.isAppearanceLightStatusBars = false
        onDispose {
            controller?.isAppearanceLightStatusBars = previousLight
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PtBackground)
    ) {
        // Middle + Top Layered Area (Navy Header + Overlapping KPI Card + Full-Bleed Map)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            // 1. Live Interactive OSM / Google Map centered cleanly below the header
            DriverMapCanvas(
                state = state,
                onPanMap = onPanMap,
                onPinchZoom = onPinchZoom,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 104.dp)
            )

            // 2. Top Navy Gradient Header + Non-Overlapping Floating 4-Column KPI Summary Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
            ) {
                // Row A: Status bar + Driver avatar + PTship wordmark + Online switch
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(PtNavyDeep, PtNavyMid)
                            )
                        )
                        .statusBarsPadding()
                        .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 14.dp)
                ) {
                    MockupTopHeaderRow(
                        driverName = state.currentAccount.name.ifBlank { "Tài xế PTship" },
                        isOnline = state.isOnline,
                        onProfileClick = { onNavigate(ScreenDestination.PROFILE) },
                        onToggleOnline = onToggleOnline
                    )
                }

                // Row B: KPI Summary Card floating halfway across the navy header seam & map
                Box(modifier = Modifier.fillMaxWidth()) {
                    // Split backdrop: top 46% navy continuing header, bottom 54% transparent showing map
                    Column(modifier = Modifier.matchParentSize()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(0.46f)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(PtNavyMid, PtNavyLight)
                                    )
                                )
                        )
                        Spacer(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(0.54f)
                        )
                    }

                    FloatingKpiSummaryCard(
                        state = state,
                        onOpenIncome = { onNavigate(ScreenDestination.INC) },
                        onOpenTrips = { onNavigate(ScreenDestination.TRIPS) },
                        onOpenPerformance = { onNavigate(ScreenDestination.PERF) },
                        onOpenWallet = { onNavigate(ScreenDestination.WALLET) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                    )
                }

                // Compact Heatmap Color Legend neatly positioned below the KPI card
                Spacer(modifier = Modifier.height(8.dp))
                DemandZoneLegend(
                    modifier = Modifier.padding(start = 12.dp)
                )
            }

            // 3. Right-Side Subtle Floating Map Controls (SOS, +, -, MyLocation)
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 12.dp)
                    .offset(y = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                FloatingIconCircle(
                    icon = Icons.Rounded.WarningAmber,
                    contentDescription = "Cảnh báo khẩn cấp SOS",
                    tint = Color(0xFFD97706),
                    containerColor = Color(0xFFFFFBEB),
                    onClick = { onNavigate(ScreenDestination.SOS) },
                    testTag = "btn_sos"
                )
                FloatingIconCircle(
                    icon = Icons.Rounded.Add,
                    contentDescription = "Phóng to bản đồ",
                    tint = PtNavyDeep,
                    onClick = onZoomIn,
                    testTag = "btn_zoom_in"
                )
                FloatingIconCircle(
                    icon = Icons.Rounded.Remove,
                    contentDescription = "Thu nhỏ bản đồ",
                    tint = PtNavyDeep,
                    onClick = onZoomOut,
                    testTag = "btn_zoom_out"
                )
                FloatingIconCircle(
                    icon = Icons.Rounded.MyLocation,
                    contentDescription = "Về vị trí hiện tại",
                    tint = Color.White,
                    containerColor = PtMapBluePin,
                    onClick = {
                        onRecenter()
                        onRequestLocationRefresh()
                    },
                    testTag = "btn_recenter"
                )
            }

            // 4. Bottom Overlay on Map: "Đang tìm đơn..." pill + Incoming Offer / Active Trip Card
            val offer = state.activeOffer
            val trip = state.currentTrip

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Status Pill ("Đang tìm đơn..." / "Ngoại tuyến") anchored right above card/bottom nav
                SearchingStatusPill(
                    isOnline = state.isOnline,
                    isRealtimeConnected = state.isRealtimeConnected,
                    hasActiveOrder = offer != null || trip != null,
                    modifier = Modifier.align(Alignment.End)
                )

                key(offer != null, trip != null) {
                    if (offer != null) {
                        TripOfferSheet(
                            offer = offer,
                            countdownSec = state.offerCountdownSec,
                            commissionRate = state.commissionRate,
                            onAccept = onAcceptOffer,
                            onReject = onRejectOffer
                        )
                    } else if (trip != null) {
                        ActiveTripSheet(
                            trip = trip,
                            commissionRate = state.commissionRate,
                            onComplete = onCompleteTrip,
                            onCancel = onCancelTrip
                        )
                    }
                }
            }
        }

        // 5. Clean White 5-Tab Bottom Navigation Bar
        MockupBottomNavBar(
            notificationCount = state.notifications.size,
            onNavigate = onNavigate
        )
    }
}

@Composable
private fun MockupTopHeaderRow(
    driverName: String,
    isOnline: Boolean,
    onProfileClick: () -> Unit,
    onToggleOnline: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Left: Avatar (preserving PTship logo) + Driver Name + Badges
        Row(
            modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onProfileClick)
                .padding(vertical = 2.dp, horizontal = 2.dp)
                .testTag("btn_profile_menu"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                shape = CircleShape,
                border = BorderStroke(1.8.dp, Color.White.copy(alpha = 0.92f)),
                color = Color.White,
                shadowElevation = 4.dp,
                modifier = Modifier.size(40.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_ptship_logo),
                    contentDescription = "Logo PTship",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.weight(1f, fill = false)
            ) {
                Text(
                    text = driverName.uppercase(),
                    color = Color.White,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    letterSpacing = 0.1.sp
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    // Rating Pill
                    Surface(
                        color = Color(0xFFFFFBEB),
                        shape = RoundedCornerShape(5.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "4.9",
                                color = PtNavyDeep,
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = null,
                                tint = Color(0xFFF59E0B),
                                modifier = Modifier.size(9.dp)
                            )
                        }
                    }

                    // Gold Tier Badge
                    Surface(
                        color = PtGoldBadge,
                        shape = RoundedCornerShape(5.dp)
                    ) {
                        Text(
                            text = "Hạng Vàng",
                            color = PtGoldText,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.5.dp)
                        )
                    }
                }
            }
        }

        // Center: PTship / TÀI XẾ Wordmark
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 4.dp)
        ) {
            Text(
                text = "PTship",
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.4).sp,
                lineHeight = 17.sp
            )
            Text(
                text = "TÀI XẾ",
                color = Color(0xFFCBD5E1),
                fontSize = 8.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.4.sp,
                lineHeight = 10.sp
            )
        }

        // Right: Glowing Online / Offline Pill Switch
        GlowingOnlineSwitch(
            isOnline = isOnline,
            onToggle = onToggleOnline
        )
    }
}

@Composable
private fun GlowingOnlineSwitch(
    isOnline: Boolean,
    onToggle: () -> Unit
) {
    val trackBrush = if (isOnline) {
        Brush.horizontalGradient(listOf(Color(0xFF0A4D3C), Color(0xFF10B981)))
    } else {
        Brush.horizontalGradient(listOf(Color(0xFF1E293B), Color(0xFF334155)))
    }
    val borderColor by animateColorAsState(
        targetValue = if (isOnline) Color(0xFF34D399) else Color(0xFF64748B),
        animationSpec = tween(220),
        label = "switch_border"
    )
    val dotColor by animateColorAsState(
        targetValue = if (isOnline) Color(0xFF4ADE80) else Color(0xFF94A3B8),
        animationSpec = tween(220),
        label = "switch_dot"
    )

    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(48.dp)
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onToggle)
            .testTag("btn_toggle_online"),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .height(32.dp)
                .background(trackBrush, RoundedCornerShape(16.dp))
                .border(1.3.dp, borderColor, RoundedCornerShape(16.dp))
                .padding(horizontal = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            if (!isOnline) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .background(Color.White, CircleShape)
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.padding(horizontal = 3.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.5.dp)
                        .background(dotColor, CircleShape)
                )
                Text(
                    text = if (isOnline) "TRỰC TUYẾN" else "NGOẠI TUYẾN",
                    color = Color.White,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1
                )
            }

            if (isOnline) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .background(Color.White, CircleShape)
                )
            }
        }
    }
}

@Composable
private fun FloatingKpiSummaryCard(
    state: DriverUiState,
    onOpenIncome: () -> Unit,
    onOpenTrips: () -> Unit,
    onOpenPerformance: () -> Unit,
    onOpenWallet: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rateColor = if (state.acceptanceRatePercent >= AUTO_ACCEPT_MIN_RATE_PERCENT) {
        PtNavyDeep
    } else {
        PtErrorRed
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = Color.White,
        shadowElevation = 10.dp,
        border = BorderStroke(1.dp, Color(0xFFE8EDF4))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .padding(horizontal = 6.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Col 1: Thu nhập hôm nay
            KpiColumn(
                label = "Thu nhập",
                value = formatVnd(state.todayIncome),
                valueColor = PtNavyDeep,
                onClick = onOpenIncome,
                testTag = "pill_today_earnings",
                modifier = Modifier.weight(1.16f)
            )

            KpiDivider()

            // Col 2: Chuyến đi
            KpiColumn(
                label = "Chuyến đi",
                value = "${state.tripHistory.size}",
                valueColor = PtNavyDeep,
                onClick = onOpenTrips,
                testTag = "kpi_trips",
                modifier = Modifier.weight(0.76f)
            )

            KpiDivider()

            // Col 3: Tỷ lệ nhận
            KpiColumn(
                label = "Tỷ lệ nhận",
                value = "${state.acceptanceRatePercent}%",
                valueColor = rateColor,
                onClick = onOpenPerformance,
                testTag = "btn_perf",
                modifier = Modifier.weight(0.84f)
            )

            KpiDivider()

            // Col 4: Ví tài xế + Nạp/Rút chip
            Column(
                modifier = Modifier
                    .weight(1.24f)
                    .fillMaxHeight()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onOpenWallet)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
                    .testTag("card_wallet"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)
            ) {
                Text(
                    text = "Ví tài xế",
                    fontSize = 10.sp,
                    color = PtNavInactive,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (state.isWalletEyeHidden) "••••••" else formatVnd(state.walletBalance),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = PtNavyDeep,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Surface(
                    shape = RoundedCornerShape(7.dp),
                    color = PtSurfaceSubtle,
                    border = BorderStroke(1.dp, Color(0xFFCBD5E1))
                ) {
                    Text(
                        text = "Nạp/Rút",
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = PtNavyDeep,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun KpiColumn(
    label: String,
    value: String,
    valueColor: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 5.dp, vertical = 2.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            color = PtNavInactive,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Text(
            text = value,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.ExtraBold,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun KpiDivider() {
    Box(
        modifier = Modifier
            .fillMaxHeight()
            .padding(vertical = 4.dp)
            .width(1.dp)
            .background(Color(0xFFE2E8F0))
    )
}

@Composable
private fun SearchingStatusPill(
    isOnline: Boolean,
    isRealtimeConnected: Boolean,
    hasActiveOrder: Boolean,
    modifier: Modifier = Modifier
) {
    if (hasActiveOrder && !isOnline) return

    val label = when {
        !isOnline -> "Đang ngoại tuyến"
        !isRealtimeConnected -> "Đang kết nối..."
        else -> "Đang tìm đơn..."
    }
    val accentColor = when {
        !isOnline -> PtNavInactive
        !isRealtimeConnected -> Color(0xFFD97706)
        else -> PtMapBluePin
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color.White,
        border = BorderStroke(1.dp, SoftGlassBorder),
        shadowElevation = 6.dp,
        modifier = modifier.testTag("pill_search_status")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Radar,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = PtNavyDeep
            )
        }
    }
}

@Composable
private fun DemandZoneLegend(modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = FrostedSurface,
        border = BorderStroke(1.dp, SoftGlassBorder),
        shadowElevation = 3.dp,
        modifier = modifier.testTag("legend_demand_zones")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            LegendSwatch(color = Color(0xFFEF4444), borderColor = Color(0xFFDC2626), label = "Nhiều đơn")
            LegendSwatch(color = Color(0xFFFACC15), borderColor = Color(0xFFCA8A04), label = "Ít đơn")
            LegendSwatch(color = Color.White, borderColor = Color(0xFFCBD5E1), label = "Trống")
        }
    }
}

@Composable
private fun LegendSwatch(color: Color, borderColor: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(RoundedCornerShape(2.5.dp))
                .background(color)
                .border(1.dp, borderColor, RoundedCornerShape(2.5.dp))
        )
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            color = PtNavyDeep
        )
    }
}

@Composable
private fun FloatingIconCircle(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    containerColor: Color = FrostedSurface,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = CircleShape,
        color = containerColor,
        border = if (containerColor == FrostedSurface) BorderStroke(1.dp, SoftGlassBorder) else null,
        shadowElevation = 6.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(21.dp)
            )
        }
    }
}

private fun launchGoogleMaps(context: Context, address: String) {
    try {
        val gmmIntentUri = Uri.parse("google.navigation:q=${Uri.encode(address)}")
        val mapIntent = Intent(Intent.ACTION_VIEW, gmmIntentUri).apply {
            setPackage("com.google.android.apps.maps")
        }
        if (mapIntent.resolveActivity(context.packageManager) != null) {
            context.startActivity(mapIntent)
        } else {
            val webUri = Uri.parse("https://www.google.com/maps/search/?api=1&query=${Uri.encode(address)}")
            context.startActivity(Intent(Intent.ACTION_VIEW, webUri))
        }
    } catch (_: Exception) {
        try {
            val webUri = Uri.parse("https://www.google.com/maps/search/?api=1&query=${Uri.encode(address)}")
            context.startActivity(Intent(Intent.ACTION_VIEW, webUri))
        } catch (_: Exception) {
            Toast.makeText(
                context,
                "Không tìm thấy ứng dụng bản đồ để chỉ đường.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }
}

@Composable
private fun TripOfferSheet(
    offer: TripOffer,
    countdownSec: Int,
    commissionRate: Int,
    onAccept: () -> Unit,
    onReject: () -> Unit
) {
    val context = LocalContext.current
    val net = offer.netAmount(commissionRate)
    val vehicleBadge = if (offer.vt == VehicleType.CAR) "PT-Car" else "PT-Bike"
    val serviceBadge = when (offer.serviceType) {
        "delivery_2h" -> "GIAO HÀNG SIÊU TỐC"
        else -> "CHỞ KHÁCH NHANH"
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color.White,
        shadowElevation = 12.dp,
        border = BorderStroke(1.dp, SoftGlassBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Subtle bottom-sheet grabber bar
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color(0xFFCBD5E1))
            )

            // Tag Pills Row: PT-Bike + GIAO HÀNG SIÊU TỐC
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = PtMapBluePin,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = vehicleBadge,
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Surface(
                    color = if (offer.serviceType == "delivery_2h") PtCyanPill else PtPrimaryBlueSoft,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = serviceBadge,
                        color = if (offer.serviceType == "delivery_2h") PtNavyDeep else PtPrimaryBlue,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            // Header Row: ĐƠN HÀNG MỚI + green net income + circular countdown ring
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "ĐƠN HÀNG MỚI",
                        color = PtNavyDeep,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.2.sp
                    )
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = formatVnd(net),
                            color = PtEmeraldDeep,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.ExtraBold,
                            lineHeight = 23.sp
                        )
                        Text(
                            text = "Thu nhập (trừ $commissionRate%)",
                            color = PtNavInactive,
                            fontSize = 10.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(bottom = 2.dp)
                        )
                    }
                }

                // Circular Green Countdown Ring + "Còn Xs"
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CountdownRing(seconds = countdownSec, totalSeconds = 15)
                    Text(
                        text = "Còn ${countdownSec} giây",
                        color = PtNavyDeep,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            HorizontalDivider(color = Color(0xFFE2E8F0), thickness = 1.dp)

            // Green -> Orange Route Block
            RouteTimelineBlock(
                pickupAddress = offer.a,
                dropoffAddress = offer.b,
                onPickupClick = { launchGoogleMaps(context, offer.a) },
                onDropoffClick = { launchGoogleMaps(context, offer.b) }
            )

            // Meta Info Rows (Distance & Payment)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Route,
                    contentDescription = null,
                    tint = PtNavInactive,
                    modifier = Modifier.size(16.dp)
                )
                val distText = offer.distanceToCustomerMeters?.let {
                    "Cách bạn ${it}m • Chạm địa chỉ để chỉ đường"
                } ?: "Chạm địa chỉ để mở chỉ đường Google Maps"
                Text(
                    text = distText,
                    fontSize = 12.sp,
                    color = PtNavyDeep,
                    fontWeight = FontWeight.Medium
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CreditCard,
                    contentDescription = null,
                    tint = PtNavInactive,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Ví PTship / Tiền mặt",
                    fontSize = 12.sp,
                    color = PtNavyDeep,
                    fontWeight = FontWeight.Medium
                )
            }

            // Action Buttons: Bỏ qua | CHẤP NHẬN ĐƠN (net)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onReject,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("btn_reject_trip"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = PtSurfaceSubtle)
                ) {
                    Text(
                        text = "Bỏ qua",
                        color = PtNavyDeep,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(2f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.horizontalGradient(listOf(PtEmeraldBright, PtEmeraldDeep))
                        )
                        .clickable {
                            onAccept()
                            launchGoogleMaps(context, offer.a)
                        }
                        .testTag("btn_accept_trip"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "CHẤP NHẬN ĐƠN (${formatVnd(net)})",
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveTripSheet(
    trip: TripOffer,
    commissionRate: Int,
    onComplete: () -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    val net = trip.netAmount(commissionRate)
    val comm = trip.commissionAmount(commissionRate)

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color.White,
        shadowElevation = 12.dp,
        border = BorderStroke(1.dp, SoftGlassBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color(0xFFCBD5E1))
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = PtOnlineGreenSoft,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    val activeTitle = if (trip.code.isNotEmpty()) {
                        "ĐANG CHẠY • ${trip.code}"
                    } else {
                        "ĐANG THỰC HIỆN #${trip.id}"
                    }
                    Text(
                        text = activeTitle,
                        color = PtEmeraldDeep,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = { launchGoogleMaps(context, trip.a) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 40.dp)
                            .testTag("btn_nav_pickup")
                    ) {
                        Icon(Icons.Rounded.Navigation, contentDescription = null, tint = PtMapBluePin, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Đón", fontSize = 11.sp, color = PtMapBluePin, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { launchGoogleMaps(context, trip.b) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 40.dp)
                            .testTag("btn_nav_dropoff")
                    ) {
                        Icon(Icons.Rounded.Navigation, contentDescription = null, tint = PtEmeraldDeep, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Trả", fontSize = 11.sp, color = PtEmeraldDeep, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = formatVnd(net),
                    color = PtEmeraldDeep,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "Chiết khấu $commissionRate%: ${formatVnd(comm)}",
                    color = PtNavInactive,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(bottom = 2.dp)
                )
            }

            HorizontalDivider(color = Color(0xFFE2E8F0), thickness = 1.dp)

            RouteTimelineBlock(
                pickupAddress = trip.a,
                dropoffAddress = trip.b,
                onPickupClick = { launchGoogleMaps(context, trip.a) },
                onDropoffClick = { launchGoogleMaps(context, trip.b) }
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onCancel,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("btn_cancel_trip"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PtErrorRed)
                ) {
                    Text("Hủy", color = Color.White, fontWeight = FontWeight.Bold)
                }

                Box(
                    modifier = Modifier
                        .weight(2f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.horizontalGradient(listOf(PtEmeraldBright, PtEmeraldDeep))
                        )
                        .clickable(onClick = onComplete)
                        .testTag("btn_complete_trip"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "HOÀN THÀNH ĐƠN",
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.5.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun CountdownRing(
    seconds: Int,
    totalSeconds: Int
) {
    val progress = (seconds.toFloat() / totalSeconds.coerceAtLeast(1)).coerceIn(0f, 1f)
    Box(
        modifier = Modifier.size(34.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeW = 3.dp.toPx()
            val inset = strokeW / 2f
            val arcSize = Size(size.width - strokeW, size.height - strokeW)
            drawArc(
                color = Color(0xFFE2E8F0),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokeW)
            )
            drawArc(
                color = PtEmeraldDeep,
                startAngle = -90f,
                sweepAngle = 360f * progress,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )
        }
        Text(
            text = seconds.toString(),
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            color = PtEmeraldDeep
        )
    }
}

@Composable
private fun RouteTimelineBlock(
    pickupAddress: String,
    dropoffAddress: String,
    onPickupClick: () -> Unit,
    onDropoffClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Vertical green -> dotted -> orange timeline rail
        Column(
            modifier = Modifier
                .width(18.dp)
                .height(52.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .background(PtEmeraldBright, CircleShape)
            )
            Canvas(
                modifier = Modifier
                    .width(2.dp)
                    .weight(1f)
                    .padding(vertical = 2.dp)
            ) {
                drawLine(
                    color = Color(0xFF94A3B8),
                    start = Offset(size.width / 2f, 0f),
                    end = Offset(size.width / 2f, size.height),
                    strokeWidth = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f)
                )
            }
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .background(PtRouteOrange, CircleShape)
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = pickupAddress,
                color = PtNavyDeep,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onPickupClick)
                    .padding(vertical = 2.dp)
            )
            Text(
                text = dropoffAddress,
                color = PtNavyDeep,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onDropoffClick)
                    .padding(vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun MockupBottomNavBar(
    notificationCount: Int,
    onNavigate: (ScreenDestination) -> Unit
) {
    Surface(
        color = Color.White,
        shadowElevation = 10.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = Color(0xFFE5EAF0), thickness = 1.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                MockupNavItem(
                    icon = Icons.Rounded.Home,
                    label = "Trang chủ",
                    selected = true,
                    showBadge = false,
                    onClick = { /* Already on HOME */ },
                    testTag = "nav_home",
                    modifier = Modifier.weight(1f)
                )
                MockupNavItem(
                    icon = Icons.Rounded.ReceiptLong,
                    label = "Đơn hàng",
                    selected = false,
                    showBadge = false,
                    onClick = { onNavigate(ScreenDestination.TRIPS) },
                    testTag = "nav_orders",
                    modifier = Modifier.weight(1f)
                )
                MockupNavItem(
                    icon = Icons.Rounded.MonetizationOn,
                    label = "Thu nhập",
                    selected = false,
                    showBadge = false,
                    onClick = { onNavigate(ScreenDestination.INC) },
                    testTag = "nav_income",
                    modifier = Modifier.weight(1f)
                )
                MockupNavItem(
                    icon = Icons.Rounded.Notifications,
                    label = "Thông báo",
                    selected = false,
                    showBadge = notificationCount > 0,
                    onClick = { onNavigate(ScreenDestination.NOTIF) },
                    testTag = "card_notif",
                    modifier = Modifier.weight(1f)
                )
                MockupNavItem(
                    icon = Icons.Rounded.Person,
                    label = "Cá nhân",
                    selected = false,
                    showBadge = false,
                    onClick = { onNavigate(ScreenDestination.PROFILE) },
                    testTag = "nav_profile",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun MockupNavItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    showBadge: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val contentColor = if (selected) PtNavyDeep else PtNavInactive
    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(23.dp)
            )
            if (showBadge) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .align(Alignment.TopEnd)
                        .offset(x = 2.dp, y = (-1).dp)
                        .background(Color(0xFFEF4444), CircleShape)
                        .border(1.dp, Color.White, CircleShape)
                )
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            fontSize = 10.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = contentColor,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
