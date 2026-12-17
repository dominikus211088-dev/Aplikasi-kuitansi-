package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class IssuerSettings(
    @DocumentId val id: String = "",
    val userId: String = "",
    val issuerHeader: String = "",
    val issuerSubHeader: String = "",
    val defaultCity: String = "Jakarta",
    val defaultRecipientName: String = "",
    val defaultRecipientRole: String = "",
    val numberPrefix: String = "KWT",
    val nextSequence: Long = 1L,
    val defaultThemeStyle: String = KuitansiThemeStyle.CLASSIC_GREEN.name,
    val defaultSignatureData: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)
