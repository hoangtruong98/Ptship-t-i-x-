package com.example.ptship.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ptship.model.AuthScreenType
import com.example.ptship.model.DriverUiState
import com.example.ptship.model.SampleData
import com.example.ui.theme.*
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import android.content.pm.PackageManager
import android.Manifest

@Composable
fun AuthRootScreen(
    state: DriverUiState,
    onLogin: (String, String) -> Unit,
    onRegister: (String, String, String, Boolean, String, Boolean, String, Boolean, Boolean, Boolean, Boolean, String, String) -> Unit,
    onCheckApproval: () -> Unit,
    onSwitchAuthScreen: (AuthScreenType) -> Unit,
    onQuickTestMode: () -> Unit = {}
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    colors = listOf(Color.White, Color.White, PtPrimaryBlueSoft.copy(alpha = 0.72f))
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 480.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp)
                .align(Alignment.TopCenter),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // App Logo & Brand Header (blends seamlessly on pure white matching ic_ptship_logo.png)
            Surface(
                modifier = Modifier
                    .size(96.dp)
                    .clip(CircleShape),
                shape = CircleShape,
                color = Color.White,
                shadowElevation = 6.dp,
                border = BorderStroke(
                    2.5.dp,
                    androidx.compose.ui.graphics.Brush.linearGradient(
                        colors = listOf(PtPrimaryBlue, PtLogoOrange, PtLogoAmber)
                    )
                )
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(6.dp)) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_ptship_logo),
                        contentDescription = "Logo PTship",
                        contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "PT",
                        style = MaterialTheme.typography.headlineLarge,
                        color = PtPrimaryBlue,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "ship",
                        style = MaterialTheme.typography.headlineLarge,
                        color = PtLogoOrange,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = " Tài xế",
                        style = MaterialTheme.typography.headlineLarge,
                        color = PtTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "Nền tảng đối tác vận chuyển chuyên nghiệp",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PtTextMuted
                )
            }

            key(state.authScreen) {
                when (state.authScreen) {
                    AuthScreenType.LOGIN -> {
                        LoginCard(
                            state = state,
                            onLogin = onLogin,
                            onGoToRegister = { onSwitchAuthScreen(AuthScreenType.REGISTER) },
                            onQuickTestMode = onQuickTestMode
                        )
                    }
                    AuthScreenType.REGISTER -> {
                        RegisterCard(
                            state = state,
                            onRegister = onRegister,
                            onGoToLogin = { onSwitchAuthScreen(AuthScreenType.LOGIN) }
                        )
                    }
                    AuthScreenType.WAIT_APPROVAL -> {
                        WaitApprovalCard(
                            state = state,
                            onGoToLogin = { onSwitchAuthScreen(AuthScreenType.LOGIN) },
                            onCheckApproval = onCheckApproval
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LoginCard(
    state: DriverUiState,
    onLogin: (String, String) -> Unit,
    onGoToRegister: () -> Unit,
    onQuickTestMode: () -> Unit
) {
    var phone by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = PtSurface,
        border = BorderStroke(1.dp, PtBorder),
        shadowElevation = 3.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Đăng nhập tài xế",
                style = MaterialTheme.typography.titleLarge,
                color = PtTextPrimary,
                fontWeight = FontWeight.Bold
            )

            if (state.authInfo.isNotEmpty()) {
                Surface(
                    color = PtOnlineGreenSoft,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = state.authInfo,
                        style = MaterialTheme.typography.bodyMedium,
                        color = PtOnlineGreen,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (state.authError.isNotEmpty()) {
                Surface(
                    color = PtErrorRedSoft,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = state.authError,
                        style = MaterialTheme.typography.bodyMedium,
                        color = PtErrorRed,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it.filter { ch -> ch.isDigit() }.take(11) },
                label = { Text("Số điện thoại") },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Phone,
                    imeAction = ImeAction.Next
                ),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("input_login_phone"),
                shape = RoundedCornerShape(12.dp)
            )

            OutlinedTextField(
                value = password,
                onValueChange = { password = it.trim() },
                label = { Text("Mật khẩu") },
                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(
                        onClick = { passwordVisible = !passwordVisible },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Text(if (passwordVisible) "🙈" else "👁", fontSize = 16.sp)
                    }
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        if (!state.isAuthLoading) onLogin(phone, password)
                    }
                ),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("input_login_password"),
                shape = RoundedCornerShape(12.dp)
            )

            Button(
                onClick = { onLogin(phone, password) },
                enabled = !state.isAuthLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("btn_login"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PtPrimaryBlue)
            ) {
                if (state.isAuthLoading) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(22.dp)
                    )
                } else {
                    Text(
                        text = "Đăng nhập",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                }
            }

            OutlinedButton(
                onClick = onGoToRegister,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("btn_go_to_register"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, PtBorder)
            ) {
                Text(
                    text = "Đăng ký tài khoản tài xế",
                    style = MaterialTheme.typography.labelLarge,
                    color = PtTextPrimary
                )
            }

            OutlinedButton(
                onClick = onQuickTestMode,
                enabled = !state.isAuthLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("btn_quick_test_mode"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.2.dp, PtLogoOrange),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = Color(0xFFFFF4EE),
                    contentColor = PtLogoOrangeDeep
                )
            ) {
                Text(
                    text = "Vào dùng thử nhanh (Closed Test)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = PtLogoOrangeDeep
                )
            }

            Text(
                text = "Dùng thử không cần đăng ký, không ghi dữ liệu thật lên máy chủ",
                style = MaterialTheme.typography.labelSmall,
                color = PtTextMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun RegisterCard(
    state: DriverUiState,
    onRegister: (String, String, String, Boolean, String, Boolean, String, Boolean, Boolean, Boolean, Boolean, String, String) -> Unit,
    onGoToLogin: () -> Unit
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    val initialProvId = state.activeProvinces.firstOrNull()?.id ?: "hanoi"
    var selectedProvinceId by remember { mutableStateOf(initialProvId) }
    var zoneName by remember { mutableStateOf(SampleData.standardZonesByProvince[initialProvId]?.firstOrNull() ?: "Quận Hoàn Kiếm") }
    var provinceDropdownExpanded by remember { mutableStateOf(false) }
    var checkBike by remember { mutableStateOf(true) }
    var bikePlate by remember { mutableStateOf("") }
    var checkCar by remember { mutableStateOf(false) }
    var carPlate by remember { mutableStateOf("") }
    var cccdFront by remember { mutableStateOf(false) }
    var cccdBack by remember { mutableStateOf(false) }
    var licenseFront by remember { mutableStateOf(false) }
    var licenseBack by remember { mutableStateOf(false) }

    var activeCaptureTarget by remember { mutableStateOf<Int?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        if (bitmap != null) {
            when (activeCaptureTarget) {
                1 -> cccdFront = true
                2 -> cccdBack = true
                3 -> licenseFront = true
                4 -> licenseBack = true
            }
        }
        activeCaptureTarget = null
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted: Boolean ->
        if (granted) {
            cameraLauncher.launch(null)
        } else {
            android.widget.Toast.makeText(context, "Cần cấp quyền Camera để chụp ảnh giấy tờ.", android.widget.Toast.LENGTH_SHORT).show()
            activeCaptureTarget = null
        }
    }

    fun launchCameraFor(target: Int) {
        activeCaptureTarget = target
        val perm = Manifest.permission.CAMERA
        if (ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED) {
            cameraLauncher.launch(null)
        } else {
            cameraPermissionLauncher.launch(perm)
        }
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = PtSurface,
        border = BorderStroke(1.dp, PtBorder),
        shadowElevation = 3.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Đăng ký tài xế",
                style = MaterialTheme.typography.titleLarge,
                color = PtTextPrimary,
                fontWeight = FontWeight.Bold
            )

            if (state.authError.isNotEmpty()) {
                Surface(
                    color = PtErrorRedSoft,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = state.authError,
                        style = MaterialTheme.typography.bodyMedium,
                        color = PtErrorRed,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Họ và tên") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )

            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it.filter { ch -> ch.isDigit() }.take(11) },
                label = { Text("Số điện thoại (10 số)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )

            OutlinedTextField(
                value = password,
                onValueChange = { password = it.trim() },
                label = { Text("Mật khẩu (tối thiểu 6 ký tự)") },
                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(
                        onClick = { passwordVisible = !passwordVisible },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Text(if (passwordVisible) "🙈" else "👁", fontSize = 16.sp)
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )

            // Province selector
            val selectedProvinceName = state.activeProvinces.firstOrNull { it.id == selectedProvinceId }?.name ?: selectedProvinceId
            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { provinceDropdownExpanded = true },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, PtBorder)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Tỉnh/Thành hoạt động: $selectedProvinceName", color = PtTextPrimary)
                        Text("▼", color = PtTextMuted, fontSize = 12.sp)
                    }
                }
                DropdownMenu(
                    expanded = provinceDropdownExpanded,
                    onDismissRequest = { provinceDropdownExpanded = false }
                ) {
                    state.activeProvinces.forEach { prov ->
                        DropdownMenuItem(
                            text = { Text(prov.name) },
                            onClick = {
                                selectedProvinceId = prov.id
                                provinceDropdownExpanded = false
                                zoneName = SampleData.standardZonesByProvince[prov.id]?.firstOrNull() ?: ""
                            }
                        )
                    }
                }
            }

            val suggestedZones = remember(selectedProvinceId) {
                SampleData.standardZonesByProvince[selectedProvinceId]
                    ?: listOf("Khu vực trung tâm", "Khu công nghiệp", "Bến xe")
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = zoneName,
                    onValueChange = { zoneName = it },
                    label = { Text("Khu vực hoạt động (Quận / Huyện / Thị xã)") },
                    placeholder = { Text("VD: TP. Việt Trì, TX. Quế Võ, Quận Hoàn Kiếm...") },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        keyboardType = KeyboardType.Text,
                        imeAction = ImeAction.Next
                    ),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_zone_name"),
                    shape = RoundedCornerShape(12.dp)
                )

                Text(
                    text = "Gợi ý chuẩn chính tả cho ${state.activeProvinces.firstOrNull { it.id == selectedProvinceId }?.name ?: ""}:",
                    style = MaterialTheme.typography.labelSmall,
                    color = PtTextMuted
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (suggestion in suggestedZones) {
                        val isSelected = zoneName.equals(suggestion, ignoreCase = true)
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (isSelected) PtPrimaryBlue else PtSurface,
                            border = BorderStroke(1.dp, if (isSelected) PtPrimaryBlue else PtBorder),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { zoneName = suggestion }
                        ) {
                            Text(
                                text = suggestion,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) Color.White else PtTextPrimary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            Text(
                text = "Loại xe đăng ký (có thể chọn cả hai):",
                style = MaterialTheme.typography.titleMedium,
                color = PtTextPrimary
            )

            // Bike Option
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Checkbox(
                    checked = checkBike,
                    onCheckedChange = { checkBike = it }
                )
                Text(text = "🛵 Xe máy", style = MaterialTheme.typography.bodyMedium)
            }
            if (checkBike) {
                OutlinedTextField(
                    value = bikePlate,
                    onValueChange = { bikePlate = it },
                    label = { Text("Biển số xe máy (VD: 59X1-123.45)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
            }

            // Car Option
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Checkbox(
                    checked = checkCar,
                    onCheckedChange = { checkCar = it }
                )
                Text(text = "🚗 Ô tô", style = MaterialTheme.typography.bodyMedium)
            }
            if (checkCar) {
                OutlinedTextField(
                    value = carPlate,
                    onValueChange = { carPlate = it },
                    label = { Text("Biển số ô tô (VD: 51A-678.90)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
            }

            val capturedCount = listOf(cccdFront, cccdBack, licenseFront, licenseBack).count { it }
            Text(
                text = "Chụp ảnh giấy tờ (CCCD & Bằng lái) • Đã chọn $capturedCount/4:",
                style = MaterialTheme.typography.titleMedium,
                color = PtTextPrimary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { launchCameraFor(1) },
                    modifier = Modifier.weight(1f).height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = if (cccdFront) PtOnlineGreen else PtPrimaryBlue),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(if (cccdFront) "✓ CCCD Trước" else "📷 CCCD Trước", fontSize = 11.sp, color = Color.White)
                }
                Button(
                    onClick = { launchCameraFor(2) },
                    modifier = Modifier.weight(1f).height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = if (cccdBack) PtOnlineGreen else PtPrimaryBlue),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(if (cccdBack) "✓ CCCD Sau" else "📷 CCCD Sau", fontSize = 11.sp, color = Color.White)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { launchCameraFor(3) },
                    modifier = Modifier.weight(1f).height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = if (licenseFront) PtOnlineGreen else PtPrimaryBlue),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(if (licenseFront) "✓ GPLX Trước" else "📷 GPLX Trước", fontSize = 11.sp, color = Color.White)
                }
                Button(
                    onClick = { launchCameraFor(4) },
                    modifier = Modifier.weight(1f).height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = if (licenseBack) PtOnlineGreen else PtPrimaryBlue),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(if (licenseBack) "✓ GPLX Sau" else "📷 GPLX Sau", fontSize = 11.sp, color = Color.White)
                }
            }

            if (state.authError.isNotEmpty()) {
                Surface(
                    color = PtErrorRedSoft,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = state.authError,
                        style = MaterialTheme.typography.bodyMedium,
                        color = PtErrorRed,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Button(
                onClick = {
                    onRegister(
                        name,
                        phone,
                        password,
                        checkBike,
                        bikePlate,
                        checkCar,
                        carPlate,
                        cccdFront,
                        cccdBack,
                        licenseFront,
                        licenseBack,
                        selectedProvinceId,
                        zoneName
                    )
                },
                enabled = !state.isAuthLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("btn_submit_register"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PtPrimaryBlue)
            ) {
                if (state.isAuthLoading) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(22.dp)
                    )
                } else {
                    Text(
                        text = "Gửi đăng ký",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                }
            }

            OutlinedButton(
                onClick = onGoToLogin,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, PtBorder)
            ) {
                Text(
                    text = "Đã có tài khoản? Đăng nhập",
                    style = MaterialTheme.typography.labelLarge,
                    color = PtTextPrimary
                )
            }

            Text(
                text = "Hồ sơ sẽ gửi tới quản trị viên để phê duyệt trước khi bạn nhận đơn.",
                style = MaterialTheme.typography.labelSmall,
                color = PtTextMuted
            )
        }
    }
}

