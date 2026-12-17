package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.KuitansiRepository
import com.example.model.IssuerSettings
import com.example.model.Kuitansi
import com.example.model.KuitansiThemeStyle
import com.example.util.KuitansiPdfGenerator
import com.example.util.SavedPdfResult
import com.example.util.TerbilangFormatter
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class EditorDraftState(
    val editingReceiptId: String? = null,
    val receiptNumber: String = "",
    val payerName: String = "",
    val amountDigits: String = "",
    val amountInWords: String = "",
    val autoTerbilang: Boolean = true,
    val paymentFor: String = "",
    val city: String = "Jakarta",
    val dateMillis: Long = System.currentTimeMillis(),
    val receiptDate: String = TerbilangFormatter.formatIndonesianDate(System.currentTimeMillis()),
    val recipientName: String = "",
    val recipientRole: String = "",
    val issuerHeader: String = "",
    val issuerSubHeader: String = "",
    val themeStyle: KuitansiThemeStyle = KuitansiThemeStyle.CLASSIC_GREEN,
    val showStub: Boolean = true,
    val showMaterai: Boolean = false,
    val signatureData: String = "",
    val isSaving: Boolean = false,
    val isExporting: Boolean = false,
    val validationError: String? = null,
) {
    val amountValue: Long
        get() = amountDigits.toLongOrNull() ?: 0L

    fun toKuitansi(userId: String): Kuitansi = Kuitansi(
        id = editingReceiptId.orEmpty(),
        userId = userId,
        receiptNumber = receiptNumber.trim(),
        payerName = payerName.trim(),
        amount = amountValue,
        amountInWords = amountInWords.trim(),
        paymentFor = paymentFor.trim(),
        city = city.trim(),
        receiptDate = receiptDate.trim(),
        dateMillis = dateMillis,
        recipientName = recipientName.trim(),
        recipientRole = recipientRole.trim(),
        issuerHeader = issuerHeader.trim(),
        issuerSubHeader = issuerSubHeader.trim(),
        themeStyle = themeStyle.name,
        showStub = showStub,
        showMaterai = showMaterai,
        signatureData = signatureData
    )
}

sealed interface UiEvent {
    data class ShowMessage(val message: String) : UiEvent
    data class PdfExported(val result: SavedPdfResult, val receipt: Kuitansi) : UiEvent
}

