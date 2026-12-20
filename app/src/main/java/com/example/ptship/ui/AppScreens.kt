package com.example.ptship.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ptship.model.*
import com.example.ui.theme.*

@Composable
fun CommonScreenHeader(
    title: String,
    onBack: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable(onClick = onBack),
            shape = CircleShape,
            color = PtSurface,
            shadowElevation = 3.dp
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(text = "←", fontSize = 19.sp, color = PtTextPrimary)
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = PtTextPrimary,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f)
        )
    }
}

// 1. Profile Screen
@Composable
fun ProfileScreen(
    state: DriverUiState,
    onBack: () -> Unit,
    onNavigate: (ScreenDestination) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PtBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .widthIn(max = 540.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Top action bar: Back, Bell, Gear
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            HeaderCircleButton(text = "←", onClick = onBack)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HeaderCircleButton(text = "🔔", onClick = { onNavigate(ScreenDestination.NOTIF) })
                HeaderCircleButton(text = "⚙️", onClick = { onNavigate(ScreenDestination.SETTINGS) })
            }
        }

        // Driver Info Card
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = PtSurface,
            border = BorderStroke(1.dp, PtBorder),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable { onNavigate(ScreenDestination.INFO) }
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = PtPrimaryBlueSoft,
                    border = BorderStroke(1.dp, PtBorder),
                    modifier = Modifier.size(64.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_ptship_logo),
                            contentDescription = "Driver Avatar",
                            modifier = Modifier.size(46.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.currentAccount.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = PtTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = state.currentAccount.phone,
                        style = MaterialTheme.typography.bodyMedium,
                        color = PtTextMuted
                    )
                }
                Text("›", fontSize = 22.sp, color = PtTextMuted)
            }
        }

        // 3 Feature Tiles
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = PtSurface,
            border = BorderStroke(1.dp, PtBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp, horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                ProfileTileItem(icon = "📊", label = "Hiệu suất hoạt động") {
                    onNavigate(ScreenDestination.PERF)
                }
                ProfileTileItem(icon = "💰", label = "Thu nhập và chi phí") {
                    onNavigate(ScreenDestination.INC)
                }
                ProfileTileItem(icon = "🕒", label = "Lịch sử chuyến") {
                    onNavigate(ScreenDestination.TRIPS)
                }
            }
        }

        // Utility Links
        Text(
            text = "Tiện ích bổ trợ",
            style = MaterialTheme.typography.titleLarge,
            color = PtTextPrimary,
            fontWeight = FontWeight.Bold
        )

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = PtSurface,
            border = BorderStroke(1.dp, PtBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                ProfileLinkRow("🚘 Phương tiện của tôi") { onNavigate(ScreenDestination.VEH) }
                HorizontalDivider(color = PtBorder)
                ProfileLinkRow("🛡️ Tra cứu thông tin bảo hiểm") { onNavigate(ScreenDestination.INSUR) }
                HorizontalDivider(color = PtBorder)
                ProfileLinkRow("🗺️ Đóng góp bản đồ") { onNavigate(ScreenDestination.MAPC) }
            }
        }

        Text(
            text = "PTship Tài xế • Phiên bản 1.0.0",
            style = MaterialTheme.typography.labelSmall,
            color = PtTextMuted,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp, bottom = 24.dp)
        )
    }
}

@Composable
private fun HeaderCircleButton(text: String, onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = PtSurface,
        shadowElevation = 3.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(text = text, fontSize = 18.sp, color = PtTextPrimary)
        }
    }
}

@Composable
private fun ProfileTileItem(icon: String, label: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(105.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(text = icon, fontSize = 24.sp)
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            fontSize = 12.sp,
            color = PtTextPrimary,
            textAlign = TextAlign.Center,
            lineHeight = 16.sp
        )
    }
}

@Composable
private fun ProfileLinkRow(label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyLarge, color = PtTextPrimary)
        Text(text = "›", fontSize = 18.sp, color = PtTextMuted)
    }
}

