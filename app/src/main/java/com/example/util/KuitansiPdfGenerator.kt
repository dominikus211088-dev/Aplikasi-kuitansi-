package com.example.util

import android.content.ContentValues
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.model.Kuitansi
import com.example.model.SignatureCodec
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class SavedPdfResult(
    val uri: Uri,
    val fileName: String,
    val locationDescription: String,
)

object KuitansiPdfGenerator {

    const val PAGE_WIDTH = 842
    const val PAGE_HEIGHT = 420

    private data class FontPack(
        val serifBold: Typeface,
        val sansRegular: Typeface,
        val sansBold: Typeface,
        val monoBold: Typeface,
    )

    private fun loadFonts(context: Context): FontPack {
        val playfair = ResourcesCompat.getFont(context, R.font.playfair_display) ?: Typeface.SERIF
        val jakarta = ResourcesCompat.getFont(context, R.font.plus_jakarta_sans) ?: Typeface.SANS_SERIF
        val mono = ResourcesCompat.getFont(context, R.font.jetbrains_mono) ?: Typeface.MONOSPACE
        return FontPack(
            serifBold = Typeface.create(playfair, Typeface.BOLD),
            sansRegular = Typeface.create(jakarta, Typeface.NORMAL),
            sansBold = Typeface.create(jakarta, Typeface.BOLD),
            monoBold = Typeface.create(mono, Typeface.BOLD)
        )
    }