class KuitansiViewModel(
    private val repository: KuitansiRepository,
    private val currentUserId: String,
    private val defaultUserDisplayName: String = "",
) : ViewModel() {

    val receiptsState: StateFlow<UiState<List<Kuitansi>>> =
        repository.observeReceipts(currentUserId)
            .map<List<Kuitansi>, UiState<List<Kuitansi>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing receipts", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Gagal memuat riwayat kuitansi"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val issuerSettingsState: StateFlow<IssuerSettings?> =
        repository.observeIssuerSettings(currentUserId)
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                Log.w(TAG, "Error observing issuer settings", firestoreError ?: error)
                emit(null)
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = null
            )

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _draft = MutableStateFlow(EditorDraftState())
    val draft: StateFlow<EditorDraftState> = _draft.asStateFlow()

    private val _events = MutableSharedFlow<UiEvent>()
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun startNewDraft() {
        val now = System.currentTimeMillis()
        val settings = issuerSettingsState.value
        val seq = settings?.nextSequence ?: 1L
        val prefix = settings?.numberPrefix?.ifBlank { "KWT" } ?: "KWT"
        val number = TerbilangFormatter.generateReceiptNumber(seq, prefix, now)
        _draft.value = EditorDraftState(
            editingReceiptId = null,
            receiptNumber = number,
            payerName = "",
            amountDigits = "",
            amountInWords = "",
            autoTerbilang = true,
            paymentFor = "",
            city = settings?.defaultCity?.ifBlank { "Jakarta" } ?: "Jakarta",
            dateMillis = now,
            receiptDate = TerbilangFormatter.formatIndonesianDate(now),
            recipientName = settings?.defaultRecipientName?.ifBlank { defaultUserDisplayName }
                ?: defaultUserDisplayName,
            recipientRole = settings?.defaultRecipientRole.orEmpty(),
            issuerHeader = settings?.issuerHeader.orEmpty(),
            issuerSubHeader = settings?.issuerSubHeader.orEmpty(),
            themeStyle = KuitansiThemeStyle.fromRaw(settings?.defaultThemeStyle),
            showStub = true,
            showMaterai = false,
            signatureData = settings?.defaultSignatureData.orEmpty()
        )
    }

    fun loadReceiptForEdit(receipt: Kuitansi) {
        val expectedAuto = TerbilangFormatter.toTerbilang(receipt.amount)
        _draft.value = EditorDraftState(
            editingReceiptId = receipt.id,
            receiptNumber = receipt.receiptNumber,
            payerName = receipt.payerName,
            amountDigits = if (receipt.amount > 0L) receipt.amount.toString() else "",
            amountInWords = receipt.amountInWords,
            autoTerbilang = receipt.amountInWords == expectedAuto,
            paymentFor = receipt.paymentFor,
            city = receipt.city,
            dateMillis = receipt.dateMillis.takeIf { it > 0L } ?: System.currentTimeMillis(),
            receiptDate = receipt.receiptDate,
            recipientName = receipt.recipientName,
            recipientRole = receipt.recipientRole,
            issuerHeader = receipt.issuerHeader,
            issuerSubHeader = receipt.issuerSubHeader,
            themeStyle = receipt.resolvedTheme(),
            showStub = receipt.showStub,
            showMaterai = receipt.showMaterai,
            signatureData = receipt.signatureData
        )
    }

    fun duplicateReceipt(receipt: Kuitansi) {
        val now = System.currentTimeMillis()
        val settings = issuerSettingsState.value
        val seq = settings?.nextSequence ?: 1L
        val prefix = settings?.numberPrefix?.ifBlank { "KWT" } ?: "KWT"
        val number = TerbilangFormatter.generateReceiptNumber(seq, prefix, now)
        _draft.value = EditorDraftState(
            editingReceiptId = null,
            receiptNumber = number,
            payerName = receipt.payerName,
            amountDigits = if (receipt.amount > 0L) receipt.amount.toString() else "",
            amountInWords = receipt.amountInWords,
            autoTerbilang = true,
            paymentFor = receipt.paymentFor,
            city = receipt.city,
            dateMillis = now,
            receiptDate = TerbilangFormatter.formatIndonesianDate(now),
            recipientName = receipt.recipientName,
            recipientRole = receipt.recipientRole,
            issuerHeader = receipt.issuerHeader,
            issuerSubHeader = receipt.issuerSubHeader,
            themeStyle = receipt.resolvedTheme(),
            showStub = receipt.showStub,
            showMaterai = receipt.showMaterai,
            signatureData = receipt.signatureData
        )
    }

    fun updateReceiptNumber(value: String) {
        _draft.update { it.copy(receiptNumber = value.take(60), validationError = null) }
    }

    fun regenerateReceiptNumber() {
        val settings = issuerSettingsState.value
        val seq = settings?.nextSequence ?: 1L
        val prefix = settings?.numberPrefix?.ifBlank { "KWT" } ?: "KWT"
        val currentMillis = _draft.value.dateMillis
        val number = TerbilangFormatter.generateReceiptNumber(seq, prefix, currentMillis)
        _draft.update { it.copy(receiptNumber = number, validationError = null) }
    }

    fun updatePayerName(value: String) {
        _draft.update { it.copy(payerName = value.take(120), validationError = null) }
    }

    fun updateAmountDigits(rawInput: String) {
        val digitsOnly = rawInput.filter { it.isDigit() }.take(12)
        val amount = digitsOnly.toLongOrNull() ?: 0L
        _draft.update { current ->
            val newTerbilang = if (current.autoTerbilang) {
                TerbilangFormatter.toTerbilang(amount)
            } else {
                current.amountInWords
            }
            current.copy(
                amountDigits = digitsOnly,
                amountInWords = newTerbilang,
                validationError = null
            )
        }
    }

    fun setPresetAmount(amount: Long) {
        val digits = amount.toString()
        _draft.update { current ->
            current.copy(
                amountDigits = digits,
                amountInWords = TerbilangFormatter.toTerbilang(amount),
                autoTerbilang = true,
                validationError = null
            )
        }
    }

    fun updateAmountInWords(value: String) {
        _draft.update {
            it.copy(
                amountInWords = value.take(500),
                autoTerbilang = false,
                validationError = null
            )
        }
    }

    fun resetAutoTerbilang() {
        _draft.update { current ->
            current.copy(
                autoTerbilang = true,
                amountInWords = TerbilangFormatter.toTerbilang(current.amountValue),
                validationError = null
            )
        }
    }

    fun updatePaymentFor(value: String) {
        _draft.update { it.copy(paymentFor = value.take(500), validationError = null) }
    }

    fun updateCity(value: String) {
        _draft.update { it.copy(city = value.take(80), validationError = null) }
    }

    fun updateDateMillis(millis: Long) {
        _draft.update {
            it.copy(
                dateMillis = millis,
                receiptDate = TerbilangFormatter.formatIndonesianDate(millis),
                validationError = null
            )
        }
    }

    fun updateRecipientName(value: String) {
        _draft.update { it.copy(recipientName = value.take(100), validationError = null) }
    }

    fun updateRecipientRole(value: String) {
        _draft.update { it.copy(recipientRole = value.take(100), validationError = null) }
    }

    fun updateIssuerHeader(value: String) {
        _draft.update { it.copy(issuerHeader = value.take(120), validationError = null) }
    }

    fun updateIssuerSubHeader(value: String) {
        _draft.update { it.copy(issuerSubHeader = value.take(200), validationError = null) }
    }

    fun updateThemeStyle(style: KuitansiThemeStyle) {
        _draft.update { it.copy(themeStyle = style) }
    }

    fun updateShowStub(show: Boolean) {
        _draft.update { it.copy(showStub = show) }
    }

    fun updateShowMaterai(show: Boolean) {
        _draft.update { it.copy(showMaterai = show) }
    }

    fun updateSignatureData(encoded: String) {
        _draft.update { it.copy(signatureData = encoded) }
    }

    fun saveDraftOnly(onComplete: () -> Unit = {}) {
        val current = _draft.value
        val validationMsg = validateDraft(current)
        if (validationMsg != null) {
            _draft.update { it.copy(validationError = validationMsg) }
            return
        }

        viewModelScope.launch {
            _draft.update { it.copy(isSaving = true, validationError = null) }
            val model = current.toKuitansi(currentUserId)
            val isNew = current.editingReceiptId.isNullOrBlank()
            val result = if (isNew) {
                repository.createReceipt(
                    receipt = model,
                    currentSettings = issuerSettingsState.value,
                    autoIncrementSequence = true
                )
            } else {
                repository.updateReceipt(model).map { model.id }
            }

            result.fold(
                onSuccess = { savedId ->
                    _draft.update { it.copy(isSaving = false, editingReceiptId = savedId) }
                    _events.emit(UiEvent.ShowMessage("Kuitansi berhasil disimpan."))
                    onComplete()
                },
                onFailure = { error ->
                    _draft.update {
                        it.copy(
                            isSaving = false,
                            validationError = error.localizedMessage ?: "Gagal menyimpan kuitansi."
                        )
                    }
                }
            )
        }
    }

    fun saveAndExportPdf(context: Context) {
        val current = _draft.value
        val validationMsg = validateDraft(current)
        if (validationMsg != null) {
            _draft.update { it.copy(validationError = validationMsg) }
            return
        }

        viewModelScope.launch {
            _draft.update { it.copy(isExporting = true, validationError = null) }
            val model = current.toKuitansi(currentUserId)
            val isNew = current.editingReceiptId.isNullOrBlank()
            val saveResult = if (isNew) {
                repository.createReceipt(
                    receipt = model,
                    currentSettings = issuerSettingsState.value,
                    autoIncrementSequence = true
                )
            } else {
                repository.updateReceipt(model).map { model.id }
            }

            saveResult.fold(
                onSuccess = { savedId ->
                    val savedModel = model.copy(id = savedId)
                    _draft.update { it.copy(editingReceiptId = savedId) }
                    val pdfResult = KuitansiPdfGenerator.savePdfToDownloads(context, savedModel)
                    _draft.update { it.copy(isExporting = false) }
                    pdfResult.fold(
                        onSuccess = { savedPdf ->
                            _events.emit(UiEvent.PdfExported(savedPdf, savedModel))
                        },
                        onFailure = { err ->
                            _events.emit(
                                UiEvent.ShowMessage(
                                    "Kuitansi tersimpan, namun ekspor PDF gagal: ${err.localizedMessage}"
                                )
                            )
                        }
                    )
                },
                onFailure = { err ->
                    _draft.update {
                        it.copy(
                            isExporting = false,
                            validationError = err.localizedMessage ?: "Gagal menyimpan kuitansi."
                        )
                    }
                }
            )
        }
    }

    fun exportReceiptToPdf(context: Context, receipt: Kuitansi) {
        viewModelScope.launch {
            val result = KuitansiPdfGenerator.savePdfToDownloads(context, receipt)
            result.fold(
                onSuccess = { savedPdf ->
                    _events.emit(UiEvent.PdfExported(savedPdf, receipt))
                },
                onFailure = { err ->
                    _events.emit(
                        UiEvent.ShowMessage(err.localizedMessage ?: "Gagal membuat berkas PDF.")
                    )
                }
            )
        }
    }

    fun writeReceiptToSafUri(context: Context, receipt: Kuitansi, uri: Uri) {
        viewModelScope.launch {
            val result = KuitansiPdfGenerator.writePdfToUri(context, receipt, uri)
            result.fold(
                onSuccess = {
                    _events.emit(UiEvent.ShowMessage("PDF berhasil disimpan ke lokasi pilihan Anda."))
                },
                onFailure = { err ->
                    _events.emit(
                        UiEvent.ShowMessage(err.localizedMessage ?: "Gagal menulis berkas PDF.")
                    )
                }
            )
        }
    }

    fun createSharePdfUri(context: Context, receipt: Kuitansi, onReady: (Uri) -> Unit) {
        viewModelScope.launch {
            val result = KuitansiPdfGenerator.createShareablePdfUri(context, receipt)
            result.fold(
                onSuccess = onReady,
                onFailure = { err ->
                    _events.emit(
                        UiEvent.ShowMessage(err.localizedMessage ?: "Gagal menyiapkan PDF untuk dibagikan.")
                    )
                }
            )
        }
    }

    fun deleteReceipt(receiptId: String) {
        viewModelScope.launch {
            repository.deleteReceipt(receiptId).fold(
                onSuccess = {
                    _events.emit(UiEvent.ShowMessage("Kuitansi telah dihapus."))
                },
                onFailure = { err ->
                    _events.emit(
                        UiEvent.ShowMessage(err.localizedMessage ?: "Gagal menghapus kuitansi.")
                    )
                }
            )
        }
    }

    fun saveSettings(settings: IssuerSettings, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            repository.saveIssuerSettings(settings.copy(userId = currentUserId)).fold(
                onSuccess = {
                    _events.emit(UiEvent.ShowMessage("Profil & pengaturan penomoran disimpan."))
                    onComplete()
                },
                onFailure = { err ->
                    _events.emit(
                        UiEvent.ShowMessage(err.localizedMessage ?: "Gagal menyimpan pengaturan.")
                    )
                }
            )
        }
    }

    private fun validateDraft(state: EditorDraftState): String? = when {
        state.receiptNumber.isBlank() -> "Nomor kuitansi tidak boleh kosong."
        state.payerName.isBlank() -> "Nama pembayar (Sudah terima dari) wajib diisi."
        state.amountValue <= 0L -> "Nominal uang harus lebih dari Rp 0."
        state.amountValue > 999_999_999_999L -> "Nominal maksimal adalah Rp 999.999.999.999."
        state.amountInWords.isBlank() -> "Kalimat terbilang tidak boleh kosong."
        state.paymentFor.isBlank() -> "Keterangan untuk pembayaran wajib diisi."
        state.city.isBlank() -> "Kota penerbitan kuitansi wajib diisi."
        state.recipientName.isBlank() -> "Nama penerima / penanda tangan wajib diisi."
        else -> null
    }

    private companion object {
        const val TAG = "KuitansiVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