// 2. Driver Info Screen
@Composable
fun DriverInfoScreen(
    state: DriverUiState,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PtBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(16.dp)
    ) {
        CommonScreenHeader(title = "Thông tin tài xế", onBack = onBack)

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = PtSurface,
            border = BorderStroke(1.dp, PtBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DetailRow("Mã tài xế", state.currentAccount.id)
                HorizontalDivider(color = PtBorder)
                DetailRow("Họ tên", state.currentAccount.name)
                HorizontalDivider(color = PtBorder)
                DetailRow("Số điện thoại", state.currentAccount.phone)
                HorizontalDivider(color = PtBorder)
                val provinceName = state.activeProvinces
                    .firstOrNull { it.id == state.currentAccount.provinceId }
                    ?.name ?: state.currentAccount.provinceId
                DetailRow("Khu vực", "${state.currentAccount.zoneName} ($provinceName)")
                HorizontalDivider(color = PtBorder)
                DetailRow(
                    "Phương tiện",
                    state.currentAccount.vehicles.joinToString(" · ") { "${it.type.icon} ${it.plate}" }
                )
            }
        }
    }
}

// 3. Wallet Screen
@Composable
fun WalletScreen(
    state: DriverUiState,
    onDeposit: (String) -> Unit,
    onWithdraw: (String) -> Unit,
    onUpdateLinkedBank: (String, String, String) -> Unit,
    onToggleAutoDeposit: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var depositInput by remember { mutableStateOf("") }
    var withdrawInput by remember { mutableStateOf("") }
    var showEditBankDialog by remember { mutableStateOf(false) }
    var showQrDialog by remember { mutableStateOf(false) }
    var bankNameInput by remember { mutableStateOf(state.bankName) }
    var bankNumberInput by remember { mutableStateOf(state.bankNumber) }
    var accountNameInput by remember { mutableStateOf(state.bankAccountName) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PtBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CommonScreenHeader(title = "Ví & Tài khoản nạp rút", onBack = onBack)

        // Balance Box
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = PtSurface,
            border = BorderStroke(1.dp, PtBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("Số dư ví hiện tại", style = MaterialTheme.typography.bodyMedium, color = PtTextMuted)
                Text(
                    text = formatVnd(state.walletBalance),
                    style = MaterialTheme.typography.headlineLarge,
                    color = PtOnlineGreen,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // 1. Admin Fixed Auto-Deposit Bank Account Card (VietinBank VietQR)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = PtSurface,
            border = BorderStroke(1.5.dp, PtPrimaryBlue.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth(),
            shadowElevation = 3.dp
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("⚡", fontSize = 16.sp)
                        Text(
                            text = "Tài khoản nạp tiền (Quản trị cố định)",
                            style = MaterialTheme.typography.titleMedium,
                            color = PtTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = PtOnlineGreenSoft
                    ) {
                        Text(
                            text = "Cố định 24/7",
                            style = MaterialTheme.typography.labelSmall,
                            color = PtOnlineGreen,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // VietQR Code Thumbnail (Click to zoom)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, PtBorder),
                        modifier = Modifier
                            .size(105.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showQrDialog = true }
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.qr_vietinbank_admin),
                            contentDescription = "Mã VietQR nạp tiền quản trị",
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "VietinBank (ICB)",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = PtPrimaryBlue
                        )
                        Text(
                            text = "102871347018",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = PtTextPrimary
                        )
                        Text(
                            text = "HOANG VAN TRUONG",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = PtTextPrimary
                        )
                        Text(
                            text = "CN KCN Quế Võ - Hội Sở",
                            style = MaterialTheme.typography.labelSmall,
                            color = PtTextMuted
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        val clip = ClipData.newPlainText("STK Quản trị", "102871347018")
                        clipboard?.setPrimaryClip(clip)
                        Toast.makeText(context, "Đã sao chép STK Quản trị: 102871347018", Toast.LENGTH_SHORT).show()
                    },
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth().height(42.dp)
                ) {
                    Text("📋 Sao chép STK nạp tiền (102871347018)", fontSize = 12.sp, color = PtPrimaryBlue)
                }

                Text(
                    text = "💡 Quét mã QR hoặc chuyển khoản với nội dung: PTSHIP ${state.currentAccount.phone} để nạp tiền tự động vào ví trong 1 phút.",
                    style = MaterialTheme.typography.labelSmall,
                    color = PtTextMuted
                )
            }
        }

        // 2. Driver Customizable Bank Account Card (Tài xế tự thay đổi thông tin)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = PtPrimaryBlueSoft,
            border = BorderStroke(1.dp, PtPrimaryBlue.copy(alpha = 0.3f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "🏦 Tài khoản nhận tiền của bạn (Rút tiền)",
                        style = MaterialTheme.typography.titleMedium,
                        color = PtPrimaryBlue,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(onClick = {
                        bankNameInput = state.bankName
                        bankNumberInput = state.bankNumber
                        accountNameInput = state.bankAccountName
                        showEditBankDialog = true
                    }) {
                        Text("Thay đổi", color = PtPrimaryBlue, fontWeight = FontWeight.Bold)
                    }
                }

                Text(
                    text = "${state.bankName} • STK: ${state.bankNumber}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = PtTextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Chủ tài khoản: ${state.bankAccountName}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PtTextMuted
                )
                Text(
                    text = "✓ Bạn có thể tự thay đổi STK bất cứ lúc nào. Thông tin sẽ tự động gửi về hệ thống quản trị để giải ngân khi rút tiền.",
                    style = MaterialTheme.typography.labelSmall,
                    color = PtTextMuted
                )

                HorizontalDivider(color = PtBorder.copy(alpha = 0.5f), modifier = Modifier.padding(vertical = 4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Nạp & Rút tự động 24/7",
                            style = MaterialTheme.typography.bodyMedium,
                            color = PtTextPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Tự động trừ/cộng ví khi nhận hoặc hoàn thành đơn.",
                            style = MaterialTheme.typography.labelSmall,
                            color = PtTextMuted
                        )
                    }
                    Switch(
                        checked = state.isAutoDepositWithdrawEnabled,
                        onCheckedChange = { onToggleAutoDeposit(it) }
                    )
                }
            }
        }

        if (showQrDialog) {
            AlertDialog(
                onDismissRequest = { showQrDialog = false },
                title = { Text("Mã VietQR nạp tiền Quản trị") },
                text = {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, PtBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(320.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.qr_vietinbank_admin),
                                contentDescription = "Mã VietQR Quản trị VietinBank",
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Text("VietinBank • 102871347018", fontWeight = FontWeight.Bold, color = PtPrimaryBlue)
                        Text("Chủ TK: HOANG VAN TRUONG", color = PtTextPrimary, style = MaterialTheme.typography.bodyMedium)
                    }
                },
                confirmButton = {
                    Button(onClick = { showQrDialog = false }) {
                        Text("Đóng")
                    }
                }
            )
        }

        if (showEditBankDialog) {
            AlertDialog(
                onDismissRequest = { showEditBankDialog = false },
                title = { Text("Liên kết tài khoản ngân hàng") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = bankNameInput,
                            onValueChange = { bankNameInput = it },
                            label = { Text("Tên ngân hàng (VD: Techcombank, VCB)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = bankNumberInput,
                            onValueChange = { bankNumberInput = it.filter { c -> c.isDigit() } },
                            label = { Text("Số tài khoản") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = accountNameInput,
                            onValueChange = { accountNameInput = it.uppercase() },
                            label = { Text("Họ tên chủ tài khoản (VIET HOA)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        onUpdateLinkedBank(accountNameInput, bankNumberInput, bankNameInput)
                        showEditBankDialog = false
                    }) {
                        Text("Lưu liên kết")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showEditBankDialog = false }) {
                        Text("Hủy")
                    }
                }
            )
        }

        if (state.walletMessage.isNotEmpty()) {
            val isSuccess = state.walletMessage.contains("thành công", ignoreCase = true)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isSuccess) PtOnlineGreenSoft else PtErrorRedSoft,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = state.walletMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isSuccess) PtOnlineGreen else PtErrorRed,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        // Deposit Box (Nạp tiền)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = PtSurface,
            border = BorderStroke(1.dp, PtBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Nạp tiền vào ví", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = depositInput,
                    onValueChange = { depositInput = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Số tiền nạp (đ)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_deposit_amount"),
                    shape = RoundedCornerShape(10.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("100000" to "100k", "200000" to "200k", "500000" to "500k", "1000000" to "1tr").forEach { (amt, label) ->
                        OutlinedButton(
                            onClick = { depositInput = amt },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().heightIn(min = 48.dp)
                        ) {
                            Text(label, fontSize = 12.sp, color = PtPrimaryBlue)
                        }
                    }
                }

                Button(
                    onClick = {
                        onDeposit(depositInput)
                        depositInput = ""
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_deposit"),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PtOnlineGreen)
                ) {
                    Text("Nạp tiền", color = Color.White)
                }
            }
        }

        // Withdraw Box
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = PtSurface,
            border = BorderStroke(1.dp, PtBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Rút tiền về tài khoản", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = withdrawInput,
                    onValueChange = { withdrawInput = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Số tiền rút (đ)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_withdraw_amount"),
                    shape = RoundedCornerShape(10.dp)
                )

                Button(
                    onClick = {
                        onWithdraw(withdrawInput)
                        withdrawInput = ""
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_withdraw"),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PtPrimaryBlue)
                ) {
                    Text("Rút tiền", color = Color.White)
                }
            }
        }

        // Transaction History Box
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = PtSurface,
            border = BorderStroke(1.dp, PtBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Lịch sử giao dịch", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

                if (state.walletHistory.isEmpty()) {
                    Text("Chưa có giao dịch.", style = MaterialTheme.typography.bodyMedium, color = PtTextMuted)
                } else {
                    state.walletHistory.forEach { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, style = MaterialTheme.typography.bodyMedium, color = PtTextPrimary)
                                Text(item.time, style = MaterialTheme.typography.labelSmall, color = PtTextMuted)
                            }
                            Text(
                                text = (if (item.amount < 0) "−" else "+") + formatVnd(Math.abs(item.amount)),
                                style = MaterialTheme.typography.titleMedium,
                                color = if (item.amount < 0) PtErrorRed else PtOnlineGreen,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        HorizontalDivider(color = PtBorder)
                    }
                }
            }
        }
    }
}

