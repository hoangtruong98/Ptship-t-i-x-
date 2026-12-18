package com.example

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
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

                val locationPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) { permissions ->
                    hasLocationPermission = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                        permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
                }

                LaunchedEffect(state.isAuthenticated, state.isOnline) {
                    if (state.isAuthenticated && state.isOnline && !hasLocationPermission) {
                        locationPermissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    }
                }

                DisposableEffect(state.isAuthenticated, state.isOnline, hasLocationPermission) {
                    val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                    val listener = object : LocationListener {
                        override fun onLocationChanged(location: Location) {
                            vm.updateDeviceLocation(location.latitude, location.longitude)
                        }
                    }

                    if (state.isAuthenticated && state.isOnline && hasLocationPermission && locationManager != null) {
                        try {
                            val lastGps = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                            val lastNet = locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                            val best = lastGps ?: lastNet
                            if (best != null) {
                                vm.updateDeviceLocation(best.latitude, best.longitude)
                            }
                            if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                                locationManager.requestLocationUpdates(
                                    LocationManager.GPS_PROVIDER,
                                    5000L,
                                    10f,
                                    listener
                                )
                            }
                            if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                                locationManager.requestLocationUpdates(
                                    LocationManager.NETWORK_PROVIDER,
                                    5000L,
                                    10f,
                                    listener
                                )
                            }
                        } catch (_: Exception) {
                        }
                    }

                    onDispose {
                        try {
                            locationManager?.removeUpdates(listener)
                        } catch (_: Exception) {
                        }
                    }
                }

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
                            onSwitchAuthScreen = vm::setAuthScreen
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
                                onZoomIn = vm::zoomIn,
                                onZoomOut = vm::zoomOut,
                                onRecenter = vm::recenterMap,
                                onToggleOnline = vm::toggleOnline,
                                onSelectVehicleType = vm::setVehicleType,
                                onToggleWalletEye = vm::toggleWalletEye,
                                onNavigate = vm::navigateTo,
                                onAcceptOffer = vm::acceptOffer,
                                onRejectOffer = vm::rejectOffer,
                                onCompleteTrip = vm::completeTrip,
                                onCancelTrip = vm::cancelTrip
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