    suspend fun savePdfToDownloads(
        context: Context,
        receipt: Kuitansi,
    ): Result<SavedPdfResult> = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = TerbilangFormatter.sanitizePdfFileName(receipt.receiptNumber)
            val document = createPdfDocument(context, receipt)
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                        put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                        put(
                            MediaStore.Downloads.RELATIVE_PATH,
                            "${Environment.DIRECTORY_DOWNLOADS}/KuitansiKu"
                        )
                        put(MediaStore.Downloads.IS_PENDING, 1)
                    }
                    val resolver = context.contentResolver
                    val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        ?: error("Gagal membuat berkas PDF di folder Unduhan.")
                    resolver.openOutputStream(uri)?.use { out ->
                        document.writeTo(out)
                    } ?: error("Gagal membuka aliran penulisan PDF.")
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    SavedPdfResult(
                        uri = uri,
                        fileName = fileName,
                        locationDescription = "Download/KuitansiKu/$fileName"
                    )
                } else {
                    val pdfDir = File(context.filesDir, "pdfs").apply { mkdirs() }
                    val outFile = File(pdfDir, fileName)
                    FileOutputStream(outFile).use { out ->
                        document.writeTo(out)
                    }
                    val uri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        outFile
                    )
                    SavedPdfResult(
                        uri = uri,
                        fileName = fileName,
                        locationDescription = "Penyimpanan Aplikasi/$fileName"
                    )
                }
            } finally {
                document.close()
            }
        }
    }

    suspend fun writePdfToUri(
        context: Context,
        receipt: Kuitansi,
        targetUri: Uri,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val document = createPdfDocument(context, receipt)
            try {
                context.contentResolver.openOutputStream(targetUri)?.use { out ->
                    document.writeTo(out)
                } ?: error("Tidak dapat menulis ke lokasi berkas yang dipilih.")
            } finally {
                document.close()
            }
        }
    }

    suspend fun createShareablePdfUri(
        context: Context,
        receipt: Kuitansi,
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = TerbilangFormatter.sanitizePdfFileName(receipt.receiptNumber)
            val cacheDir = File(context.cacheDir, "pdfs").apply { mkdirs() }
            val outFile = File(cacheDir, fileName)
            val document = createPdfDocument(context, receipt)
            try {
                FileOutputStream(outFile).use { out ->
                    document.writeTo(out)
                }
            } finally {
                document.close()
            }
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
        }
    }

    fun printReceipt(context: Context, receipt: Kuitansi) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val jobName = "Kuitansi ${receipt.receiptNumber}"
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?,
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(
                    TerbilangFormatter.sanitizePdfFileName(receipt.receiptNumber)
                )
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(1)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback,
            ) {
                val doc = createPdfDocument(context, receipt)
                try {
                    FileOutputStream(destination.fileDescriptor).use { out ->
                        doc.writeTo(out)
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.localizedMessage)
                } finally {
                    doc.close()
                }
            }
        }
        val attrs = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A5.asLandscape())
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .build()
        printManager.print(jobName, adapter, attrs)
    }

    private fun createPdfDocument(context: Context, receipt: Kuitansi): PdfDocument {
        val document = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
        val page = document.startPage(pageInfo)
        drawKuitansiOnCanvas(context, page.canvas, receipt, PAGE_WIDTH.toFloat(), PAGE_HEIGHT.toFloat())
        document.finishPage(page)
        return document
    }

    fun drawKuitansiOnCanvas(
        context: Context,
        canvas: Canvas,
        receipt: Kuitansi,
        width: Float,
        height: Float,
    ) {
        val fonts = loadFonts(context)
        val theme = receipt.resolvedTheme()

        val paperColor = theme.paperHex.toInt()
        val accentColor = theme.accentHex.toInt()
        val tintColor = theme.accentTintHex.toInt()
        val inkColor = theme.inkHex.toInt()
        val subtleColor = theme.subtleTextHex.toInt()

        // 1. Paper background
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = paperColor
            style = Paint.Style.FILL
        }
        canvas.drawRect(0f, 0f, width, height, bgPaint)

        val outerMargin = 16f
        val innerMargin = 22f

        // 2. Outer thick border & inner hairline border
        val outerBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            style = Paint.Style.STROKE
            strokeWidth = 2.4f
        }
        val innerBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        canvas.drawRect(
            outerMargin,
            outerMargin,
            width - outerMargin,
            height - outerMargin,
            outerBorderPaint
        )
        canvas.drawRect(
            innerMargin,
            innerMargin,
            width - innerMargin,
            height - innerMargin,
            innerBorderPaint
        )

        // Corner accent squares
        val cornerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            style = Paint.Style.FILL
        }
        val cornerSize = 6f
        listOf(
            outerMargin to outerMargin,
            (width - outerMargin - cornerSize) to outerMargin,
            outerMargin to (height - outerMargin - cornerSize),
            (width - outerMargin - cornerSize) to (height - outerMargin - cornerSize)
        ).forEach { (cx, cy) ->
            canvas.drawRect(cx, cy, cx + cornerSize, cy + cornerSize, cornerPaint)
        }

        // Determine layout split (Left stub vs Main body)
        val stubDividerX = if (receipt.showStub) 216f else innerMargin
        val mainLeft = if (receipt.showStub) stubDividerX + 18f else innerMargin + 18f
        val mainRight = width - innerMargin - 18f
        val topY = innerMargin + 14f
        val bottomY = height - innerMargin - 14f

        // 3. Faint security watermark pattern inside main body
        drawSecurityWatermark(canvas, mainLeft, topY, mainRight, bottomY, accentColor, fonts.serifBold)

        // 4. Optional Left Stub (Bonggol Kuitansi)
        if (receipt.showStub) {
            drawStubSection(
                canvas = canvas,
                receipt = receipt,
                left = innerMargin + 10f,
                right = stubDividerX - 10f,
                top = topY,
                bottom = bottomY,
                dividerX = stubDividerX,
                outerTop = outerMargin,
                outerBottom = height - outerMargin,
                accentColor = accentColor,
                tintColor = tintColor,
                inkColor = inkColor,
                subtleColor = subtleColor,
                fonts = fonts
            )
        }

        // 5. Main Body Header
        val headerBottomY = drawMainHeader(
            canvas = canvas,
            receipt = receipt,
            left = mainLeft,
            right = mainRight,
            top = topY,
            accentColor = accentColor,
            inkColor = inkColor,
            subtleColor = subtleColor,
            fonts = fonts
        )

        // 6. Main Form Rows
        val labelX = mainLeft
        val colonX = mainLeft + 116f
        val valueX = mainLeft + 128f
        val valueWidth = (mainRight - valueX).toInt().coerceAtLeast(120)

        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = subtleColor
            textSize = 11.5f
            typeface = fonts.sansBold
        }
        val valuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            textSize = 13f
            typeface = fonts.sansBold
        }
        val dottedLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            alpha = 110
            style = Paint.Style.STROKE
            strokeWidth = 0.85f
            pathEffect = DashPathEffect(floatArrayOf(2.5f, 3f), 0f)
        }

        var cursorY = headerBottomY + 18f

        // Row 1: Sudah terima dari
        canvas.drawText("Sudah terima dari", labelX, cursorY + 13f, labelPaint)
        canvas.drawText(":", colonX, cursorY + 13f, labelPaint)
        val payerLayout = buildStaticLayout(receipt.payerName.ifBlank { "-" }, valuePaint, valueWidth, 1)
        canvas.save()
        canvas.translate(valueX, cursorY)
        payerLayout.draw(canvas)
        canvas.restore()
        canvas.drawLine(valueX, cursorY + 18f, mainRight, cursorY + 18f, dottedLinePaint)

        cursorY += 34f

        // Row 2: Uang sejumlah (Terbilang inside shaded parallelogram ribbon box)
        canvas.drawText("Uang sejumlah", labelX, cursorY + 18f, labelPaint)
        canvas.drawText(":", colonX, cursorY + 18f, labelPaint)

        val terbilangText = "## ${receipt.amountInWords.ifBlank { "-" }} ##"
        val terbilangPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            textSize = 12f
            typeface = Typeface.create(fonts.serifBold, Typeface.BOLD_ITALIC)
        }
        val terbilangLayout = buildStaticLayout(terbilangText, terbilangPaint, (valueWidth - 26), 2)
        val ribbonHeight = maxOf(34f, terbilangLayout.height + 14f)
        val skew = 10f
        val ribbonPath = Path().apply {
            moveTo(valueX + skew, cursorY)
            lineTo(mainRight, cursorY)
            lineTo(mainRight - skew, cursorY + ribbonHeight)
            lineTo(valueX, cursorY + ribbonHeight)
            close()
        }
        val ribbonFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tintColor
            style = Paint.Style.FILL
        }
        val ribbonBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            alpha = 160
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        canvas.drawPath(ribbonPath, ribbonFill)
        canvas.drawPath(ribbonPath, ribbonBorder)

        canvas.save()
        canvas.translate(valueX + 14f, cursorY + (ribbonHeight - terbilangLayout.height) / 2f)
        terbilangLayout.draw(canvas)
        canvas.restore()

        cursorY += ribbonHeight + 16f

        // Row 3: Untuk pembayaran (with ruled dotted lines)
        canvas.drawText("Untuk pembayaran", labelX, cursorY + 13f, labelPaint)
        canvas.drawText(":", colonX, cursorY + 13f, labelPaint)
        val paymentPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            textSize = 12f
            typeface = fonts.sansRegular
        }
        val paymentLayout = buildStaticLayout(receipt.paymentFor.ifBlank { "-" }, paymentPaint, valueWidth, 3)
        canvas.save()
        canvas.translate(valueX, cursorY)
        paymentLayout.draw(canvas)
        canvas.restore()

        val lineCount = maxOf(2, paymentLayout.lineCount.coerceAtMost(3))
        val lineStep = 17f
        for (i in 0 until lineCount) {
            val ly = cursorY + (i + 1) * lineStep
            canvas.drawLine(valueX, ly, mainRight, ly, dottedLinePaint)
        }

        // 7. Bottom Row: Nominal Slanted Box (left) + Date, Materai, Signature (right)
        val footerTopY = (bottomY - 116f).coerceAtLeast(cursorY + lineCount * lineStep + 14f)

        // Slanted Nominal Box on bottom left
        val boxTop = footerTopY + 34f
        val boxHeight = 46f
        val boxLeft = mainLeft
        val boxWidth = ((mainRight - mainLeft) * 0.44f).coerceIn(190f, 250f)
        val boxSkew = 12f

        val nominalPath = Path().apply {
            moveTo(boxLeft + boxSkew, boxTop)
            lineTo(boxLeft + boxWidth, boxTop)
            lineTo(boxLeft + boxWidth - boxSkew, boxTop + boxHeight)
            lineTo(boxLeft, boxTop + boxHeight)
            close()
        }
        val nominalFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tintColor
            style = Paint.Style.FILL
        }
        val nominalBorderOuter = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        val nominalBorderInner = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            alpha = 140
            style = Paint.Style.STROKE
            strokeWidth = 0.7f
        }
        canvas.drawPath(nominalPath, nominalFill)
        canvas.drawPath(nominalPath, nominalBorderOuter)

        // Decorative security bars on nominal box left edge
        val hatchPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            alpha = 90
            strokeWidth = 1.2f
        }
        for (i in 0..4) {
            val hx = boxLeft + 8f + i * 4f
            canvas.drawLine(hx + 6f, boxTop + 5f, hx, boxTop + boxHeight - 5f, hatchPaint)
        }

        val nominalTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            textSize = 15.5f
            typeface = fonts.monoBold
            textAlign = Paint.Align.CENTER
        }
        val formattedNominal = TerbilangFormatter.formatRupiah(receipt.amount)
        // Shrink font slightly if nominal is very long (hundreds of billions)
        if (formattedNominal.length > 16) {
            nominalTextPaint.textSize = 12.5f
        } else if (formattedNominal.length > 13) {
            nominalTextPaint.textSize = 14f
        }
        val textCenterY = boxTop + boxHeight / 2f - (nominalTextPaint.descent() + nominalTextPaint.ascent()) / 2f
        canvas.drawText(formattedNominal, boxLeft + boxWidth / 2f + 6f, textCenterY, nominalTextPaint)

        // Thin horizontal accent lines above/below nominal box label
        val tagLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = subtleColor
            textSize = 9.5f
            typeface = fonts.sansBold
        }
        canvas.drawText("JUMLAH NOMINAL", boxLeft + boxSkew, boxTop - 6f, tagLabelPaint)

        // Right Bottom: City/Date + Materai + Signature
        val sigAreaWidth = 220f
        val sigCenterX = mainRight - 90f
        val dateText = "${receipt.city.ifBlank { "Jakarta" }}, ${receipt.receiptDate}"
        val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            textSize = 11f
            typeface = fonts.sansRegular
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(dateText, sigCenterX, footerTopY + 12f, datePaint)

        // Optional Materai Rp 10.000 Box positioned nicely to the left of signature
        if (receipt.showMaterai) {
            val matLeft = mainRight - sigAreaWidth - 22f
            val matTop = footerTopY + 32f
            val matW = 66f
            val matH = 44f
            val matRect = RectF(matLeft, matTop, matLeft + matW, matTop + matH)
            val matPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentColor
                alpha = 150
                style = Paint.Style.STROKE
                strokeWidth = 0.9f
                pathEffect = DashPathEffect(floatArrayOf(3f, 2.5f), 0f)
            }
            canvas.drawRect(matRect, matPaint)
            val matTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = subtleColor
                textSize = 7.5f
                typeface = fonts.sansBold
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("MATERAI", matRect.centerX(), matTop + 16f, matTextPaint)
            canvas.drawText("TEMPEL", matRect.centerX(), matTop + 25f, matTextPaint)
            canvas.drawText("Rp 10.000", matRect.centerX(), matTop + 36f, matTextPaint)
        }

        // Signature strokes
        val strokes = SignatureCodec.decode(receipt.signatureData)
        val sigZoneRect = RectF(
            sigCenterX - 68f,
            footerTopY + 20f,
            sigCenterX + 68f,
            footerTopY + 78f
        )
        if (strokes.isNotEmpty()) {
            val sigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = inkColor
                style = Paint.Style.STROKE
                strokeWidth = 2.0f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            strokes.forEach { stroke ->
                if (stroke.size == 1) {
                    val px = sigZoneRect.left + stroke[0].first * sigZoneRect.width()
                    val py = sigZoneRect.top + stroke[0].second * sigZoneRect.height()
                    canvas.drawPoint(px, py, sigPaint)
                } else if (stroke.size > 1) {
                    val path = Path()
                    stroke.forEachIndexed { idx, pt ->
                        val px = sigZoneRect.left + pt.first * sigZoneRect.width()
                        val py = sigZoneRect.top + pt.second * sigZoneRect.height()
                        if (idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
                    }
                    canvas.drawPath(path, sigPaint)
                }
            }
        }

        // Recipient Name & Role
        val nameY = bottomY - 14f
        val nameText = "( ${receipt.recipientName.ifBlank { "......................." }} )"
        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            textSize = 11.5f
            typeface = fonts.sansBold
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(nameText, sigCenterX, nameY, namePaint)
        val sigLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            strokeWidth = 0.9f
        }
        canvas.drawLine(sigCenterX - 74f, nameY - 13f, sigCenterX + 74f, nameY - 13f, sigLinePaint)

        if (receipt.recipientRole.isNotBlank()) {
            val rolePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = subtleColor
                textSize = 9.5f
                typeface = fonts.sansRegular
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(receipt.recipientRole, sigCenterX, nameY + 11f, rolePaint)
        }
    }

    private fun drawStubSection(
        canvas: Canvas,
        receipt: Kuitansi,
        left: Float,
        right: Float,
        top: Float,
        bottom: Float,
        dividerX: Float,
        outerTop: Float,
        outerBottom: Float,
        accentColor: Int,
        tintColor: Int,
        inkColor: Int,
        subtleColor: Int,
        fonts: FontPack,
    ) {
        // Perforated vertical tear line
        val perfPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            alpha = 160
            style = Paint.Style.STROKE
            strokeWidth = 1.2f
            pathEffect = DashPathEffect(floatArrayOf(4f, 4f), 0f)
        }
        canvas.drawLine(dividerX, outerTop + 6f, dividerX, outerBottom - 6f, perfPaint)

        // Small notch dots at top & bottom of tear line
        val notchPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            style = Paint.Style.FILL
        }
        canvas.drawCircle(dividerX, outerTop, 3f, notchPaint)
        canvas.drawCircle(dividerX, outerBottom, 3f, notchPaint)

        val stubWidth = (right - left).toInt().coerceAtLeast(80)
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            textSize = 11f
            typeface = fonts.serifBold
        }
        canvas.drawText("KUITANSI (ARSIP)", left, top + 12f, headerPaint)

        val monoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            textSize = 9.5f
            typeface = fonts.monoBold
        }
        canvas.drawText("No. ${receipt.receiptNumber}", left, top + 27f, monoPaint)

        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            alpha = 120
            strokeWidth = 0.8f
        }
        canvas.drawLine(left, top + 34f, right, top + 34f, dividerPaint)

        val stubLabelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = subtleColor
            textSize = 8.5f
            typeface = fonts.sansBold
        }
        val stubValPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            textSize = 9.5f
            typeface = fonts.sansRegular
        }

        var y = top + 48f
        canvas.drawText("Telah terima dari:", left, y, stubLabelPaint)
        y += 4f
        val payerLayout = buildStaticLayout(receipt.payerName.ifBlank { "-" }, stubValPaint, stubWidth, 2)
        canvas.save()
        canvas.translate(left, y)
        payerLayout.draw(canvas)
        canvas.restore()
        y += payerLayout.height + 12f

        canvas.drawText("Untuk pembayaran:", left, y, stubLabelPaint)
        y += 4f
        val forLayout = buildStaticLayout(receipt.paymentFor.ifBlank { "-" }, stubValPaint, stubWidth, 4)
        canvas.save()
        canvas.translate(left, y)
        forLayout.draw(canvas)
        canvas.restore()
        y += forLayout.height + 12f

        canvas.drawText("Tanggal:", left, y, stubLabelPaint)
        y += 4f
        val dateLayout = buildStaticLayout(receipt.receiptDate, stubValPaint, stubWidth, 1)
        canvas.save()
        canvas.translate(left, y)
        dateLayout.draw(canvas)
        canvas.restore()

        // Bottom stub nominal box
        val stubBoxTop = bottom - 42f
        val stubBoxRect = RectF(left, stubBoxTop, right, stubBoxTop + 34f)
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tintColor
            style = Paint.Style.FILL
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            style = Paint.Style.STROKE
            strokeWidth = 1.2f
        }
        canvas.drawRoundRect(stubBoxRect, 4f, 4f, fillPaint)
        canvas.drawRoundRect(stubBoxRect, 4f, 4f, strokePaint)

        val stubNominalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            textSize = 10.5f
            typeface = fonts.monoBold
            textAlign = Paint.Align.CENTER
        }
        val text = TerbilangFormatter.formatRupiah(receipt.amount)
        if (text.length > 15) stubNominalPaint.textSize = 9f
        val textY = stubBoxRect.centerY() - (stubNominalPaint.descent() + stubNominalPaint.ascent()) / 2f
        canvas.drawText(text, stubBoxRect.centerX(), textY, stubNominalPaint)
    }

    private fun drawMainHeader(
        canvas: Canvas,
        receipt: Kuitansi,
        left: Float,
        right: Float,
        top: Float,
        accentColor: Int,
        inkColor: Int,
        subtleColor: Int,
        fonts: FontPack,
    ): Float {
        // Left: Kop Usaha or Official subtitle
        val issuerTitle = receipt.issuerHeader.ifBlank { "BUKTI PEMBAYARAN RESMI" }
        val issuerSub = receipt.issuerSubHeader.ifBlank { "Dokumen Transaksi Sah" }

        val issuerWidth = ((right - left) * 0.54f).toInt().coerceAtLeast(140)
        val kopPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            textSize = 13f
            typeface = fonts.sansBold
        }
        val kopSubPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = subtleColor
            textSize = 9f
            typeface = fonts.sansRegular
        }
        val kopLayout = buildStaticLayout(issuerTitle, kopPaint, issuerWidth, 1)
        canvas.save()
        canvas.translate(left, top)
        kopLayout.draw(canvas)
        canvas.restore()

        val subLayout = buildStaticLayout(issuerSub, kopSubPaint, issuerWidth, 2)
        canvas.save()
        canvas.translate(left, top + kopLayout.height + 2f)
        subLayout.draw(canvas)
        canvas.restore()

        // Right: KUITANSI title + No.
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            textSize = 23f
            typeface = fonts.serifBold
            letterSpacing = 0.14f
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("KUITANSI", right, top + 20f, titlePaint)

        // Double underline under KUITANSI
        val titleWidth = titlePaint.measureText("KUITANSI")
        val underlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            strokeWidth = 1.6f
        }
        canvas.drawLine(right - titleWidth, top + 25f, right, top + 25f, underlinePaint)
        underlinePaint.strokeWidth = 0.7f
        canvas.drawLine(right - titleWidth, top + 28f, right, top + 28f, underlinePaint)

        val noPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            textSize = 10.5f
            typeface = fonts.monoBold
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("No. : ${receipt.receiptNumber}", right, top + 44f, noPaint)

        val bottomOfHeader = top + maxOf(kopLayout.height + subLayout.height + 10f, 52f)
        val headerRulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            alpha = 180
            strokeWidth = 1.3f
        }
        canvas.drawLine(left, bottomOfHeader, right, bottomOfHeader, headerRulePaint)
        return bottomOfHeader
    }

    private fun drawSecurityWatermark(
        canvas: Canvas,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        accentColor: Int,
        serifFont: Typeface,
    ) {
        canvas.save()
        canvas.clipRect(left, top, right, bottom)
        val watermarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            alpha = 13
            textSize = 26f
            typeface = serifFont
            letterSpacing = 0.2f
        }
        canvas.rotate(-22f, (left + right) / 2f, (top + bottom) / 2f)
        var wy = top - 80f
        while (wy < bottom + 140f) {
            var wx = left - 120f
            while (wx < right + 140f) {
                canvas.drawText("KUITANSI ASLI", wx, wy, watermarkPaint)
                wx += 230f
            }
            wy += 72f
        }
        canvas.restore()
    }

    private fun buildStaticLayout(
        text: String,
        paint: TextPaint,
        width: Int,
        maxLines: Int,
    ): StaticLayout {
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, width.coerceAtLeast(1))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 1.1f)
            .setMaxLines(maxLines)
            .build()
    }
}