// 4. Notifications Screen
@Composable
fun NotificationsScreen(
    state: DriverUiState,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PtBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(16.dp)
    ) {
        CommonScreenHeader(title = "Thông báo", onBack = onBack)

        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(state.notifications) { item ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = PtSurface,
                    border = BorderStroke(1.dp, PtBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(item.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(item.message, style = MaterialTheme.typography.bodyMedium, color = PtTextMuted)
                    }
                }
            }
        }
    }
}

// 5. Create Manual Ride Screen
@Composable
fun CreateRideScreen(
    state: DriverUiState,
    onCreateRide: (String, String, String) -> Unit,
    onBack: () -> Unit
) {
    var pickup by remember { mutableStateOf("") }
    var dropoff by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PtBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(16.dp)
    ) {
        CommonScreenHeader(title = "Tạo cuốc", onBack = onBack)

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = PtSurface,
            border = BorderStroke(1.dp, PtBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = pickup,
                    onValueChange = { pickup = it },
                    label = { Text("Điểm đón") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                )

                OutlinedTextField(
                    value = dropoff,
                    onValueChange = { dropoff = it },
                    label = { Text("Điểm đến") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                )

                OutlinedTextField(
                    value = price,
                    onValueChange = { price = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Giá cuốc (đ)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                )

                if (state.walletMessage.isNotEmpty()) {
                    Text(
                        text = state.walletMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = PtErrorRed
                    )
                }

                Button(
                    onClick = { onCreateRide(pickup, dropoff, price) },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PtOnlineGreen)
                ) {
                    Text("Bắt đầu cuốc", color = Color.White)
                }

                Text(
                    text = "Dùng cho khách đón trực tiếp. Chiết khấu vẫn tính khi hoàn thành.",
                    style = MaterialTheme.typography.labelSmall,
                    color = PtTextMuted
                )
            }
        }
    }
}

