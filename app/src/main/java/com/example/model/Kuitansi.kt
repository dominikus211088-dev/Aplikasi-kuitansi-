package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.Locale

enum class KuitansiThemeStyle(
    val displayName: String,
    val paperHex: Long,
    val accentHex: Long,
    val accentTintHex: Long,
    val inkHex: Long,
    val subtleTextHex: Long,
) {
    CLASSIC_GREEN(
        displayName = "Hijau Klasik",
        paperHex = 0xFFF7FAF7,
        accentHex = 0xFF1B4D3E,
        accentTintHex = 0xFFE3EFE9,
        inkHex = 0xFF13261F,
        subtleTextHex = 0xFF476358
    ),
    ROYAL_BLUE(
        displayName = "Biru Resmi",
        paperHex = 0xFFF6F9FC,
        accentHex = 0xFF1B3B6F,
        accentTintHex = 0xFFE2EBF7,
        inkHex = 0xFF11213B,
        subtleTextHex = 0xFF445A7D
    ),
    OFFICIAL_BLACK(
        displayName = "Hitam Formal",
        paperHex = 0xFFFAFAFA,
        accentHex = 0xFF212529,
        accentTintHex = 0xFFEAECEF,
        inkHex = 0xFF16181A,
        subtleTextHex = 0xFF525860
    ),
    WARM_SEPIA(
        displayName = "Krem Antik",
        paperHex = 0xFFFDF8EE,
        accentHex = 0xFF6B4226,
        accentTintHex = 0xFFF3E7D6,
        inkHex = 0xFF2D1B0E,
        subtleTextHex = 0xFF6D5240
    );

    companion object {
        fun fromRaw(raw: String?): KuitansiThemeStyle =
            entries.firstOrNull { it.name == raw } ?: CLASSIC_GREEN
    }
}

@Keep
@IgnoreExtraProperties
data class Kuitansi(
    @DocumentId val id: String = "",
    val userId: String = "",
    val receiptNumber: String = "",
    val payerName: String = "",
    val amount: Long = 0L,
    val amountInWords: String = "",
    val paymentFor: String = "",
    val city: String = "",
    val receiptDate: String = "",
    val dateMillis: Long = 0L,
    val recipientName: String = "",
    val recipientRole: String = "",
    val issuerHeader: String = "",
    val issuerSubHeader: String = "",
    val themeStyle: String = KuitansiThemeStyle.CLASSIC_GREEN.name,
    val showStub: Boolean = true,
    val showMaterai: Boolean = false,
    val signatureData: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun resolvedTheme(): KuitansiThemeStyle = KuitansiThemeStyle.fromRaw(themeStyle)
}

object SignatureCodec {
    private const val MAX_ENCODED_LENGTH = 24000

    fun encode(strokes: List<List<Pair<Float, Float>>>): String {
        if (strokes.isEmpty()) return ""
        val sb = StringBuilder()
        for ((strokeIndex, stroke) in strokes.withIndex()) {
            if (stroke.isEmpty()) continue
            if (sb.isNotEmpty()) sb.append('|')
            for ((ptIndex, pt) in stroke.withIndex()) {
                if (ptIndex > 0) sb.append(';')
                val x = pt.first.coerceIn(0f, 1f)
                val y = pt.second.coerceIn(0f, 1f)
                val part = String.format(Locale.US, "%.3f,%.3f", x, y)
                if (sb.length + part.length + 2 > MAX_ENCODED_LENGTH) {
                    return sb.toString().trimEnd('|', ';')
                }
                sb.append(part)
            }
            if (strokeIndex >= 80) break
        }
        return sb.toString()
    }

    fun decode(encoded: String): List<List<Pair<Float, Float>>> {
        if (encoded.isBlank()) return emptyList()
        return encoded.split('|').mapNotNull { strokeStr ->
            val points = strokeStr.split(';').mapNotNull { ptStr ->
                val coords = ptStr.split(',')
                if (coords.size != 2) return@mapNotNull null
                val x = coords[0].toFloatOrNull() ?: return@mapNotNull null
                val y = coords[1].toFloatOrNull() ?: return@mapNotNull null
                x.coerceIn(0f, 1f) to y.coerceIn(0f, 1f)
            }
            if (points.isNotEmpty()) points else null
        }
    }
}
