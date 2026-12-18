package com.example.ptship.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ptship.model.*
import com.example.ui.theme.*

@Composable
fun HomeMapScreen(
    state: DriverUiState,
    onPanMap: (Float, Float) -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onRecenter: () -> Unit,
    onToggleOnline: () -> Unit,
    onSelectVehicleType: (VehicleType) -> Unit,
    onToggleWalletEye: () -> Unit,
    onNavigate: (ScreenDestination) -> Unit,
    onAcceptOffer: () -> Unit,
    onRejectOffer: () -> Unit,
    onCompleteTrip: () -> Unit,
    onCancelTrip: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Map Canvas Background
        DriverMapCanvas(
            state = state,
            onPanMap = onPanMap,
            modifier = Modifier.fillMaxSize()
        )

        // 2. Safe Area Overlays
        Box(
            modifier = Modifier.fillMaxSize()
        ) {
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Menu Button (☰)
                CircleActionButton(
                    text = "☰",
                    onClick = { onNavigate(ScreenDestination.PROFILE) },
                    testTag = "btn_profile_menu"
                )

                // Today Earnings Pill
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = PtSurface,
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(26.dp))
                        .clickable { onNavigate(ScreenDestination.INC) }
                        .testTag("pill_today_earnings")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(text = "💵", fontSize = 17.sp)
                        Text(
                            text = formatVnd(state.todayIncome),
                            style = MaterialTheme.typography.titleLarge,
                            color = PtTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Online Duration Timer Pill
                Surface(
                    modifier = Modifier.size(48.dp),
                    shape = CircleShape,
                    color = PtSurface,
                    shadowElevation = 4.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        val timerText = if (state.isOnline) {
                            val mins = state.onlineSeconds / 60
                            val secs = state.onlineSeconds % 60
                            String.format("%d:%02d", mins, secs)
                        } else {
                            "--"
                        }
                        Text(
                            text = timerText,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (state.isOnline) PtOnlineGreen else PtTextMuted,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Right Action Stack (SOS, Performance, Zoom In, Zoom Out, Recenter)
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 14.dp)
                    .offset(y = (-40).dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircleActionButton(
                    text = "⚠️",
                    onClick = { onNavigate(ScreenDestination.SOS) },
                    testTag = "btn_sos"
                )
                CircleActionButton(
                    text = "📈",
                    onClick = { onNavigate(ScreenDestination.PERF) },
                    testTag = "btn_perf"
                )
                CircleActionButton(
                    text = "＋",
                    onClick = onZoomIn,
                    testTag = "btn_zoom_in"
                )
                CircleActionButton(
                    text = "－",
                    onClick = onZoomOut,
                    testTag = "btn_zoom_out"
                )
                CircleActionButton(
                    text = "◎",
                    onClick = onRecenter,
                    testTag = "btn_recenter"
                )
            }

            // Bottom Area (Vehicle selector + Online toggle / Cards / Offering / Active Trip + Bottom Nav)
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val offer = state.activeOffer
                val trip = state.currentTrip

                androidx.compose.runtime.key(offer != null, trip != null) {
                    if (offer != null) {
                        // Trip Offer Sheet
                        TripOfferSheet(
                            offer = offer,
                            countdownSec = state.offerCountdownSec,
                            commissionRate = state.commissionRate,
                            onAccept = onAcceptOffer,
                            onReject = onRejectOffer
                        )
                    } else if (trip != null) {
                        // Active Trip Sheet
                        ActiveTripSheet(
                            trip = trip,
                            commissionRate = state.commissionRate,
                            onComplete = onCompleteTrip,
                            onCancel = onCancelTrip
                        )
                    } else {
                        // Idle state: Vehicle chips + Power Button + Quick Cards
                        VehicleChipsRow(
                            approvedVehicles = state.approvedVehicles,
                            selectedType = state.selectedVehicleType,
                            isOnline = state.isOnline,
                            onSelectType = onSelectVehicleType
                        )

                    // Power On/Off Button
                    Button(
                        onClick = onToggleOnline,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .height(52.dp)
                            .testTag("btn_toggle_online"),
                        shape = RoundedCornerShape(30.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (state.isOnline) PtOnlineGreen else PtOfflineDark,
                            contentColor = Color.White
                        ),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp)
                    ) {
                        Text(
                            text = if (state.isOnline) "⏻ Tắt nhận chuyến" else "⏻ Mở nhận chuyến",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (state.isOnline) {
                        val badgeColor = if (state.isRealtimeConnected) PtOnlineGreen else PtWarningAmber
                        val badgeBg = if (state.isRealtimeConnected) PtOnlineGreenSoft else PtSurface
                        val badgeText = if (state.isRealtimeConnected) {
                            "🟢 Đang kết nối Realtime (${state.currentAccount.id}) • Chờ khách đặt xe"
                        } else {
                            "🟡 Đang kết nối máy chủ Realtime..."
                        }
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = badgeBg,
                            border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.5f)),
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        ) {
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = badgeColor,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }
                    }

                    // 2 Quick Cards: Số dư ví & Thông báo
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Card 1: Số dư ví
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 68.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onNavigate(ScreenDestination.WALLET) }
                                .testTag("card_wallet"),
                            shape = RoundedCornerShape(14.dp),
                            color = PtSurface,
                            border = BorderStroke(1.dp, PtBorder),
                            shadowElevation = 2.dp
                        ) {
                            Column(modifier = Modifier.padding(10.dp, 12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Số dư ví", style = MaterialTheme.typography.labelSmall, color = PtTextMuted)
                                    Text("›", style = MaterialTheme.typography.titleMedium, color = PtTextMuted)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (state.isWalletEyeHidden) "•••••" else formatVnd(state.walletBalance),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = PtTextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    IconButton(
                                        onClick = onToggleWalletEye,
                                        modifier = Modifier.size(48.dp).testTag("btn_toggle_wallet_eye")
                                    ) {
                                        Text(if (state.isWalletEyeHidden) "👁" else "🙈", fontSize = 16.sp)
                                    }
                                }
                            }
                        }

                        // Card 2: Thông báo
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 68.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onNavigate(ScreenDestination.NOTIF) }
                                .testTag("card_notif"),
                            shape = RoundedCornerShape(14.dp),
                            color = PtSurface,
                            border = BorderStroke(1.dp, PtBorder),
                            shadowElevation = 2.dp
                        ) {
                            Column(modifier = Modifier.padding(10.dp, 12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Thông báo", style = MaterialTheme.typography.labelSmall, color = PtTextMuted)
                                    Text("›", style = MaterialTheme.typography.titleMedium, color = PtTextMuted)
                                }
                                Text(
                                    text = "${state.notifications.size} tin",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = PtTextMuted
                                )
                            }
                        }
                    }
                }
                }

                // Bottom Nav (4 buttons matching HTML)
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = PtSurface,
                    shadowElevation = 6.dp,
                    border = BorderStroke(1.dp, PtBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        BottomNavButton(
                            icon = "🚗",
                            label = "Tạo cuốc",
                            onClick = { onNavigate(ScreenDestination.CREATE) }
                        )
                        BottomNavButton(
                            icon = "💙",
                            label = "Điểm đến yêu thích",
                            onClick = { onNavigate(ScreenDestination.FAV) }
                        )
                        BottomNavButton(
                            icon = "🕒",
                            label = "Chuyến của tôi",
                            onClick = { onNavigate(ScreenDestination.TRIPS) }
                        )
                        BottomNavButton(
                            icon = "⚙️",
                            label = "Cài đặt",
                            onClick = { onNavigate(ScreenDestination.SETTINGS) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CircleActionButton(
    text: String,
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
        color = PtSurface,
        shadowElevation = 4.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(text = text, fontSize = 18.sp, color = PtTextPrimary)
        }
    }
}

@Composable
private fun VehicleChipsRow(
    approvedVehicles: List<DriverVehicle>,
    selectedType: VehicleType,
    isOnline: Boolean,
    onSelectType: (VehicleType) -> Unit
) {
    val uniqueTypes = approvedVehicles.map { it.type }.distinct()

    if (uniqueTypes.size >= 2) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center
        ) {
            uniqueTypes.forEach { vt ->
                val isSelected = vt == selectedType
                Surface(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(enabled = !isOnline) { onSelectType(vt) },
                    shape = RoundedCornerShape(20.dp),
                    color = if (isSelected) PtPrimaryBlue else PtSurface,
                    border = BorderStroke(1.dp, if (isSelected) PtPrimaryBlue else PtBorder),
                    shadowElevation = 2.dp
                ) {
                    Text(
                        text = "${vt.icon} ${vt.labelVi}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isSelected) Color.White else PtTextPrimary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
        }
    } else if (uniqueTypes.size == 1) {
        val vt = uniqueTypes.first()
        Surface(
            modifier = Modifier.fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally),
            shape = RoundedCornerShape(20.dp),
            color = PtPrimaryBlue,
            border = BorderStroke(1.dp, PtPrimaryBlue),
            shadowElevation = 2.dp
        ) {
            Text(
                text = "${vt.icon} ${vt.labelVi}",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
            )
        }
    }
}

private fun launchGoogleMaps(context: android.content.Context, address: String) {
    try {
        val gmmIntentUri = android.net.Uri.parse("google.navigation:q=${android.net.Uri.encode(address)}")
        val mapIntent = android.content.Intent(android.content.Intent.ACTION_VIEW, gmmIntentUri).apply {
            setPackage("com.google.android.apps.maps")
        }
        if (mapIntent.resolveActivity(context.packageManager) != null) {
            context.startActivity(mapIntent)
        } else {
            val webUri = android.net.Uri.parse("https://www.google.com/maps/search/?api=1&query=${android.net.Uri.encode(address)}")
            val webIntent = android.content.Intent(android.content.Intent.ACTION_VIEW, webUri)
            context.startActivity(webIntent)
        }
    } catch (e: Exception) {
        try {
            val webUri = android.net.Uri.parse("https://www.google.com/maps/search/?api=1&query=${android.net.Uri.encode(address)}")
            val webIntent = android.content.Intent(android.content.Intent.ACTION_VIEW, webUri)
            context.startActivity(webIntent)
        } catch (_: Exception) {
            android.widget.Toast.makeText(
                context,
                "Không tìm thấy ứng dụng bản đồ để chỉ đường.",
                android.widget.Toast.LENGTH_SHORT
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

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = PtSurface,
        shadowElevation = 8.dp,
        border = BorderStroke(1.dp, PtBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val offerTitle = if (offer.code.isNotEmpty()) {
                    "${offer.vt.icon} ${offer.vt.labelVi} • Đơn ${offer.code}"
                } else {
                    "${offer.vt.icon} ${offer.vt.labelVi} • Chuyến mới #${offer.id}"
                }
                Text(
                    text = offerTitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = PtTextMuted
                )
                // Countdown Ring
                Surface(
                    shape = CircleShape,
                    border = BorderStroke(3.dp, PtPrimaryBlue),
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "${countdownSec}s",
                            style = MaterialTheme.typography.labelSmall,
                            color = PtPrimaryBlue,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Clickable Pickup and Dropoff rows for Google Maps
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { launchGoogleMaps(context, offer.a) }
                        .padding(vertical = 4.dp, horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("🟢", fontSize = 13.sp)
                        Text(
                            text = offer.a,
                            style = MaterialTheme.typography.titleMedium,
                            color = PtTextPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                    Text("🗺️", fontSize = 14.sp)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { launchGoogleMaps(context, offer.b) }
                        .padding(vertical = 4.dp, horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("🔴", fontSize = 13.sp)
                        Text(
                            text = offer.b,
                            style = MaterialTheme.typography.titleMedium,
                            color = PtTextPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                    Text("🗺️", fontSize = 14.sp)
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = formatVnd(offer.amt),
                    style = MaterialTheme.typography.headlineMedium,
                    color = PtTextPrimary,
                    fontWeight = FontWeight.Bold
                )
                if (offer.mult > 1.0f) {
                    Surface(
                        color = PtWarningAmber,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = "×${offer.mult}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Text(
                text = "Bạn nhận ${formatVnd(net)} sau chiết khấu $commissionRate%",
                style = MaterialTheme.typography.labelSmall,
                color = PtTextMuted
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onReject,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("btn_reject_trip"),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PtTextMuted)
                ) {
                    Text("Từ chối", color = Color.White)
                }
                Button(
                    onClick = {
                        onAccept()
                        launchGoogleMaps(context, offer.a)
                    },
                    modifier = Modifier.weight(2f).height(48.dp).testTag("btn_accept_trip"),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PtOnlineGreen)
                ) {
                    Text("Nhận chuyến", color = Color.White, fontWeight = FontWeight.Bold)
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
        shape = RoundedCornerShape(16.dp),
        color = PtSurface,
        shadowElevation = 8.dp,
        border = BorderStroke(1.dp, PtBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val activeTitle = if (trip.code.isNotEmpty()) {
                    "${trip.vt.icon} ${trip.vt.labelVi} • Đang chạy ${trip.code}"
                } else {
                    "${trip.vt.icon} ${trip.vt.labelVi} • Đang thực hiện chuyến #${trip.id}"
                }
                Text(
                    text = activeTitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = PtTextMuted
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = { launchGoogleMaps(context, trip.a) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.minimumInteractiveComponentSize().heightIn(min = 40.dp).testTag("btn_nav_pickup")
                    ) {
                        Text("🗺️ Đón", fontSize = 11.sp, color = PtPrimaryBlue)
                    }
                    OutlinedButton(
                        onClick = { launchGoogleMaps(context, trip.b) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.minimumInteractiveComponentSize().heightIn(min = 40.dp).testTag("btn_nav_dropoff")
                    ) {
                        Text("🗺️ Trả", fontSize = 11.sp, color = PtOnlineGreen)
                    }
                }
            }

            // Clickable Pickup and Dropoff rows for Google Maps
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { launchGoogleMaps(context, trip.a) }
                        .padding(vertical = 4.dp, horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("🟢", fontSize = 13.sp)
                        Text(
                            text = trip.a,
                            style = MaterialTheme.typography.titleMedium,
                            color = PtTextPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                    Text("🗺️", fontSize = 14.sp)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { launchGoogleMaps(context, trip.b) }
                        .padding(vertical = 4.dp, horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("🔴", fontSize = 13.sp)
                        Text(
                            text = trip.b,
                            style = MaterialTheme.typography.titleMedium,
                            color = PtTextPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                    Text("🗺️", fontSize = 14.sp)
                }
            }

            Text(
                text = formatVnd(trip.amt),
                style = MaterialTheme.typography.headlineMedium,
                color = PtTextPrimary,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = "Chiết khấu $commissionRate%: ${formatVnd(comm)}. Bạn nhận ${formatVnd(net)}",
                style = MaterialTheme.typography.bodyMedium,
                color = PtOnlineGreen,
                fontWeight = FontWeight.SemiBold
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onCancel,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("btn_cancel_trip"),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PtErrorRed)
                ) {
                    Text("Hủy", color = Color.White)
                }
                Button(
                    onClick = onComplete,
                    modifier = Modifier.weight(2f).height(48.dp).testTag("btn_complete_trip"),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PtOnlineGreen)
                ) {
                    Text("Hoàn thành", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun BottomNavButton(
    icon: String,
    label: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(text = icon, fontSize = 22.sp)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            color = PtTextPrimary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