// 6. Favorite Destinations Screen
@Composable
fun FavoriteDestinationsScreen(
    state: DriverUiState,
    onAddFavorite: (String) -> Unit,
    onDeleteFavorite: (Int) -> Unit,
    onBack: () -> Unit
) {
    var newDestInput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PtBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CommonScreenHeader(title = "Điểm đến yêu thích", onBack = onBack)

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = PtSurface,
            border = BorderStroke(1.dp, PtBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.favoriteDestinations.isEmpty()) {
                    Text("Chưa có điểm nào.", style = MaterialTheme.typography.bodyMedium, color = PtTextMuted)
                } else {
                    state.favoriteDestinations.forEachIndexed { index, dest ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("💙 $dest", style = MaterialTheme.typography.bodyLarge, color = PtTextPrimary, modifier = Modifier.weight(1f))
                            Button(
                                onClick = { onDeleteFavorite(index) },
                                colors = ButtonDefaults.buttonColors(containerColor = PtErrorRed),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text("Xóa", color = Color.White, fontSize = 12.sp)
                            }
                        }
                        if (index < state.favoriteDestinations.size - 1) {
                            HorizontalDivider(color = PtBorder)
                        }
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = PtSurface,
            border = BorderStroke(1.dp, PtBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = newDestInput,
                    onValueChange = { newDestInput = it },
                    label = { Text("Thêm điểm đến") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                )

                Button(
                    onClick = {
                        if (newDestInput.isNotBlank()) {
                            onAddFavorite(newDestInput)
                            newDestInput = ""
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PtPrimaryBlue)
                ) {
                    Text("Thêm", color = Color.White)
                }
            }
        }
    }
}

