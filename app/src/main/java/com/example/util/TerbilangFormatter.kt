package com.example.util

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Calendar
import java.util.Locale

object TerbilangFormatter {

    private val satuan = arrayOf(
        "",
        "Satu",
        "Dua",
        "Tiga",
        "Empat",
        "Lima",
        "Enam",
        "Tujuh",
        "Delapan",
        "Sembilan",
        "Sepuluh",
        "Sebelas"
    )

    private val bulanIndonesia = arrayOf(
        "Januari",
        "Februari",
        "Maret",
        "April",
        "Mei",
        "Juni",
        "Juli",
        "Agustus",
        "September",
        "Oktober",
        "November",
        "Desember"
    )

    private val angkaRomawi = arrayOf(
        "I", "II", "III", "IV", "V", "VI",
        "VII", "VIII", "IX", "X", "XI", "XII"
    )

    private val rupiahFormatter = DecimalFormat(
        "#,###",
        DecimalFormatSymbols(Locale.forLanguageTag("id-ID")).apply {
            groupingSeparator = '.'
            decimalSeparator = ','
        }
    )

    fun toTerbilang(amount: Long): String {
        if (amount <= 0L) return ""
        return "${convertRecursive(amount).trim().replace(Regex("\\s+"), " ")} Rupiah"
    }

    private fun convertRecursive(n: Long): String = when {
        n < 12L -> satuan[n.toInt()]
        n < 20L -> "${convertRecursive(n - 10L)} Belas"
        n < 100L -> "${convertRecursive(n / 10L)} Puluh ${convertRecursive(n % 10L)}".trim()
        n < 200L -> "Seratus ${convertRecursive(n - 100L)}".trim()
        n < 1000L -> "${convertRecursive(n / 100L)} Ratus ${convertRecursive(n % 100L)}".trim()
        n < 2000L -> "Seribu ${convertRecursive(n - 1000L)}".trim()
        n < 1_000_000L -> "${convertRecursive(n / 1000L)} Ribu ${convertRecursive(n % 1000L)}".trim()
        n < 1_000_000_000L -> "${convertRecursive(n / 1_000_000L)} Juta ${convertRecursive(n % 1_000_000L)}".trim()
        n < 1_000_000_000_000L -> "${convertRecursive(n / 1_000_000_000L)} Miliar ${convertRecursive(n % 1_000_000_000L)}".trim()
        else -> "${convertRecursive(n / 1_000_000_000_000L)} Triliun ${convertRecursive(n % 1_000_000_000_000L)}".trim()
    }

    fun formatRupiah(amount: Long): String {
        if (amount <= 0L) return "Rp 0,-"
        return "Rp ${rupiahFormatter.format(amount)},-"
    }

    fun formatPlainNumber(amount: Long): String {
        if (amount <= 0L) return ""
        return rupiahFormatter.format(amount)
    }

    fun formatIndonesianDate(millis: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val month = bulanIndonesia[cal.get(Calendar.MONTH).coerceIn(0, 11)]
        val year = cal.get(Calendar.YEAR)
        return "$day $month $year"
    }

    fun romanMonth(monthZeroBased: Int): String =
        angkaRomawi[monthZeroBased.coerceIn(0, 11)]

    fun generateReceiptNumber(
        sequence: Long,
        prefix: String,
        dateMillis: Long
    ): String {
        val cal = Calendar.getInstance().apply { timeInMillis = dateMillis }
        val paddedSeq = sequence.coerceAtLeast(1L).toString().padStart(3, '0')
        val cleanPrefix = prefix.trim().ifEmpty { "KWT" }.uppercase(Locale.ROOT)
        val monthRoman = romanMonth(cal.get(Calendar.MONTH))
        val year = cal.get(Calendar.YEAR)
        return "$paddedSeq/$cleanPrefix/$monthRoman/$year"
    }

    fun sanitizePdfFileName(receiptNumber: String): String {
        val clean = receiptNumber
            .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .ifEmpty { "Kuitansi" }
        return "Kuitansi_${clean}.pdf"
    }
}
