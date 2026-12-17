package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.auth.signOut
import com.example.model.IssuerSettings
import com.example.model.KuitansiThemeStyle
import com.example.ui.components.SignaturePadDialog
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    currentSettings: IssuerSettings?,
    onSaveSettings: (IssuerSettings) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val user = Firebase.auth.currentUser

    var issuerHeader by remember { mutableStateOf("") }
    var issuerSubHeader by remember { mutableStateOf("") }
    var defaultCity by remember { mutableStateOf("Jakarta") }
    var defaultRecipientName by remember { mutableStateOf(user?.displayName.orEmpty()) }
    var defaultRecipientRole by remember { mutableStateOf("") }
    var numberPrefix by remember { mutableStateOf("KWT") }
    var nextSequenceText by remember { mutableStateOf("1") }
    var selectedTheme by remember { mutableStateOf(KuitansiThemeStyle.CLASSIC_GREEN) }
    var defaultSignatureData by remember { mutableStateOf("") }
    var showSignaturePad by remember { mutableStateOf(false) }

    LaunchedEffect(currentSettings) {
        currentSettings?.let { s ->
            issuerHeader = s.issuerHeader
            issuerSubHeader = s.issuerSubHeader
            defaultCity = s.defaultCity.ifBlank { "Jakarta" }
            defaultRecipientName = s.defaultRecipientName
            defaultRecipientRole = s.defaultRecipientRole
            numberPrefix = s.numberPrefix.ifBlank { "KWT" }
            nextSequenceText = s.nextSequence.coerceAtLeast(1L).toString()
            selectedTheme = KuitansiThemeStyle.fromRaw(s.defaultThemeStyle)
            defaultSignatureData = s.defaultSignatureData
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text("Profil & Penomoran") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Kembali"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.widthIn(max = 600.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Google Account card
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant,
                            RoundedCornerShape(16.dp)
                        )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccountCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(40.dp)
                            )
                            Column {
                                Text(
                                    text = user?.displayName?.ifBlank { "Pengguna Google" }
                                        ?: "Pengguna Google",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = user?.email.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = { signOut(credentialManager, scope) },
                            modifier = Modifier.testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Keluar")
                        }
                    }
                }

                // Business / Issuer Defaults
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
                            text = "Identitas Penerbit (Kop Bawaan)",
                            style = MaterialTheme.typography.titleMedium
                        )
                        OutlinedTextField(
                            value = issuerHeader,
                            onValueChange = { issuerHeader = it.take(120) },
                            label = { Text("Nama Usaha / Instansi (Opsional)") },
                            placeholder = { Text("Contoh: CV Karya Mandiri") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = issuerSubHeader,
                            onValueChange = { issuerSubHeader = it.take(200) },
                            label = { Text("Alamat / Nomor Telepon (Opsional)") },
                            placeholder = { Text("Jl. Merdeka No. 45 • 0812-xxxx") },
                            maxLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = defaultCity,
                            onValueChange = { defaultCity = it.take(80) },
                            label = { Text("Kota Bawaan") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = defaultRecipientName,
                            onValueChange = { defaultRecipientName = it.take(100) },
                            label = { Text("Nama Penanda Tangan Bawaan") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = defaultRecipientRole,
                            onValueChange = { defaultRecipientRole = it.take(100) },
                            label = { Text("Jabatan / Keterangan (Opsional)") },
                            placeholder = { Text("Contoh: Bendahara / Kasir") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // Auto-Numbering & Theme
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
                            text = "Penomoran & Blangko Bawaan",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedTextField(
                                value = numberPrefix,
                                onValueChange = { numberPrefix = it.uppercase().take(20) },
                                label = { Text("Kode Prefiks") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = nextSequenceText,
                                onValueChange = { nextSequenceText = it.filter(Char::isDigit).take(7) },
                                label = { Text("Nomor Urut Berikutnya") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Text(
                            text = "Warna Blangko Bawaan",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            KuitansiThemeStyle.entries.forEach { style ->
                                val selected = style == selectedTheme
                                FilterChip(
                                    selected = selected,
                                    onClick = { selectedTheme = style },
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
                                    text = "Tanda Tangan Bawaan",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = if (defaultSignatureData.isBlank()) {
                                        "Belum ada tanda tangan tersimpan"
                                    } else {
                                        "Tanda tangan digital siap dipakai otomatis"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            OutlinedButton(onClick = { showSignaturePad = true }) {
                                Icon(
                                    imageVector = Icons.Rounded.Draw,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (defaultSignatureData.isBlank()) "Buat TTD" else "Ubah TTD")
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        val seq = nextSequenceText.toLongOrNull()?.coerceIn(1L, 9999999L) ?: 1L
                        onSaveSettings(
                            IssuerSettings(
                                issuerHeader = issuerHeader.trim(),
                                issuerSubHeader = issuerSubHeader.trim(),
                                defaultCity = defaultCity.trim().ifBlank { "Jakarta" },
                                defaultRecipientName = defaultRecipientName.trim(),
                                defaultRecipientRole = defaultRecipientRole.trim(),
                                numberPrefix = numberPrefix.trim().ifBlank { "KWT" },
                                nextSequence = seq,
                                defaultThemeStyle = selectedTheme.name,
                                defaultSignatureData = defaultSignatureData
                            )
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("save_settings_button")
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Simpan Pengaturan")
                }
            }
        }
    }

    if (showSignaturePad) {
        SignaturePadDialog(
            initialSignatureData = defaultSignatureData,
            onDismiss = { showSignaturePad = false },
            onSave = { encoded ->
                defaultSignatureData = encoded
                showSignaturePad = false
            }
        )
    }
}
