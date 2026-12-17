package com.example.data

import android.content.Context
import com.example.R
import com.example.model.IssuerSettings
import com.example.model.Kuitansi
import com.example.model.KuitansiThemeStyle
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class KuitansiRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Pengguna harus masuk dengan Google terlebih dahulu.")
    }

    fun observeReceipts(userId: String): Flow<List<Kuitansi>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Sesi akun berubah; menolak akses lintas pengguna." }
        val path = "users/$uid/receipts"
        emitAll(
            db.collection("users")
                .document(uid)
                .collection("receipts")
                .orderBy("dateMillis", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Kuitansi::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeIssuerSettings(userId: String): Flow<IssuerSettings?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Sesi akun berubah; menolak akses lintas pengguna." }
        val path = "users/$uid/settings/issuer"
        emitAll(
            db.collection("users")
                .document(uid)
                .collection("settings")
                .document("issuer")
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            IssuerSettings::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createReceipt(
        receipt: Kuitansi,
        currentSettings: IssuerSettings?,
        autoIncrementSequence: Boolean
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/receipts"
        return try {
            val uid = requireUserId()
            validateReceiptBounds(receipt)
            val docRef = db.collection("users")
                .document(uid)
                .collection("receipts")
                .document()
            docPath = docRef.path

            val payload = mapOf(
                "userId" to uid,
                "receiptNumber" to receipt.receiptNumber.trim().take(60),
                "payerName" to receipt.payerName.trim().take(120),
                "amount" to receipt.amount,
                "amountInWords" to receipt.amountInWords.trim().take(500),
                "paymentFor" to receipt.paymentFor.trim().take(500),
                "city" to receipt.city.trim().take(80),
                "receiptDate" to receipt.receiptDate.trim().take(60),
                "dateMillis" to receipt.dateMillis.coerceAtLeast(0L),
                "recipientName" to receipt.recipientName.trim().take(100),
                "recipientRole" to receipt.recipientRole.trim().take(100),
                "issuerHeader" to receipt.issuerHeader.trim().take(120),
                "issuerSubHeader" to receipt.issuerSubHeader.trim().take(200),
                "themeStyle" to KuitansiThemeStyle.fromRaw(receipt.themeStyle).name,
                "showStub" to receipt.showStub,
                "showMaterai" to receipt.showMaterai,
                "signatureData" to receipt.signatureData.take(25000),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()

            if (autoIncrementSequence) {
                val base = currentSettings ?: IssuerSettings(
                    userId = uid,
                    issuerHeader = receipt.issuerHeader,
                    issuerSubHeader = receipt.issuerSubHeader,
                    defaultCity = receipt.city,
                    defaultRecipientName = receipt.recipientName,
                    defaultRecipientRole = receipt.recipientRole,
                    defaultThemeStyle = receipt.themeStyle,
                    defaultSignatureData = receipt.signatureData
                )
                val updatedNextSeq = (base.nextSequence + 1L).coerceIn(1L, 9999999L)
                saveIssuerSettings(base.copy(nextSequence = updatedNextSeq))
            }

            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateReceipt(receipt: Kuitansi): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/receipts/${receipt.id}"
        return try {
            val uid = requireUserId()
            require(receipt.id.isNotBlank()) { "ID kuitansi tidak boleh kosong saat memperbarui." }
            validateReceiptBounds(receipt)
            val docRef = db.collection("users")
                .document(uid)
                .collection("receipts")
                .document(receipt.id)
            docPath = docRef.path

            val updates = mapOf(
                "receiptNumber" to receipt.receiptNumber.trim().take(60),
                "payerName" to receipt.payerName.trim().take(120),
                "amount" to receipt.amount,
                "amountInWords" to receipt.amountInWords.trim().take(500),
                "paymentFor" to receipt.paymentFor.trim().take(500),
                "city" to receipt.city.trim().take(80),
                "receiptDate" to receipt.receiptDate.trim().take(60),
                "dateMillis" to receipt.dateMillis.coerceAtLeast(0L),
                "recipientName" to receipt.recipientName.trim().take(100),
                "recipientRole" to receipt.recipientRole.trim().take(100),
                "issuerHeader" to receipt.issuerHeader.trim().take(120),
                "issuerSubHeader" to receipt.issuerSubHeader.trim().take(200),
                "themeStyle" to KuitansiThemeStyle.fromRaw(receipt.themeStyle).name,
                "showStub" to receipt.showStub,
                "showMaterai" to receipt.showMaterai,
                "signatureData" to receipt.signatureData.take(25000),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteReceipt(receiptId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/receipts/$receiptId"
        return try {
            val uid = requireUserId()
            require(receiptId.isNotBlank()) { "ID kuitansi tidak valid." }
            val docRef = db.collection("users")
                .document(uid)
                .collection("receipts")
                .document(receiptId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveIssuerSettings(settings: IssuerSettings): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/settings/issuer"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users")
                .document(uid)
                .collection("settings")
                .document("issuer")
            docPath = docRef.path

            val cleanPrefix = settings.numberPrefix.trim().ifEmpty { "KWT" }.take(20)
            val cleanSeq = settings.nextSequence.coerceIn(1L, 9999999L)
            val existingSnap = docRef.get().await()

            if (!existingSnap.exists()) {
                val createPayload = mapOf(
                    "userId" to uid,
                    "issuerHeader" to settings.issuerHeader.trim().take(120),
                    "issuerSubHeader" to settings.issuerSubHeader.trim().take(200),
                    "defaultCity" to settings.defaultCity.trim().take(80),
                    "defaultRecipientName" to settings.defaultRecipientName.trim().take(100),
                    "defaultRecipientRole" to settings.defaultRecipientRole.trim().take(100),
                    "numberPrefix" to cleanPrefix,
                    "nextSequence" to cleanSeq,
                    "defaultThemeStyle" to KuitansiThemeStyle.fromRaw(settings.defaultThemeStyle).name,
                    "defaultSignatureData" to settings.defaultSignatureData.take(25000),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(createPayload).await()
            } else {
                val updatePayload = mapOf(
                    "issuerHeader" to settings.issuerHeader.trim().take(120),
                    "issuerSubHeader" to settings.issuerSubHeader.trim().take(200),
                    "defaultCity" to settings.defaultCity.trim().take(80),
                    "defaultRecipientName" to settings.defaultRecipientName.trim().take(100),
                    "defaultRecipientRole" to settings.defaultRecipientRole.trim().take(100),
                    "numberPrefix" to cleanPrefix,
                    "nextSequence" to cleanSeq,
                    "defaultThemeStyle" to KuitansiThemeStyle.fromRaw(settings.defaultThemeStyle).name,
                    "defaultSignatureData" to settings.defaultSignatureData.take(25000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    private fun validateReceiptBounds(receipt: Kuitansi) {
        require(receipt.receiptNumber.trim().isNotEmpty()) { "Nomor kuitansi wajib diisi." }
        require(receipt.payerName.trim().isNotEmpty()) { "Nama pembayar (Sudah terima dari) wajib diisi." }
        require(receipt.amount in 1L..999_999_999_999L) { "Nominal harus antara Rp 1 dan Rp 999.999.999.999." }
        require(receipt.amountInWords.trim().isNotEmpty()) { "Terbilang uang sejumlah wajib diisi." }
        require(receipt.paymentFor.trim().isNotEmpty()) { "Keterangan untuk pembayaran wajib diisi." }
        require(receipt.city.trim().isNotEmpty()) { "Kota penerbitan wajib diisi." }
        require(receipt.receiptDate.trim().isNotEmpty()) { "Tanggal kuitansi wajib diisi." }
        require(receipt.recipientName.trim().isNotEmpty()) { "Nama penerima / penanda tangan wajib diisi." }
    }
}