// 7. Trip History Screen
@Composable
fun TripHistoryScreen(
    state: DriverUiState,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PtBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(16.dp)
    ) {
        CommonScreenHeader(title = "Lịch sử chuyến", onBack = onBack)

        if (state.tripHistory.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = PtSurface,
                border = BorderStroke(1.dp, PtBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Chưa có chuyến nào.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PtTextMuted,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(state.tripHistory) { trip ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = PtSurface,
                        border = BorderStroke(1.dp, PtBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(trip.time, style = MaterialTheme.typography.labelSmall, color = PtTextMuted)
                            Text(
                                text = "${trip.a} → ${trip.b}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = PtTextPrimary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(formatVnd(trip.amt), style = MaterialTheme.typography.bodyLarge, color = PtTextMuted)
                                Text(
                                    "Nhận ${formatVnd(trip.net)}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = PtOnlineGreen,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// 8. Settings Screen
@Composable
fun SettingsScreen(
    state: DriverUiState,
    onToggleSound: () -> Unit,
    onSelectVehicleType: (VehicleType) -> Unit,
    onSetPickupRadius: (Int) -> Unit,
    onToggleAutoAccept: () -> Unit,
    onToggleBiker: () -> Unit,
    onToggleDelivery2h: () -> Unit,
    onLogout: () -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PtBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        CommonScreenHeader(title = "Cài đặt", onBack = onBack)

        // Dispatch preferences card
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = PtSurface,
            border = BorderStroke(1.dp, PtBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Nhận chuyến & Dịch vụ",
                    style = MaterialTheme.typography.titleMedium,
                    color = PtPrimaryBlue,
                    fontWeight = FontWeight.Bold
                )

                // Vehicle Type Selector (Xe máy / Ô tô)
                val approvedTypes = state.approvedVehicles.map { it.type }.distinct()
                if (approvedTypes.isNotEmpty()) {
                    Text("Phương tiện hoạt động", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (vt in approvedTypes) {
                            val selected = state.selectedVehicleType == vt
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) PtPrimaryBlue else PtBackground,
                                border = BorderStroke(1.dp, if (selected) PtPrimaryBlue else PtBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = !state.isOnline) { onSelectVehicleType(vt) }
                                    .testTag("setting_vehicle_${vt.code}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(vertical = 10.dp)
                                ) {
                                    Text(
                                        text = "${vt.icon} ${vt.labelVi}",
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (selected) Color.White else PtTextPrimary
                                    )
                                }
                            }
                        }
                    }
                    if (state.isOnline) {
                        Text(
                            text = "Tắt nhận chuyến trước khi đổi loại phương tiện.",
                            style = MaterialTheme.typography.labelSmall,
                            color = PtTextMuted
                        )
                    }
                    HorizontalDivider(color = PtBorder)
                }

                // 500m - 800m Pickup Radius Slider
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Khoảng cách nhận chuyến", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = "${state.pickupRadiusMeters}m",
                        style = MaterialTheme.typography.titleMedium,
                        color = PtPrimaryBlue,
                        fontWeight = FontWeight.Bold
                    )
                }
                Slider(
                    value = state.pickupRadiusMeters.toFloat(),
                    onValueChange = { onSetPickupRadius((it / 50f).toInt() * 50) },
                    valueRange = 500f..800f,
                    steps = 5,
                    modifier = Modifier.fillMaxWidth().testTag("slider_pickup_radius")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (preset in listOf(500, 650, 800)) {
                        val selected = state.pickupRadiusMeters == preset
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) PtPrimaryBlue else PtBackground,
                            border = BorderStroke(1.dp, if (selected) PtPrimaryBlue else PtBorder),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSetPickupRadius(preset) }
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(vertical = 8.dp)
                            ) {
                                Text(
                                    text = "${preset}m",
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) Color.White else PtTextPrimary
                                )
                            }
                        }
                    }
                }
                Text(
                    text = "Chỉ nhận chuyến trong bán kính 500m – 800m tính từ vị trí bạn đang đứng.",
                    style = MaterialTheme.typography.labelSmall,
                    color = PtTextMuted
                )

                HorizontalDivider(color = PtBorder)

                val rate = state.acceptanceRatePercent
                val forced = state.isAutoAcceptForced
                val rateColor = if (forced) PtErrorRed else PtOnlineGreen
                val autoAcceptSubtitle = if (forced) {
                    "Tỷ lệ nhận chuyến $rate% (dưới 67%) — bắt buộc tự động nhận đơn cho đến khi đạt từ 67% trở lên."
                } else {
                    "Tỷ lệ nhận chuyến $rate% (≥ 67%) — bạn có thể tự bật/tắt chế độ nhận đơn."
                }
                SettingSwitchRow(
                    title = if (forced) "⚡ Tự động nhận chuyến (Bắt buộc)" else "⚡ Tự động nhận chuyến",
                    subtitle = autoAcceptSubtitle,
                    checked = state.effectiveAutoAcceptEnabled,
                    enabled = !forced,
                    onCheckedChange = { onToggleAutoAccept() },
                    badgeText = "$rate%",
                    badgeColor = rateColor,
                    testTag = "switch_auto_accept"
                )

                HorizontalDivider(color = PtBorder)

                SettingSwitchRow(
                    title = "🛵 Dịch vụ Biker",
                    subtitle = "Nhận chuyến xe máy chở khách",
                    checked = state.bikerEnabled,
                    onCheckedChange = { onToggleBiker() },
                    testTag = "switch_biker"
                )

                HorizontalDivider(color = PtBorder)

                SettingSwitchRow(
                    title = "📦 Chuyển hàng 2h",
                    subtitle = "Nhận đơn giao hàng nhanh trong 2 giờ",
                    checked = state.delivery2hEnabled,
                    onCheckedChange = { onToggleDelivery2h() },
                    testTag = "switch_delivery_2h"
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = PtSurface,
            border = BorderStroke(1.dp, PtBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clickable(onClick = onToggleSound)
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Âm thanh thông báo", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        if (state.soundEnabled) "Bật" else "Tắt",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                HorizontalDivider(color = PtBorder)

                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Tỷ lệ chiết khấu", style = MaterialTheme.typography.bodyLarge)
                    Text("${state.commissionRate}%", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
        }

        Button(
            onClick = onLogout,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = PtErrorRed)
        ) {
            Text("Đăng xuất", color = Color.White)
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
    enabled: Boolean = true,
    badgeText: String? = null,
    badgeColor: Color = PtOnlineGreen
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                if (badgeText != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = badgeColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeColor,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = PtTextMuted)
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

// 9. Performance Screen
@Composable
fun PerformanceScreen(
    state: DriverUiState,
    onBack: () -> Unit
) {
    val acceptRate = if (state.offeredTripCount > 0) {
        Math.round((state.acceptedTripCount.toDouble() / state.offeredTripCount) * 100).toInt()
    } else 0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PtBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(16.dp)
    ) {
        CommonScreenHeader(title = "Hiệu suất hoạt động", onBack = onBack)

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = PtSurface,
            border = BorderStroke(1.dp, PtBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DetailRow("Đơn được đề xuất", "${state.offeredTripCount}")
                HorizontalDivider(color = PtBorder)
                DetailRow("Đơn đã nhận", "${state.acceptedTripCount}")
                HorizontalDivider(color = PtBorder)
                DetailRow("Tỷ lệ nhận", "$acceptRate%")
                HorizontalDivider(color = PtBorder)
                DetailRow("Chuyến hoàn thành", "${state.tripHistory.size}")
            }
        }
    }
}

