package com.example.ptship.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import com.example.BuildConfig
import com.example.ptship.model.DriverUiState
import com.example.ui.theme.*
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.Circle
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapType
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.rememberCameraPositionState
import kotlin.math.ln

private const val DEFAULT_MAPS_KEY_PLACEHOLDER = "YOUR_GOOGLE_MAPS_API_KEY"

@Composable
fun DriverMapCanvas(
    state: DriverUiState,
    onPanMap: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val mapsKey = remember { BuildConfig.MAPS_API_KEY.trim() }
    val hasConfiguredMapsKey = false // Always use vector canvas fallback unless valid Google Maps API key is provided

    key(hasConfiguredMapsKey) {
        if (hasConfiguredMapsKey) {
            GoogleMapLayer(state = state, modifier = modifier)
        } else {
            VectorFallbackMapLayer(state = state, onPanMap = onPanMap, modifier = modifier)
        }
    }
}

@Composable
private fun GoogleMapLayer(
    state: DriverUiState,
    modifier: Modifier = Modifier
) {
    val driverLatLng = LatLng(state.currentLat, state.currentLng)
    val targetZoom = (15.5f + ln(state.mapZoom.toDouble()).toFloat() * 2.5f).coerceIn(10f, 19f)
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(driverLatLng, targetZoom)
    }
    var isMapLoaded by remember { mutableStateOf(false) }

    val driverMarkerState = remember { MarkerState(position = driverLatLng) }
    LaunchedEffect(driverLatLng) {
        driverMarkerState.position = driverLatLng
    }

    LaunchedEffect(isMapLoaded, state.currentLat, state.currentLng, state.mapZoom, state.mapPanX, state.mapPanY) {
        if (!isMapLoaded) return@LaunchedEffect
        try {
            if (state.mapPanX == 0f && state.mapPanY == 0f) {
                cameraPositionState.animate(
                    CameraUpdateFactory.newLatLngZoom(driverLatLng, targetZoom),
                    durationMs = 350
                )
            } else {
                cameraPositionState.animate(
                    CameraUpdateFactory.zoomTo(targetZoom),
                    durationMs = 200
                )
            }
        } catch (_: Exception) {
        }
    }

    GoogleMap(
        modifier = modifier.fillMaxSize(),
        cameraPositionState = cameraPositionState,
        properties = MapProperties(
            mapType = MapType.NORMAL,
            isTrafficEnabled = state.isOnline
        ),
        uiSettings = MapUiSettings(
            zoomControlsEnabled = false,
            compassEnabled = true,
            myLocationButtonEnabled = false,
            mapToolbarEnabled = false
        ),
        onMapLoaded = { isMapLoaded = true }
    ) {
        Marker(
            state = driverMarkerState,
            title = state.currentAccount.name.ifEmpty { "Tài xế PTship" },
            snippet = if (state.isOnline) "Đang nhận chuyến" else "Đang ngoại tuyến",
            icon = BitmapDescriptorFactory.defaultMarker(
                if (state.isOnline) BitmapDescriptorFactory.HUE_CYAN else BitmapDescriptorFactory.HUE_AZURE
            )
        )

        if (state.isOnline) {
            Circle(
                center = driverLatLng,
                radius = 120.0,
                fillColor = Color(0x3318B6C9),
                strokeColor = Color(0xAA18B6C9),
                strokeWidth = 2f
            )
        }

        val activeTrip = state.currentTrip ?: state.activeOffer
        if (activeTrip != null) {
            val pickupLatLng = LatLng(state.currentLat + 0.0045, state.currentLng - 0.0038)
            val dropoffLatLng = LatLng(state.currentLat - 0.0052, state.currentLng + 0.0046)

            val pickupMarkerState = remember(activeTrip.id) { MarkerState(position = pickupLatLng) }
            val dropoffMarkerState = remember(activeTrip.id) { MarkerState(position = dropoffLatLng) }
            LaunchedEffect(pickupLatLng, dropoffLatLng) {
                pickupMarkerState.position = pickupLatLng
                dropoffMarkerState.position = dropoffLatLng
            }

            Marker(
                state = pickupMarkerState,
                title = "Điểm đón",
                snippet = activeTrip.a,
                icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_GREEN)
            )
            Marker(
                state = dropoffMarkerState,
                title = "Điểm trả",
                snippet = activeTrip.b,
                icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_RED)
            )
            Polyline(
                points = listOf(driverLatLng, pickupLatLng),
                color = PtOnlineGreen,
                width = 8f
            )
            Polyline(
                points = listOf(pickupLatLng, dropoffLatLng),
                color = PtPrimaryBlue,
                width = 10f
            )
        }
    }
}

