package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.Kuitansi
import com.example.model.KuitansiThemeStyle
import com.example.ui.components.KuitansiPreviewCard
import com.example.ui.components.SignaturePadDialog
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.viewmodel.EditorDraftState
import com.example.ui.viewmodel.KuitansiViewModel
import com.example.util.KuitansiPdfGenerator
import com.example.util.SavedPdfResult
import com.example.util.TerbilangFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    draft: EditorDraftState,
    currentUserId: String,
    viewModel: KuitansiViewModel,
    onSharePdf: (Kuitansi) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var showDatePicker by remember { mutableStateOf(false) }
    var showSignaturePad by remember { mutableStateOf(false) }
    var showPreviewSection by remember { mutableStateOf(true) }
    var showIssuerExtras by remember { mutableStateOf(false) }

    val previewReceipt = remember(draft, currentUserId) {
        draft.toKuitansi(currentUserId)
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (draft.editingReceiptId == null) {
                            "Buat Kuitansi Baru"
                        } else {
                            "Edit Kuitansi"
                        }
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Kembali"
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { KuitansiPdfGenerator.printReceipt(context, previewReceipt) }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Print,
                            contentDescription = "Cetak kuitansi"
                        )
                    }
                    IconButton(
                        onClick = { viewModel.saveDraftOnly() },
                        enabled = !draft.isSaving && !draft.isExporting
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Save,
                            contentDescription = "Simpan ke riwayat"
                        )
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                tonalElevation = 6.dp,
                shadowElevation = 8.dp,
                color = MaterialTheme.colorScheme.surface
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { onSharePdf(previewReceipt) },
                        enabled = !draft.isExporting && draft.amountValue > 0L && draft.payerName.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(50.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Bagikan")
                    }

                    Button(
                        onClick = { viewModel.saveAndExportPdf(context) },
                        enabled = !draft.isExporting && !draft.isSaving,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("export_pdf_button")
                    ) {
                        if (draft.isExporting || draft.isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Memproses PDF...")
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.PictureAsPdf,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Simpan & Ekspor PDF")
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val isWideScreen = maxWidth >= 840.dp

            if (isWideScreen) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        EditorFormContent(
                            draft = draft,
                            viewModel = viewModel,
                            showIssuerExtras = showIssuerExtras,
                            onToggleIssuerExtras = { showIssuerExtras = !showIssuerExtras },
                            onOpenDatePicker = { showDatePicker = true },
                            onOpenSignaturePad = { showSignaturePad = true }
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Pratinjau Kuitansi Asli (Live PDF)",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        KuitansiPreviewCard(receipt = previewReceipt)
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Column(
                        modifier = Modifier.widthIn(max = 640.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Live Preview Collapsible Header + Card
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { showPreviewSection = !showPreviewSection }
                                        .padding(horizontal = 4.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Pratinjau Blangko Kuitansi (Sesuai PDF)",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Icon(
                                        imageVector = if (showPreviewSection) {
                                            Icons.Rounded.ExpandLess
                                        } else {
                                            Icons.Rounded.ExpandMore
                                        },
                                        contentDescription = "Tampilkan atau sembunyikan pratinjau"
                                    )
                                }

                                AnimatedVisibility(visible = showPreviewSection) {
                                    Column {
                                        Spacer(modifier = Modifier.height(8.dp))
                                        KuitansiPreviewCard(receipt = previewReceipt)
                                    }
                                }
                            }
                        }

                        EditorFormContent(
                            draft = draft,
                            viewModel = viewModel,
                            showIssuerExtras = showIssuerExtras,
                            onToggleIssuerExtras = { showIssuerExtras = !showIssuerExtras },
                            onOpenDatePicker = { showDatePicker = true },
                            onOpenSignaturePad = { showSignaturePad = true }
                        )

                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = draft.dateMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { picked ->
                            viewModel.updateDateMillis(picked)
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("Pilih")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Batal")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showSignaturePad) {
        SignaturePadDialog(
            initialSignatureData = draft.signatureData,
            onDismiss = { showSignaturePad = false },
            onSave = { encoded ->
                viewModel.updateSignatureData(encoded)
                showSignaturePad = false
            }
        )
    }
}

@Composable
private fun EditorFormContent(
    draft: EditorDraftState,
    viewModel: KuitansiViewModel,
    showIssuerExtras: Boolean,
    onToggleIssuerExtras: () -> Unit,
    onOpenDatePicker: () -> Unit,
    onOpenSignaturePad: () -> Unit,
) {
    if (!draft.validationError.isNullOrBlank()) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.errorContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = draft.validationError,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(12.dp)
            )
        }
    }

    // Core Fields Card
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant,
                RoundedCornerShape(16.dp)
            )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Data Utama Kuitansi",
                style = MaterialTheme.typography.titleMedium
            )

            OutlinedTextField(
                value = draft.receiptNumber,
                onValueChange = viewModel::updateReceiptNumber,
                label = { Text("Nomor Kuitansi") },
                trailingIcon = {
                    IconButton(onClick = viewModel::regenerateReceiptNumber) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Buat nomor otomatis"
                        )
                    }
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = JetBrainsMonoFamily
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("receipt_number_input")
            )

            OutlinedTextField(
                value = draft.payerName,
                onValueChange = viewModel::updatePayerName,
                label = { Text("Sudah Terima Dari") },
                placeholder = { Text("Nama perorangan atau perusahaan pembayar") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("payer_name_input")
            )

            OutlinedTextField(
                value = draft.amountDigits,
                onValueChange = viewModel::updateAmountDigits,
                label = { Text("Nominal Uang (Rp)") },
                prefix = { Text("Rp ") },
                supportingText = {
                    if (draft.amountValue > 0L) {
                        Text(
                            text = "Terformat: ${TerbilangFormatter.formatRupiah(draft.amountValue)}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFamily
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("amount_input")
            )

            // Quick Nominal Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    50_000L to "50 rb",
                    100_000L to "100 rb",
                    250_000L to "250 rb",
                    500_000L to "500 rb",
                    1_000_000L to "1 Juta",
                    5_000_000L to "5 Juta"
                ).forEach { (value, label) ->
                    AssistChip(
                        onClick = { viewModel.setPresetAmount(value) },
                        label = { Text(label) }
                    )
                }
            }

            OutlinedTextField(
                value = draft.amountInWords,
                onValueChange = viewModel::updateAmountInWords,
                label = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Uang Sejumlah (Terbilang)")
                        if (draft.autoTerbilang) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                },
                trailingIcon = {
                    if (!draft.autoTerbilang) {
                        TextButton(onClick = viewModel::resetAutoTerbilang) {
                            Text("Otomatis")
                        }
                    }
                },
                minLines = 2,
                maxLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("terbilang_input")
            )

            OutlinedTextField(
                value = draft.paymentFor,
                onValueChange = viewModel::updatePaymentFor,
                label = { Text("Untuk Pembayaran") },
                placeholder = { Text("Contoh: Pelunasan invoice jasa desain bulan Desember 2026") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("payment_for_input")
            )
        }
    }

    // Place, Date & Signature Card
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant,
                RoundedCornerShape(16.dp)
            )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Pengesahan & Tanda Tangan",
                style = MaterialTheme.typography.titleMedium
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = draft.city,
                    onValueChange = viewModel::updateCity,
                    label = { Text("Kota") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )

                Box(
                    modifier = Modifier
                        .weight(1.3f)
                        .clickable(onClick = onOpenDatePicker)
                ) {
                    OutlinedTextField(
                        value = draft.receiptDate,
                        onValueChange = {},
                        readOnly = true,
                        enabled = false,
                        label = { Text("Tanggal") },
                        trailingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.CalendarMonth,
                                contentDescription = "Pilih tanggal"
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            OutlinedTextField(
                value = draft.recipientName,
                onValueChange = viewModel::updateRecipientName,
                label = { Text("Nama Penerima / Penanda Tangan") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("recipient_name_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Tanda Tangan Digital",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = if (draft.signatureData.isBlank()) {
                            "Kosongkan jika ingin tanda tangan basah setelah cetak"
                        } else {
                            "Tanda tangan digital aktif pada blangko"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = onOpenSignaturePad,
                    modifier = Modifier.testTag("open_signature_pad_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Draw,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (draft.signatureData.isBlank()) "Tanda Tangani" else "Ubah")
                }
            }
        }
    }

    // Blangko Style & Options Card
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant,
                RoundedCornerShape(16.dp)
            )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Gaya Blangko Asli",
                style = MaterialTheme.typography.titleMedium
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                KuitansiThemeStyle.entries.forEach { style ->
                    FilterChip(
                        selected = style == draft.themeStyle,
                        onClick = { viewModel.updateThemeStyle(style) },
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(Color(style.accentHex))
                            )
                        },
                        label = { Text(style.displayName) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Bonggol Kuitansi (Arsip Kiri)",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "Sertakan potongan arsip dengan garis sobek vertikal",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = draft.showStub,
                    onCheckedChange = viewModel::updateShowStub
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Kotak Materai Rp 10.000",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "Tampilkan kotak penempatan materai tempel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = draft.showMaterai,
                    onCheckedChange = viewModel::updateShowMaterai
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onToggleIssuerExtras)
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Kop Usaha & Jabatan (Opsional)",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Icon(
                    imageVector = if (showIssuerExtras) {
                        Icons.Rounded.ExpandLess
                    } else {
                        Icons.Rounded.ExpandMore
                    },
                    contentDescription = null
                )
            }

            AnimatedVisibility(visible = showIssuerExtras) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = draft.issuerHeader,
                        onValueChange = viewModel::updateIssuerHeader,
                        label = { Text("Nama Usaha / Instansi") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = draft.issuerSubHeader,
                        onValueChange = viewModel::updateIssuerSubHeader,
                        label = { Text("Alamat / Nomor Kontak") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = draft.recipientRole,
                        onValueChange = viewModel::updateRecipientRole,
                        label = { Text("Jabatan Penanda Tangan") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}
