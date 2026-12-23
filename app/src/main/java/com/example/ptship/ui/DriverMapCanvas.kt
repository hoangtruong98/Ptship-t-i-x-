package com.example.ptship.ui

import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.ptship.model.DEMAND_GRID_STEP_DEG
import com.example.ptship.model.DriverUiState
import com.example.ptship.model.HIGH_DEMAND_ORDER_THRESHOLD
import com.example.ui.theme.*
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapType
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.Polygon
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.rememberCameraPositionState
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sinh

private fun isValidGoogleMapsKey(key: String?): Boolean {
    val clean = key?.trim().orEmpty()
    return clean.startsWith("AIza") && clean.length >= 30
}

private fun worldPxToLatLng(px: Double, py: Double, zoom: Int): Pair<Double, Double> {
    val scale = MapProjection.TILE_SIZE * 2.0.pow(zoom.toDouble())
    val lng = (px / scale) * 360.0 - 180.0
    val n = PI - 2.0 * PI * py / scale
    val lat = Math.toDegrees(kotlin.math.atan(sinh(n)))
    return lat to lng
}

private val DemandRedFill = Color(0x52EF4444)
private val DemandRedStroke = Color(0xCCDC2626)
private val DemandYellowFill = Color(0x4DFACC15)
private val DemandYellowStroke = Color(0xCCCA8A04)
private val DemandWhiteFill = Color(0x42FFFFFF)
private val DemandWhiteStroke = Color(0x6694A3B8)

@Composable
fun DriverMapCanvas(
    state: DriverUiState,
    onPanMap: (Float, Float) -> Unit,
    onPinchZoom: (Float) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val hasConfiguredMapsKey = remember(context) {
        val buildConfigValid = isValidGoogleMapsKey(BuildConfig.MAPS_API_KEY)
        val manifestValid = try {
            val appInfo = context.packageManager.getApplicationInfo(
                context.packageName,
                PackageManager.GET_META_DATA
            )
            val metaKey = appInfo.metaData?.getString("com.google.android.geo.API_KEY")
            isValidGoogleMapsKey(metaKey)
        } catch (_: Exception) {
            false
        }
        buildConfigValid && manifestValid
    }

    key(hasConfiguredMapsKey) {
        if (hasConfiguredMapsKey) {
            GoogleMapLayer(state = state, modifier = modifier)
        } else {
            LiveOsmMapLayer(
                state = state,
                onPanMap = onPanMap,
                onPinchZoom = onPinchZoom,
                modifier = modifier
            )
        }
    }
}

