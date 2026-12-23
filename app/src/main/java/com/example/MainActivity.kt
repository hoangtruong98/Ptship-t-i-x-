package com.example

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ptship.data.PtShipFirebase
import com.example.ptship.model.ScreenDestination
import com.example.ptship.ui.*
import com.example.ptship.viewmodel.DriverViewModel
import com.example.ui.theme.PtShipTheme
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource

class MainActivity : ComponentActivity() {
    @SuppressLint("MissingPermission")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val firestoreDb = PtShipFirebase.init(applicationContext)
        enableEdgeToEdge()
        setContent {
            PtShipTheme {
                val context = LocalContext.current
                val vm: DriverViewModel = viewModel()
                val state by vm.uiState.collectAsStateWithLifecycle()

                LaunchedEffect(firestoreDb) {
                    vm.attachFirestore(firestoreDb, enableCloudFallback = true)
                }

                var hasLocationPermission by remember {
                    mutableStateOf(
                        ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.ACCESS_FINE_LOCATION
                        ) == PackageManager.PERMISSION_GRANTED ||
                            ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            ) == PackageManager.PERMISSION_GRANTED
                    )
                }

                var locationRefreshTick by remember { mutableIntStateOf(0) }

                val locationPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) { permissions ->
                    val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                        permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
                    hasLocationPermission = granted
                    vm.updateLocationPermission(granted)
                    if (granted) {
                        locationRefreshTick++
                    }
                }

                fun requestLocationPermissionOrRefresh() {
                    if (hasLocationPermission) {
                        vm.setLocating(true)
                        locationRefreshTick++
                    } else {
                        locationPermissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    }
                }

                // Request permission immediately when opening the app so real GPS snaps in automatically
                LaunchedEffect(Unit) {
                    vm.updateLocationPermission(hasLocationPermission)
                    if (!hasLocationPermission) {
                        locationPermissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    }
                }

                // Re-verify on login entering the app if permission still missing
                LaunchedEffect(state.isAuthenticated) {
                    if (state.isAuthenticated && !hasLocationPermission) {
                        locationPermissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    } else if (state.isAuthenticated && hasLocationPermission) {
                        locationRefreshTick++
                    }
                }

                // Stream live GPS position continuously whenever permission is granted (even before toggling Online)
                DisposableEffect(hasLocationPermission, locationRefreshTick) {
                    val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                    val fusedClient = try {
                        LocationServices.getFusedLocationProviderClient(context)
                    } catch (_: Exception) {
                        null
                    }
                    val cancellationTokenSource = CancellationTokenSource()

                    val applyLocation: (Location) -> Unit = { loc ->
                        vm.updateDeviceLocation(
                            lat = loc.latitude,
                            lng = loc.longitude,
                            accuracyMeters = loc.accuracy,
                            isRealFix = true
                        )
                    }

                    val lmListener = object : LocationListener {
                        override fun onLocationChanged(location: Location) {
                            applyLocation(location)
                        }
                    }

                    val fusedCallback = object : LocationCallback() {
                        override fun onLocationResult(result: LocationResult) {
                            result.lastLocation?.let(applyLocation)
                        }
                    }

                    if (hasLocationPermission) {
                        vm.setLocating(true)

                        // 1. Grab freshest last-known fix from LocationManager immediately
                        if (locationManager != null) {
                            try {
                                val candidates = listOfNotNull(
                                    runCatching { locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER) }.getOrNull(),
                                    runCatching { locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) }.getOrNull(),
                                    runCatching { locationManager.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER) }.getOrNull()
                                )
                                val bestLast = candidates.maxWithOrNull(
                                    compareBy<Location> { it.time / 10_000L }.thenBy { -it.accuracy }
                                )
                                if (bestLast != null) {
                                    applyLocation(bestLast)
                                }

                                // 2. Request immediate single current fix on API 30+
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                    val provider = when {
                                        locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
                                        locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
                                        else -> null
                                    }
                                    if (provider != null) {
                                        locationManager.getCurrentLocation(
                                            provider,
                                            null,
                                            ContextCompat.getMainExecutor(context)
                                        ) { loc ->
                                            if (loc != null) applyLocation(loc)
                                        }
                                    }
                                }

                                // 3. Continuous LocationManager updates (every 3s / 5m)
                                if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                                    locationManager.requestLocationUpdates(
                                        LocationManager.GPS_PROVIDER,
                                        3000L,
                                        5f,
                                        lmListener,
                                        Looper.getMainLooper()
                                    )
                                }
                                if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                                    locationManager.requestLocationUpdates(
                                        LocationManager.NETWORK_PROVIDER,
                                        3000L,
                                        5f,
                                        lmListener,
                                        Looper.getMainLooper()
                                    )
                                }
                            } catch (_: Exception) {
                            }
                        }

                        // 4. Google Play Services FusedLocationProviderClient for fastest high-accuracy GPS lock
                        if (fusedClient != null) {
                            try {
                                fusedClient.lastLocation.addOnSuccessListener { loc ->
                                    if (loc != null) applyLocation(loc)
                                }
                                fusedClient.getCurrentLocation(
                                    Priority.PRIORITY_HIGH_ACCURACY,
                                    cancellationTokenSource.token
                                ).addOnSuccessListener { loc ->
                                    if (loc != null) applyLocation(loc)
                                }
                                val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 3000L)
                                    .setMinUpdateIntervalMillis(1500L)
                                    .setMinUpdateDistanceMeters(5f)
                                    .build()
                                fusedClient.requestLocationUpdates(
                                    req,
                                    fusedCallback,
                                    Looper.getMainLooper()
                                )
                            } catch (_: Exception) {
                            }
                        }
                    }

                    onDispose {
                        cancellationTokenSource.cancel()
                        try {
                            locationManager?.removeUpdates(lmListener)
                        } catch (_: Exception) {
                        }
                        try {
                            fusedClient?.removeLocationUpdates(fusedCallback)
                        } catch (_: Exception) {
                        }
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    androidx.compose.runtime.key(state.isAuthenticated) {
                        if (!state.isAuthenticated) {
                            if (state.authScreen != com.example.ptship.model.AuthScreenType.LOGIN) {
                                BackHandler {
                                    vm.setAuthScreen(com.example.ptship.model.AuthScreenType.LOGIN)
                                }
                            }
                            AuthRootScreen(
                                state = state,
                                onLogin = vm::login,
                                onRegister = vm::register,
                                onCheckApproval = vm::checkApprovalStatus,
                                onSwitchAuthScreen = vm::setAuthScreen,
                                onQuickTestMode = vm::enterQuickTestMode
                            )
                        } else {
                            if (state.currentScreen != ScreenDestination.HOME) {
                                BackHandler {
                                    vm.navigateBack()
                                }
                            }

                            Box(modifier = Modifier.fillMaxSize()) {
                                androidx.compose.runtime.key(state.currentScreen) {
                                    when (state.currentScreen) {
                                ScreenDestination.HOME -> HomeMapScreen(
                                    state = state,
                                    onPanMap = vm::panMap,
                                    onPinchZoom = vm::pinchZoom,
                                    onZoomIn = vm::zoomIn,
                                    onZoomOut = vm::zoomOut,
                                    onRecenter = {
                                        vm.recenterMap()
                                        requestLocationPermissionOrRefresh()
                                    },
                                    onRequestLocationRefresh = { requestLocationPermissionOrRefresh() },
                                    onToggleOnline = vm::toggleOnline,
                                    onSelectVehicleType = vm::setVehicleType,
                                    onSetPickupRadius = vm::setPickupRadius,
                                    onToggleAutoAccept = vm::toggleAutoAccept,
                                    onToggleBiker = vm::toggleBiker,
                                    onToggleDelivery2h = vm::toggleDelivery2h,
                                    onToggleWalletEye = vm::toggleWalletEye,
                                    onNavigate = vm::navigateTo,
                                    onAcceptOffer = vm::acceptOffer,
                                    onRejectOffer = vm::rejectOffer,
                                    onArrivedPickup = vm::markArrivedPickup,
                                    onPickedUp = vm::markPickedUp,
                                    onOpenCompleteSummary = vm::openCompleteSummary,
                                    onDismissCompleteSummary = vm::dismissCompleteSummary,
                                    onCompleteTrip = vm::completeTrip,
                                    onCancelTrip = vm::cancelTrip,
                                    onTriggerTestOffer = vm::triggerTestTripOffer
                                )
                                ScreenDestination.PROFILE -> ProfileScreen(
                                    state = state,
                                    onBack = vm::navigateBack,
                                    onNavigate = vm::navigateTo
                                )
                                ScreenDestination.INFO -> DriverInfoScreen(
                                    state = state,
                                    onBack = vm::navigateBack
                                )
                                ScreenDestination.WALLET -> WalletScreen(
                                    state = state,
                                    onDeposit = vm::deposit,
                                    onWithdraw = vm::withdraw,
                                    onUpdateLinkedBank = vm::updateLinkedBank,
                                    onToggleAutoDeposit = vm::toggleAutoDepositWithdraw,
                                    onBack = vm::navigateBack
                                )
                                ScreenDestination.NOTIF -> NotificationsScreen(
                                    state = state,
                                    onBack = vm::navigateBack
                                )
                                ScreenDestination.CREATE -> CreateRideScreen(
                                    state = state,
                                    onCreateRide = vm::createManualRide,
                                    onBack = vm::navigateBack
                                )
                                ScreenDestination.FAV -> FavoriteDestinationsScreen(
                                    state = state,
                                    onAddFavorite = vm::addFavorite,
                                    onDeleteFavorite = vm::deleteFavorite,
                                    onBack = vm::navigateBack
                                )
                                ScreenDestination.TRIPS -> TripHistoryScreen(
                                    state = state,
                                    onBack = vm::navigateBack
                                )
                                ScreenDestination.SETTINGS -> SettingsScreen(
                                    state = state,
                                    onToggleSound = vm::toggleSound,
                                    onSelectVehicleType = vm::setVehicleType,
                                    onSetPickupRadius = vm::setPickupRadius,
                                    onToggleAutoAccept = vm::toggleAutoAccept,
                                    onToggleBiker = vm::toggleBiker,
                                    onToggleDelivery2h = vm::toggleDelivery2h,
                                    onLogout = vm::logout,
                                    onBack = vm::navigateBack
                                )
                                ScreenDestination.PERF -> PerformanceScreen(
                                    state = state,
                                    onBack = vm::navigateBack
                                )
                                ScreenDestination.INC -> IncomeAndExpensesScreen(
                                    state = state,
                                    onBack = vm::navigateBack
                                )
                                ScreenDestination.VEH -> VehiclesScreen(
                                    state = state,
                                    onApproveVehicle = vm::approveVehicle,
                                    onAddVehicle = vm::addVehicle,
                                    onBack = vm::navigateBack
                                )
                                ScreenDestination.INSUR -> InsuranceScreen(
                                    onBack = vm::navigateBack
                                )
                                ScreenDestination.MAPC -> MapContributionScreen(
                                    state = state,
                                    onSubmit = vm::submitMapContribution,
                                    onBack = vm::navigateBack
                                )
                                ScreenDestination.SOS -> SosScreen(
                                    onBack = vm::navigateBack
                                )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