// 10. Income & Expenses Screen
@Composable
fun IncomeAndExpensesScreen(
    state: DriverUiState,
    onBack: () -> Unit
) {
    val totalGrossRevenue = state.todayIncome + state.totalCommissionPaid

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PtBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(16.dp)
    ) {
        CommonScreenHeader(title = "Thu nhập và chi phí", onBack = onBack)

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = PtSurface,
            border = BorderStroke(1.dp, PtBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DetailRow("Tổng thu nhập thực nhận", formatVnd(state.todayIncome), PtOnlineGreen)
                HorizontalDivider(color = PtBorder)
                DetailRow("Chiết khấu đã nộp", formatVnd(state.totalCommissionPaid), PtErrorRed)
                HorizontalDivider(color = PtBorder)
                DetailRow("Tổng doanh thu chuyến", formatVnd(totalGrossRevenue))
                HorizontalDivider(color = PtBorder)
                DetailRow("Số dư ví", formatVnd(state.walletBalance))
            }
        }
    }
}

// 11. Vehicle Management Screen
@Composable
fun VehiclesScreen(
    state: DriverUiState,
    onApproveVehicle: (Int) -> Unit,
    onAddVehicle: (VehicleType, String) -> Unit,
    onBack: () -> Unit
) {
    val registeredTypes = state.currentAccount.vehicles.map { it.type }
    val missingType = listOf(VehicleType.BIKE, VehicleType.CAR).firstOrNull { it !in registeredTypes }
    var plateInput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PtBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CommonScreenHeader(title = "Phương tiện của tôi", onBack = onBack)

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = PtSurface,
            border = BorderStroke(1.dp, PtBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                state.currentAccount.vehicles.forEachIndexed { index, veh ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("${veh.type.icon} ${veh.type.labelVi}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(veh.plate, style = MaterialTheme.typography.bodyMedium, color = PtTextMuted)
                        }
                        if (veh.status == VehicleApprovalStatus.OK) {
                            Text("Đã duyệt", color = PtOnlineGreen, fontWeight = FontWeight.Bold)
                        } else {
                            Text("Chờ quản trị duyệt", color = PtWarningAmber, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (index < state.currentAccount.vehicles.size - 1) {
                        HorizontalDivider(color = PtBorder)
                    }
                }
            }
        }

        if (missingType != null) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = PtSurface,
                border = BorderStroke(1.dp, PtBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Đăng ký thêm ${missingType.icon} ${missingType.labelVi}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    OutlinedTextField(
                        value = plateInput,
                        onValueChange = { plateInput = it },
                        label = { Text("Biển số xe") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    )

                    Button(
                        onClick = {
                            onAddVehicle(missingType, plateInput)
                            plateInput = ""
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_add_vehicle"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PtPrimaryBlue)
                    ) {
                        Text("Gửi yêu cầu cho quản trị viên", color = Color.White)
                    }

                    if (state.walletMessage.isNotEmpty()) {
                        val isOk = state.walletMessage.contains("Đã gửi", ignoreCase = true)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isOk) PtOnlineGreenSoft else PtErrorRedSoft,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = state.walletMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isOk) PtOnlineGreen else PtErrorRed,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Text(
                        "Xe mới cần quản trị viên phê duyệt trước khi nhận đơn.",
                        style = MaterialTheme.typography.labelSmall,
                        color = PtTextMuted
                    )
                }
            }
        } else {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = PtSurface,
                border = BorderStroke(1.dp, PtBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "Bạn đã đăng ký cả xe máy và ô tô.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PtTextMuted,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }
    }
}

// 12. Insurance Lookup Screen
@Composable
fun InsuranceScreen(onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PtBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(16.dp)
    ) {
        CommonScreenHeader(title = "Tra cứu bảo hiểm", onBack = onBack)

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = PtSurface,
            border = BorderStroke(1.dp, PtBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                "Thông tin bảo hiểm đối tác tài xế được đồng bộ trực tiếp từ hệ thống quản trị PTship.",
                style = MaterialTheme.typography.bodyMedium,
                color = PtTextMuted,
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}

// 13. Map Contribution Screen
@Composable
fun MapContributionScreen(
    state: DriverUiState,
    onSubmit: (String) -> Unit,
    onBack: () -> Unit
) {
    var textInput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PtBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(16.dp)
    ) {
        CommonScreenHeader(title = "Đóng góp bản đồ", onBack = onBack)

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = PtSurface,
            border = BorderStroke(1.dp, PtBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = textInput,
                    onValueChange = { textInput = it },
                    label = { Text("Địa chỉ hoặc lỗi bản đồ cần báo") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                )

                Button(
                    onClick = {
                        onSubmit(textInput)
                        textInput = ""
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PtPrimaryBlue)
                ) {
                    Text("Gửi", color = Color.White)
                }

                if (state.walletMessage.isNotEmpty()) {
                    Text(
                        text = state.walletMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = PtOnlineGreen
                    )
                }
            }
        }
    }
}

// 14. SOS Screen
@Composable
fun SosScreen(onBack: () -> Unit) {
    val context = LocalContext.current

    fun dialEmergency(number: String) {
        try {
            val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number"))
            context.startActivity(dialIntent)
        } catch (_: Exception) {
            Toast.makeText(context, "Không tìm thấy ứng dụng gọi điện cho số $number", Toast.LENGTH_SHORT).show()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PtBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        CommonScreenHeader(title = "Khẩn cấp", onBack = onBack)

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = PtSurface,
            border = BorderStroke(1.dp, PtBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = { dialEmergency("113") },
                    modifier = Modifier.fillMaxWidth().height(52.dp).testTag("btn_call_113"),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PtErrorRed)
                ) {
                    Text("Gọi 113 (Công an)", color = Color.White, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = { dialEmergency("115") },
                    modifier = Modifier.fillMaxWidth().height(52.dp).testTag("btn_call_115"),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PtErrorRed)
                ) {
                    Text("Gọi 115 (Cấp cứu)", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String, valueColor: Color = PtTextPrimary) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = PtTextMuted)
        Text(text = value, style = MaterialTheme.typography.titleMedium, color = valueColor, fontWeight = FontWeight.Bold)
    }
}