@Composable
private fun VectorFallbackMapLayer(
    state: DriverUiState,
    onPanMap: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "pulse")
    val pulseSize by infinite.animateFloat(
        initialValue = 24f,
        targetValue = 44f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_radius"
    )

    val landmarkPaint = remember {
        Paint().apply {
            isAntiAlias = true
            textAlign = Paint.Align.LEFT
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            color = Color(0xFF667085).toArgb()
        }
    }

    val routePaint = remember {
        Paint().apply {
            isAntiAlias = true
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            color = Color(0xFF1B1F24).toArgb()
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onPanMap(dragAmount.x * 0.6f, dragAmount.y * 0.6f)
                }
            }
    ) {
        val zoom = state.mapZoom
        val panX = state.mapPanX
        val panY = state.mapPanY

        val cx = size.width / 2f
        val cy = size.height / 2f

        fun toScreen(origX: Float, origY: Float): Offset {
            return Offset(
                cx + (origX - 195f) * zoom + panX,
                cy + (origY - 400f) * zoom + panY
            )
        }

        // 1. Base Map Background
        drawRect(color = Color(0xFFEEF0F3))

        // 2. Road Network Grid (matching HTML SVG grid & major roads)
        // Background patterned grid lines
        for (i in -4..16) {
            val y1 = 60f + i * 62f + (Math.abs(i) % 3) * 9f
            val y2 = 40f + i * 62f + (Math.abs(i) % 4) * 14f
            val p1 = toScreen(-200f, y1)
            val p2 = toScreen(600f, y2)
            drawLine(
                color = Color.White,
                start = p1,
                end = p2,
                strokeWidth = (if (Math.abs(i) % 5 == 0) 7f else 2.5f) * zoom
            )
        }

        for (i in -3..12) {
            val x1 = 20f + i * 54f + (Math.abs(i) % 3) * 10f
            val x2 = 5f + i * 56f + (Math.abs(i) % 2) * 18f
            val p1 = toScreen(x1, -200f)
            val p2 = toScreen(x2, 1000f)
            drawLine(
                color = Color.White,
                start = p1,
                end = p2,
                strokeWidth = (if (Math.abs(i) % 4 == 0) 7f else 2.5f) * zoom
            )
        }

        // 3. Curved River (matching HTML: 0,150 120,230 230,150 390,260)
        val riverPath = Path().apply {
            val p0 = toScreen(0f, 150f)
            val p1 = toScreen(120f, 230f)
            val p2 = toScreen(230f, 150f)
            val p3 = toScreen(390f, 260f)
            moveTo(p0.x, p0.y)
            lineTo(p1.x, p1.y)
            lineTo(p2.x, p2.y)
            lineTo(p3.x, p3.y)
        }
        drawPath(
            path = riverPath,
            color = Color(0xFF9FD3E6),
            style = Stroke(width = 8f * zoom, cap = StrokeCap.Round)
        )

        // 4. Landmarks from HTML
        landmarkPaint.textSize = (13f * density * zoom).coerceIn(10f, 24f)
        val landmarks = listOf(
            Triple(30f, 300f, "🏥 Bệnh viện"),
            Triple(240f, 200f, "🏫 Trường học"),
            Triple(230f, 470f, "🌳 Công viên"),
            Triple(50f, 620f, "🏢 Tòa nhà"),
            Triple(220f, 560f, "🏫 Cao đẳng")
        )
        landmarks.forEach { (lx, ly, txt) ->
            val pos = toScreen(lx, ly)
            drawContext.canvas.nativeCanvas.drawText(txt, pos.x, pos.y, landmarkPaint)
        }

        // 5. Active Trip or Offering Route Line
        val activeTrip = state.currentTrip ?: state.activeOffer
        if (activeTrip != null) {
            val driverPos = toScreen(195f, 400f)
            val pickupPos = toScreen(110f, 320f)
            val dropoffPos = toScreen(290f, 490f)

            // Route from driver to pickup
            drawLine(
                color = PtOnlineGreen,
                start = driverPos,
                end = pickupPos,
                strokeWidth = 4f * zoom,
                cap = StrokeCap.Round
            )
            // Route from pickup to dropoff
            drawLine(
                color = PtPrimaryBlue,
                start = pickupPos,
                end = dropoffPos,
                strokeWidth = 6f * zoom,
                cap = StrokeCap.Round
            )

            // Pickup point marker (Green)
            drawCircle(color = Color.White, radius = 10f * zoom, center = pickupPos)
            drawCircle(color = PtOnlineGreen, radius = 7f * zoom, center = pickupPos)
            drawCircle(color = Color.White, radius = 3f * zoom, center = pickupPos)

            // Dropoff point marker (Red)
            drawCircle(color = Color.White, radius = 10f * zoom, center = dropoffPos)
            drawCircle(color = PtErrorRed, radius = 7f * zoom, center = dropoffPos)
            drawCircle(color = Color.White, radius = 3f * zoom, center = dropoffPos)

            // Address Labels
            routePaint.textSize = (12f * density * zoom).coerceIn(10f, 20f)
            drawContext.canvas.nativeCanvas.drawText("ĐÓN: ${activeTrip.a}", pickupPos.x, pickupPos.y - 14f * zoom, routePaint)
            drawContext.canvas.nativeCanvas.drawText("TRẢ: ${activeTrip.b}", dropoffPos.x, dropoffPos.y + 22f * zoom, routePaint)
        }

        // 6. Center Driver Marker (matching HTML: circle cx="195" cy="400" r="30" fill="#18b6c9" opacity=".22" & r="10" stroke="#fff" width="3")
        val driverCenter = toScreen(195f, 400f)
        if (state.isOnline) {
            drawCircle(
                color = Color(0xFF18B6C9).copy(alpha = 0.22f),
                radius = pulseSize * zoom,
                center = driverCenter
            )
        }
        drawCircle(
            color = Color(0xFF18B6C9),
            radius = 12f * zoom,
            center = driverCenter
        )
        drawCircle(
            color = Color.White,
            radius = 12f * zoom,
            center = driverCenter,
            style = Stroke(width = 3.5f * zoom)
        )
    }
}
