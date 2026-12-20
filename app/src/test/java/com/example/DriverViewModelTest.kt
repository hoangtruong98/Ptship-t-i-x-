package com.example

import com.example.ptship.model.AuthScreenType
import com.example.ptship.model.VehicleApprovalStatus
import com.example.ptship.model.VehicleType
import com.example.ptship.viewmodel.DriverViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DriverViewModelTest {

    @Test
    fun loginSucceedsWithValidCredentials() {
        val vm = DriverViewModel()
        assertFalse(vm.uiState.value.isAuthenticated)

        // Invalid credentials
        vm.login("0901234567", "wrongpass")
        assertFalse(vm.uiState.value.isAuthenticated)
        assertTrue(vm.uiState.value.authError.isNotEmpty())

        // Valid credentials
        vm.login("0901234567", "123456")
        assertTrue(vm.uiState.value.isAuthenticated)
        assertEquals("Nguyễn Văn An", vm.uiState.value.currentAccount.name)
    }

    @Test
    fun registerAndWaitApprovalFlowWorks() {
        val vm = DriverViewModel()
        vm.register(
            name = "Trần Văn Bình",
            phone = "0987654321",
            pass = "654321",
            registerBike = true,
            bikePlate = "59B1-999.88",
            registerCar = false,
            carPlate = "",
            cccdFront = true,
            cccdBack = true,
            licenseFront = true,
            licenseBack = true,
            provinceId = "phutho",
            zoneName = "TP. Việt Trì"
        )

        assertEquals(AuthScreenType.WAIT_APPROVAL, vm.uiState.value.authScreen)
        assertEquals("pending", vm.uiState.value.pendingRegisteredAccount?.status)
        assertEquals("phutho", vm.uiState.value.pendingRegisteredAccount?.provinceId)
        assertEquals("TP. Việt Trì", vm.uiState.value.pendingRegisteredAccount?.zoneName)

        vm.checkApprovalStatus()
        assertTrue(vm.uiState.value.authInfo.isNotEmpty())
    }

    @Test
    fun manualRideCreationAndTripCompletionUpdatesBalance() {
        val vm = DriverViewModel()
        vm.login("0901234567", "123456")

        val initialBalance = vm.uiState.value.walletBalance
        val initialIncome = vm.uiState.value.todayIncome

        vm.createManualRide(
            pickup = "10 Hai Bà Trưng",
            dropoff = "Chợ Bến Thành",
            priceStr = "50000"
        )

        val trip = vm.uiState.value.currentTrip
        assertNotNull(trip)
        assertEquals(50000L, trip?.amt)

        val expectedNet = trip!!.netAmount(vm.uiState.value.commissionRate) // 50000 - 20% = 40000
        assertEquals(40000L, expectedNet)

        vm.completeTrip()

        assertNull(vm.uiState.value.currentTrip)
        assertEquals(initialBalance + expectedNet, vm.uiState.value.walletBalance)
        assertEquals(initialIncome + expectedNet, vm.uiState.value.todayIncome)
        assertEquals(1, vm.uiState.value.tripHistory.size)
    }

    @Test
    fun withdrawValidatesBalanceCorrectly() {
        val vm = DriverViewModel()
        vm.login("0901234567", "123456")

        val initialBalance = vm.uiState.value.walletBalance

        // First earn some money
        vm.createManualRide("A", "B", "100000")
        vm.completeTrip() // net 80000

        val balance = vm.uiState.value.walletBalance
        assertEquals(initialBalance + 80000L, balance)

        // Try to withdraw more than balance
        vm.withdraw("2000000")
        assertEquals(initialBalance + 80000L, vm.uiState.value.walletBalance)
        assertTrue(vm.uiState.value.walletMessage.contains("Số dư không đủ"))

        // Withdraw valid amount
        vm.withdraw("50000")
        assertEquals(initialBalance + 30000L, vm.uiState.value.walletBalance)
        assertTrue(vm.uiState.value.walletMessage.contains("thành công"))
    }

    @Test
    fun favoriteDestinationsManagement() {
        val vm = DriverViewModel()
        val initialCount = vm.uiState.value.favoriteDestinations.size

        vm.addFavorite("Đại học Sư phạm")
        assertEquals(initialCount + 1, vm.uiState.value.favoriteDestinations.size)

        vm.deleteFavorite(vm.uiState.value.favoriteDestinations.size - 1)
        assertEquals(initialCount, vm.uiState.value.favoriteDestinations.size)
    }

    @Test
    fun vehicleSelectionAndApproval() {
        val vm = DriverViewModel()
        vm.login("0901234567", "123456")

        vm.setVehicleType(VehicleType.CAR)
        assertEquals(VehicleType.CAR, vm.uiState.value.selectedVehicleType)

        // Add a pending vehicle
        vm.addVehicle(VehicleType.BIKE, "59Z1-111.22")
        val newIndex = vm.uiState.value.currentAccount.vehicles.size - 1
        assertEquals(VehicleApprovalStatus.PENDING, vm.uiState.value.currentAccount.vehicles[newIndex].status)

        // Approve it
        vm.approveVehicle(newIndex)
        assertEquals(VehicleApprovalStatus.OK, vm.uiState.value.currentAccount.vehicles[newIndex].status)
    }

    @Test
    fun loginNormalizesInternationalPhoneAndValidatesEmptyPhone() {
        val vm = DriverViewModel()

        // Empty phone returns validation error without authenticating
        vm.login("   ", "123456")
        assertFalse(vm.uiState.value.isAuthenticated)
        assertTrue(vm.uiState.value.authError.isNotEmpty())

        // +84 international format matches registered 0901234567 account
        vm.login("+84 901 234 567", "123456")
        assertTrue(vm.uiState.value.isAuthenticated)
        assertEquals("Nguyễn Văn An", vm.uiState.value.currentAccount.name)
    }

    @Test
    fun depositAndAuthScreenResetWorkProperly() {
        val vm = DriverViewModel()
        vm.login("", "")
        assertTrue(vm.uiState.value.authError.isNotEmpty())

        vm.setAuthScreen(AuthScreenType.REGISTER)
        assertEquals(AuthScreenType.REGISTER, vm.uiState.value.authScreen)
        assertEquals("", vm.uiState.value.authError)
        assertFalse(vm.uiState.value.isAuthLoading)

        vm.login("0901234567", "123456")
        val initialBalance = vm.uiState.value.walletBalance
        vm.deposit("200000")
        assertEquals(initialBalance + 200000L, vm.uiState.value.walletBalance)
        assertTrue(vm.uiState.value.walletMessage.contains("Nạp thành công"))
    }

    @Test
    fun vietnameseZoneNameFormattingCorrectsSpellingAndCapitalization() {
        assertEquals("TP. Việt Trì", com.example.ptship.model.formatVietnameseZoneName("tp việt trì"))
        assertEquals("TX. Quế Võ", com.example.ptship.model.formatVietnameseZoneName("tx quế võ"))
        assertEquals("KCN Quế Võ", com.example.ptship.model.formatVietnameseZoneName("kcn quế võ"))
        assertEquals("Quận Hoàn Kiếm", com.example.ptship.model.formatVietnameseZoneName("q. hoàn kiếm"))
        assertEquals("Huyện Lâm Thao", com.example.ptship.model.formatVietnameseZoneName("h. lâm thao"))
    }

    @Test
    fun driverLinkedBankUpdateVerification() {
        val vm = DriverViewModel()
        vm.login("0901234567", "123456")

        // Driver updates their own bank account
        vm.updateLinkedBank(
            name = "NGUYEN VAN AN",
            number = "19033456789012",
            bank = "Techcombank"
        )

        assertEquals("Techcombank", vm.uiState.value.bankName)
        assertEquals("19033456789012", vm.uiState.value.bankNumber)
        assertEquals("NGUYEN VAN AN", vm.uiState.value.bankAccountName)
    }

    @Test
    fun pickupRadiusAndDispatchTogglesAndGpsUpdateWork() {
        val vm = DriverViewModel()
        vm.login("0901234567", "123456")

        // Radius clamped strictly within 500m..800m
        assertEquals(500, vm.uiState.value.pickupRadiusMeters)
        vm.setPickupRadius(200)
        assertEquals(500, vm.uiState.value.pickupRadiusMeters)
        vm.setPickupRadius(650)
        assertEquals(650, vm.uiState.value.pickupRadiusMeters)
        vm.setPickupRadius(1200)
        assertEquals(800, vm.uiState.value.pickupRadiusMeters)

        // Toggle auto-accept, Biker, Delivery 2h
        assertFalse(vm.uiState.value.autoAcceptEnabled)
        vm.toggleAutoAccept()
        assertTrue(vm.uiState.value.autoAcceptEnabled)

        assertTrue(vm.uiState.value.bikerEnabled)
        vm.toggleBiker()
        assertFalse(vm.uiState.value.bikerEnabled)

        assertTrue(vm.uiState.value.delivery2hEnabled)
        vm.toggleDelivery2h()
        assertFalse(vm.uiState.value.delivery2hEnabled)

        // GPS location update works even before going online
        assertFalse(vm.uiState.value.isOnline)
        vm.updateDeviceLocation(lat = 21.1861, lng = 106.0763, accuracyMeters = 10f, isRealFix = true)
        assertTrue(vm.uiState.value.hasLocationFix)
        assertEquals(21.1861, vm.uiState.value.currentLat, 0.0001)
        assertEquals(106.0763, vm.uiState.value.currentLng, 0.0001)
        assertTrue(vm.uiState.value.locationStatusText.contains("±10m"))

        // Haversine sanity check (~600m north)
        val dist = com.example.ptship.model.calculateDistanceMeters(21.1861, 106.0763, 21.1915, 106.0763)
        assertTrue("Expected distance ~600m, got $dist", dist in 550.0..650.0)

        // Demand heatmap cell bucketing
        val cellA = com.example.ptship.model.demandCellKey(21.0285, 105.8542)
        val cellB = com.example.ptship.model.demandCellKey(21.0290, 105.8548)
        assertEquals(cellA, cellB)
    }

    @Test
    fun acceptanceRate67ThresholdControlsAutoAccept() {
        val vm = DriverViewModel()
        vm.login("0901234567", "123456")

        // New driver (0 offers = 100%) can freely toggle ON/OFF
        assertEquals(100, vm.uiState.value.acceptanceRatePercent)
        assertFalse(vm.uiState.value.isAutoAcceptForced)
        vm.toggleAutoAccept()
        assertTrue(vm.uiState.value.autoAcceptEnabled)
        vm.toggleAutoAccept()
        assertFalse(vm.uiState.value.autoAcceptEnabled)

        // Drop below 67% (6 accepted / 10 offered = 60%) -> forced ON and locked
        vm.recordAcceptanceStatsForTesting(offered = 10, accepted = 6)
        assertEquals(60, vm.uiState.value.acceptanceRatePercent)
        assertTrue(vm.uiState.value.isAutoAcceptForced)
        assertTrue(vm.uiState.value.effectiveAutoAcceptEnabled)
        vm.toggleAutoAccept() // Attempt to disable should stay forced ON
        assertTrue(vm.uiState.value.effectiveAutoAcceptEnabled)
        assertTrue(vm.uiState.value.autoAcceptEnabled)

        // Reach >= 67% (7 accepted / 10 offered = 70%) -> unlocked, can toggle OFF/ON
        vm.recordAcceptanceStatsForTesting(offered = 10, accepted = 7)
        assertEquals(70, vm.uiState.value.acceptanceRatePercent)
        assertFalse(vm.uiState.value.isAutoAcceptForced)
        vm.toggleAutoAccept()
        assertFalse(vm.uiState.value.autoAcceptEnabled)
        assertFalse(vm.uiState.value.effectiveAutoAcceptEnabled)
    }
}