@Composable
private fun GoogleMapLayer(
    state: DriverUiState,
    modifier: Modifier = Modifier
) {
    val driverLatLng = LatLng(state.currentLat, state.currentLng)
    val targetZoom = (15.0f + ln(state.mapZoom.toDouble()).toFloat() * 2.2f).coerceIn(11f, 19f)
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
        // Demand grid polygons around driver
        val baseRow = floor(state.currentLat / DEMAND_GRID_STEP_DEG).toInt()
        val baseCol = floor(state.currentLng / DEMAND_GRID_STEP_DEG).toInt()
        for (r in (baseRow - 3)..(baseRow + 3)) {
            for (c in (baseCol - 3)..(baseCol + 3)) {
                val count = state.demandZoneCounts[r to c] ?: 0
                val minLat = r * DEMAND_GRID_STEP_DEG
                val maxLat = (r + 1) * DEMAND_GRID_STEP_DEG
                val minLng = c * DEMAND_GRID_STEP_DEG
                val maxLng = (c + 1) * DEMAND_GRID_STEP_DEG
                val (fill, stroke) = when {
                    count >= HIGH_DEMAND_ORDER_THRESHOLD -> DemandRedFill to DemandRedStroke
                    count >= 1 -> DemandYellowFill to DemandYellowStroke
                    else -> DemandWhiteFill to DemandWhiteStroke
                }
                Polygon(
                    points = listOf(
                        LatLng(minLat, minLng),
                        LatLng(minLat, maxLng),
                        LatLng(maxLat, maxLng),
                        LatLng(maxLat, minLng)
                    ),
                    fillColor = fill,
                    strokeColor = stroke,
                    strokeWidth = 2f
                )
            }
        }

        Marker(
            state = driverMarkerState,
            title = state.currentAccount.name.ifEmpty { "Tài xế PTship" },
            snippet = if (state.isOnline) "Đang trực tuyến" else "Ngoại tuyến",
            icon = BitmapDescriptorFactory.defaultMarker(
                if (state.isOnline) BitmapDescriptorFactory.HUE_CYAN else BitmapDescriptorFactory.HUE_AZURE
            )
        )

        val activeTrip = state.currentTrip ?: state.activeOffer
        if (activeTrip != null) {
            val pickupLatLng = if (activeTrip.pickupLat != null && activeTrip.pickupLng != null) {
                LatLng(activeTrip.pickupLat, activeTrip.pickupLng)
            } else {
                LatLng(state.currentLat + 0.0040, state.currentLng - 0.0032)
            }
            val dropoffLatLng = if (activeTrip.dropoffLat != null && activeTrip.dropoffLng != null) {
                LatLng(activeTrip.dropoffLat, activeTrip.dropoffLng)
            } else {
                LatLng(state.currentLat - 0.0048, state.currentLng + 0.0042)
            }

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
private fun LiveOsmMapLayer(
    state: DriverUiState,
    onPanMap: (Float, Float) -> Unit,
    onPinchZoom: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val tileLoader = remember(context) { MapTileLoader(context) }
    val loadedBitmaps = remember { mutableStateMapOf<String, Bitmap>() }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var tileTick by remember { mutableIntStateOf(0) }

    val continuousZoom = (14.8f + ln(state.mapZoom.toDouble()).toFloat() * 2.2f).coerceIn(11f, 18.5f)
    val tileZoom = continuousZoom.roundToInt().coerceIn(11, 18)
    val scaleFactor = 2.0.pow((continuousZoom - tileZoom).toDouble()).toFloat()
    val effectiveTilePx = (MapProjection.TILE_SIZE * density.density * scaleFactor).toFloat()

    val infinite = rememberInfiniteTransition(label = "gps_pulse")
    val pulseProgress by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_progress"
    )

    val countPaint = remember {
        Paint().apply {
            isAntiAlias = true
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            color = Color.White.toArgb()
        }
    }

    val routePaint = remember {
        Paint().apply {
            isAntiAlias = true
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            color = Color(0xFF0F172A).toArgb()
            setShadowLayer(4f, 0f, 1f, Color.White.toArgb())
        }
    }

    val (driverWorldX, driverWorldY) = MapProjection.latLngToWorldPx(state.currentLat, state.currentLng, tileZoom)
    val pxPerTileUnit = effectiveTilePx / MapProjection.TILE_SIZE.toFloat()

    val centerWorldX = driverWorldX - state.mapPanX / pxPerTileUnit
    val centerWorldY = driverWorldY - state.mapPanY / pxPerTileUnit

    val halfW = canvasSize.width / 2f
    val halfH = canvasSize.height / 2f
    val minTileX = if (canvasSize.width > 0) floor((centerWorldX - halfW / pxPerTileUnit) / MapProjection.TILE_SIZE).toInt() else 0
    val maxTileX = if (canvasSize.width > 0) ceil((centerWorldX + halfW / pxPerTileUnit) / MapProjection.TILE_SIZE).toInt() else 0
    val minTileY = if (canvasSize.height > 0) floor((centerWorldY - halfH / pxPerTileUnit) / MapProjection.TILE_SIZE).toInt() else 0
    val maxTileY = if (canvasSize.height > 0) ceil((centerWorldY + halfH / pxPerTileUnit) / MapProjection.TILE_SIZE).toInt() else 0

    LaunchedEffect(tileZoom, minTileX, maxTileX, minTileY, maxTileY) {
        if (canvasSize.width == 0 || canvasSize.height == 0) return@LaunchedEffect
        val maxIdx = 1 shl tileZoom
        for (tx in minTileX..maxTileX) {
            for (ty in minTileY..maxTileY) {
                if (ty < 0 || ty >= maxIdx) continue
                val wrappedX = ((tx % maxIdx) + maxIdx) % maxIdx
                val key = "${tileZoom}_${wrappedX}_${ty}"
                if (loadedBitmaps.containsKey(key)) continue
                val cached = tileLoader.getCached(tileZoom, wrappedX, ty)
                if (cached != null) {
                    loadedBitmaps[key] = cached
                } else {
                    launch {
                        val bmp = tileLoader.loadTile(tileZoom, wrappedX, ty)
                        if (bmp != null) {
                            loadedBitmaps[key] = bmp
                            tileTick++
                        }
                    }
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFFF5F8FE))
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { canvasSize = it }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoomChange, _ ->
                        if (zoomChange != 1f) {
                            onPinchZoom(zoomChange)
                        }
                        if (pan.x != 0f || pan.y != 0f) {
                            onPanMap(pan.x, pan.y)
                        }
                    }
                }
        ) {
            // Subtle logo-tinted background grid fallback while tiles download
            val gridStep = 48.dp.toPx()
            val gridColor = Color(0xFFDCE5F4)
            var gx = (state.mapPanX % gridStep)
            while (gx < size.width) {
                drawLine(gridColor, Offset(gx, 0f), Offset(gx, size.height), strokeWidth = 1f)
                gx += gridStep
            }
            var gy = (state.mapPanY % gridStep)
            while (gy < size.height) {
                drawLine(gridColor, Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1f)
                gy += gridStep
            }

            // 1. OpenStreetMap Live Street Tiles
            val unusedTick = tileTick
            if (unusedTick >= 0) {
                val maxIdx = 1 shl tileZoom
                val tileSizeInt = ceil(effectiveTilePx).toInt() + 1
                for (tx in minTileX..maxTileX) {
                    for (ty in minTileY..maxTileY) {
                        if (ty < 0 || ty >= maxIdx) continue
                        val wrappedX = ((tx % maxIdx) + maxIdx) % maxIdx
                        val key = "${tileZoom}_${wrappedX}_${ty}"
                        val bmp = loadedBitmaps[key] ?: continue

                        val tileWorldLeft = tx * MapProjection.TILE_SIZE
                        val tileWorldTop = ty * MapProjection.TILE_SIZE
                        val screenLeft = (size.width / 2f + (tileWorldLeft - centerWorldX) * pxPerTileUnit).roundToInt()
                        val screenTop = (size.height / 2f + (tileWorldTop - centerWorldY) * pxPerTileUnit).roundToInt()

                        drawImage(
                            image = bmp.asImageBitmap(),
                            dstOffset = IntOffset(screenLeft, screenTop),
                            dstSize = IntSize(tileSizeInt, tileSizeInt)
                        )
                    }
                }
            }

            fun latLngToScreen(lat: Double, lng: Double): Offset {
                val (wx, wy) = MapProjection.latLngToWorldPx(lat, lng, tileZoom)
                return Offset(
                    (size.width / 2f + (wx - centerWorldX) * pxPerTileUnit).toFloat(),
                    (size.height / 2f + (wy - centerWorldY) * pxPerTileUnit).toFloat()
                )
            }

            // 2. Demand Heatmap Grid Zones (Red = high >=3, Yellow = low 1..2, White = none 0)
            val (topLeftLat, topLeftLng) = worldPxToLatLng(
                centerWorldX - size.width / (2f * pxPerTileUnit),
                centerWorldY - size.height / (2f * pxPerTileUnit),
                tileZoom
            )
            val (botRightLat, botRightLng) = worldPxToLatLng(
                centerWorldX + size.width / (2f * pxPerTileUnit),
                centerWorldY + size.height / (2f * pxPerTileUnit),
                tileZoom
            )
            val minRow = floor(botRightLat / DEMAND_GRID_STEP_DEG).toInt()
            val maxRow = ceil(topLeftLat / DEMAND_GRID_STEP_DEG).toInt()
            val minCol = floor(topLeftLng / DEMAND_GRID_STEP_DEG).toInt()
            val maxCol = ceil(botRightLng / DEMAND_GRID_STEP_DEG).toInt()

            val cellCount = (maxRow - minRow + 1) * (maxCol - minCol + 1)
            if (cellCount in 1..220) {
                val gap = 2.dp.toPx()
                val corner = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                countPaint.textSize = 11.sp.toPx()
                for (row in minRow..maxRow) {
                    for (col in minCol..maxCol) {
                        val orderCount = state.demandZoneCounts[row to col] ?: 0
                        val cellTopLeft = latLngToScreen(
                            (row + 1) * DEMAND_GRID_STEP_DEG,
                            col * DEMAND_GRID_STEP_DEG
                        )
                        val cellBotRight = latLngToScreen(
                            row * DEMAND_GRID_STEP_DEG,
                            (col + 1) * DEMAND_GRID_STEP_DEG
                        )
                        val left = cellTopLeft.x + gap
                        val top = cellTopLeft.y + gap
                        val w = (cellBotRight.x - cellTopLeft.x) - gap * 2
                        val h = (cellBotRight.y - cellTopLeft.y) - gap * 2
                        if (w < 8f || h < 8f) continue

                        val (fill, stroke) = when {
                            orderCount >= HIGH_DEMAND_ORDER_THRESHOLD -> DemandRedFill to DemandRedStroke
                            orderCount >= 1 -> DemandYellowFill to DemandYellowStroke
                            else -> DemandWhiteFill to DemandWhiteStroke
                        }

                        drawRoundRect(
                            color = fill,
                            topLeft = Offset(left, top),
                            size = Size(w, h),
                            cornerRadius = corner
                        )
                        drawRoundRect(
                            color = stroke,
                            topLeft = Offset(left, top),
                            size = Size(w, h),
                            cornerRadius = corner,
                            style = Stroke(width = if (orderCount > 0) 1.6.dp.toPx() else 1.dp.toPx())
                        )

                        if (orderCount > 0 && w >= 42f && h >= 42f) {
                            val badgeColor = if (orderCount >= HIGH_DEMAND_ORDER_THRESHOLD) {
                                Color(0xFFDC2626)
                            } else {
                                Color(0xFFCA8A04)
                            }
                            val cx = left + w / 2f
                            val cy = top + h / 2f
                            drawCircle(color = badgeColor, radius = 11.dp.toPx(), center = Offset(cx, cy))
                            drawContext.canvas.nativeCanvas.drawText(
                                orderCount.toString(),
                                cx,
                                cy + 4.dp.toPx(),
                                countPaint
                            )
                        }
                    }
                }
            }

            // 3. Active Trip / Offer Route
            val driverScreen = latLngToScreen(state.currentLat, state.currentLng)
            val activeTrip = state.currentTrip ?: state.activeOffer
            if (activeTrip != null) {
                val pickupLat = activeTrip.pickupLat ?: (state.currentLat + 0.0038)
                val pickupLng = activeTrip.pickupLng ?: (state.currentLng - 0.0030)
                val dropoffLat = activeTrip.dropoffLat ?: (state.currentLat - 0.0046)
                val dropoffLng = activeTrip.dropoffLng ?: (state.currentLng + 0.0042)

                val pickupPos = latLngToScreen(pickupLat, pickupLng)
                val dropoffPos = latLngToScreen(dropoffLat, dropoffLng)

                drawLine(
                    color = PtOnlineGreen,
                    start = driverScreen,
                    end = pickupPos,
                    strokeWidth = 4.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = PtPrimaryBlue,
                    start = pickupPos,
                    end = dropoffPos,
                    strokeWidth = 5.dp.toPx(),
                    cap = StrokeCap.Round
                )

                drawCircle(color = Color.White, radius = 10.dp.toPx(), center = pickupPos)
                drawCircle(color = PtOnlineGreen, radius = 7.dp.toPx(), center = pickupPos)
                drawCircle(color = Color.White, radius = 3.dp.toPx(), center = pickupPos)

                drawCircle(color = Color.White, radius = 10.dp.toPx(), center = dropoffPos)
                drawCircle(color = PtErrorRed, radius = 7.dp.toPx(), center = dropoffPos)
                drawCircle(color = Color.White, radius = 3.dp.toPx(), center = dropoffPos)

                routePaint.textSize = 11.sp.toPx()
                drawContext.canvas.nativeCanvas.drawText("ĐÓN", pickupPos.x, pickupPos.y - 14.dp.toPx(), routePaint)
                drawContext.canvas.nativeCanvas.drawText("TRẢ", dropoffPos.x, dropoffPos.y + 20.dp.toPx(), routePaint)
            }

            // 4. Driver Live GPS Marker (Blue directional navigation pin matching mockup)
            val pinColor = if (state.isOnline) PtMapBluePin else Color(0xFF475569)
            val animatedRadius = (18f + pulseProgress * 30f) * density.density
            val animatedAlpha = (1f - pulseProgress) * 0.30f
            drawCircle(
                color = pinColor.copy(alpha = animatedAlpha),
                radius = animatedRadius,
                center = driverScreen
            )

            // Soft outer halo ring
            drawCircle(
                color = pinColor.copy(alpha = 0.20f),
                radius = 22.dp.toPx(),
                center = driverScreen
            )

            // Drop shadow
            drawCircle(
                color = Color.Black.copy(alpha = 0.24f),
                radius = 15.dp.toPx(),
                center = Offset(driverScreen.x, driverScreen.y + 2.5.dp.toPx())
            )

            // White ring border + solid blue inner circle
            drawCircle(
                color = Color.White,
                radius = 15.dp.toPx(),
                center = driverScreen
            )
            drawCircle(
                color = pinColor,
                radius = 12.dp.toPx(),
                center = driverScreen
            )

            // Crisp angled white navigation arrow inside pin
            val arrowR = 7.dp.toPx()
            val arrowPath = Path().apply {
                moveTo(driverScreen.x, driverScreen.y - arrowR)
                lineTo(driverScreen.x + arrowR * 0.78f, driverScreen.y + arrowR * 0.80f)
                lineTo(driverScreen.x, driverScreen.y + arrowR * 0.36f)
                lineTo(driverScreen.x - arrowR * 0.78f, driverScreen.y + arrowR * 0.80f)
                close()
            }
            rotate(degrees = 32f, pivot = driverScreen) {
                drawPath(path = arrowPath, color = Color.White)
            }
        }

        // Subtle OSM Attribution (light translucent for white theme)
        Surface(
            color = Color(0xD9FFFFFF),
            shape = RoundedCornerShape(4.dp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 8.dp, bottom = 2.dp)
        ) {
            Text(
                text = "© OpenStreetMap",
                fontSize = 9.sp,
                color = Color(0xFF475569),
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
            )
        }
    }
}