@Composable
private fun WaitApprovalCard(
    state: DriverUiState,
    onGoToLogin: () -> Unit,
    onCheckApproval: () -> Unit
) {
    val pending = state.pendingRegisteredAccount

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = PtSurface,
        border = BorderStroke(1.dp, PtBorder),
        shadowElevation = 3.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Đã gửi hồ sơ đăng ký",
                style = MaterialTheme.typography.titleLarge,
                color = PtTextPrimary,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = "Hồ sơ đã được đẩy lên hệ thống quản trị khu vực. Trạng thái sẽ tự động cập nhật ngay khi quản trị viên phê duyệt.",
                style = MaterialTheme.typography.bodyMedium,
                color = PtTextMuted
            )

            if (state.authInfo.isNotEmpty()) {
                Surface(
                    color = PtPrimaryBlueSoft,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = state.authInfo,
                        style = MaterialTheme.typography.bodyMedium,
                        color = PtPrimaryBlue,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            if (state.authError.isNotEmpty()) {
                Surface(
                    color = PtErrorRedSoft,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = state.authError,
                        style = MaterialTheme.typography.bodyMedium,
                        color = PtErrorRed,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            HorizontalDivider(color = PtBorder)

            if (pending != null) {
                InfoRow("Họ tên", pending.name)
                InfoRow("Số điện thoại", pending.phone)
                InfoRow("Khu vực", "${pending.zoneName} (${pending.provinceId})")
                InfoRow(
                    "Phương tiện",
                    pending.vehicles.joinToString(" • ") { "${it.type.icon} ${it.plate}" }
                )
                InfoRow("Trạng thái", "Chờ phê duyệt", valueColor = PtWarningAmber)
            }

            Button(
                onClick = onCheckApproval,
                enabled = !state.isAuthLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("btn_check_approval"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PtPrimaryBlue)
            ) {
                if (state.isAuthLoading) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                } else {
                    Text(
                        text = "Kiểm tra trạng thái phê duyệt",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                }
            }

            OutlinedButton(
                onClick = onGoToLogin,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, PtBorder)
            ) {
                Text(
                    text = "Về đăng nhập",
                    style = MaterialTheme.typography.labelLarge,
                    color = PtTextPrimary
                )
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String, valueColor: Color = PtTextPrimary) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = PtTextMuted)
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = valueColor,
            fontWeight = FontWeight.SemiBold
        )
    }
}
