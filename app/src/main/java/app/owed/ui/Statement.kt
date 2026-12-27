package app.owed.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import app.owed.R
import app.owed.data.Money
import app.owed.data.PersonUi
import app.owed.data.millisToEpochDay
import app.owed.security.AppLock
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * A clean picture of what is open with one person (amounts, dates, repayments), drawn on the
 * phone and handed to the share sheet. Nothing leaves the phone unless you send it.
 */
object Statement {
    private const val W = 1080

    fun share(ctx: Context, p: PersonUi) = sendPng(ctx, draw(ctx, p), "kerma-statement.png")

    /** The same statement as a one-page PDF (for clients and accountants). */
    fun sharePdf(ctx: Context, p: PersonUi) {
        val bmp = draw(ctx, p)
        val doc = android.graphics.pdf.PdfDocument()
        // A4 at 72 dpi; the picture fills the width with a margin
        val pageW = 595; val margin = 36
        val scale = (pageW - 2 * margin).toFloat() / bmp.width
        val pageH = maxOf(842, (bmp.height * scale).toInt() + 2 * margin)
        val page = doc.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(pageW, pageH, 1).create())
        page.canvas.translate(margin.toFloat(), margin.toFloat())
        page.canvas.scale(scale, scale)
        page.canvas.drawBitmap(bmp, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        doc.finishPage(page)
        val file = File(shareDir(ctx), "kerma-statement.pdf")
        file.outputStream().use { doc.writeTo(it) }
        doc.close()
        send(ctx, file, "application/pdf")
    }

    /** A group's "who pays whom" as a picture for the group chat. */
    fun shareGroup(ctx: Context, g: app.owed.data.GroupUi, nameOf: (Long) -> String) = sendPng(ctx, drawGroup(ctx, g, nameOf), "kerma-group.png")

    private fun shareDir(ctx: Context) = File(ctx.cacheDir, "share").apply { mkdirs(); listFiles()?.forEach { it.delete() } }

    private fun sendPng(ctx: Context, bmp: Bitmap, name: String) {
        val file = File(shareDir(ctx), name)
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        send(ctx, file, "image/png")
    }

    private fun send(ctx: Context, file: File, type: String) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            this.type = type
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        AppLock.expectReturn()
        runCatching { ctx.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }
            .onFailure { AppLock.cancelReturn() }
    }

    fun drawGroup(ctx: Context, g: app.owed.data.GroupUi, nameOf: (Long) -> String): Bitmap {
        val r = ctx.resources
        val locale = r.configuration.locales[0]
        fun money(c: Long) = Money.format(c, g.group.currency, locale)
        val semi = ResourcesCompat.getFont(ctx, R.font.inter_semibold) ?: Typeface.DEFAULT_BOLD
        val bold = ResourcesCompat.getFont(ctx, R.font.inter_bold) ?: Typeface.DEFAULT_BOLD
        val regular = ResourcesCompat.getFont(ctx, R.font.inter_regular) ?: Typeface.DEFAULT
        fun paint(tf: Typeface, size: Float, color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = tf; textSize = size; this.color = color }
        val ink = 0xFF111113.toInt(); val grey = 0xFF8A8F8C.toInt(); val green = 0xFF24A148.toInt(); val red = 0xFFE5352B.toInt()
        val rows = g.transfers
        val rowH = 120
        val height = 470 + maxOf(1, rows.size) * rowH + 150
        val bmp = Bitmap.createBitmap(W, height, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        cv.drawRect(0f, 0f, W.toFloat(), height.toFloat(), Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, height.toFloat(), 0xFFE6F4EC.toInt(), 0xFFF4F6F5.toInt(), Shader.TileMode.CLAMP)
        })
        cv.drawRoundRect(RectF(48f, 48f, W - 48f, height - 48f), 48f, 48f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt(); setShadowLayer(24f, 0f, 8f, 0x220EA371) })
        val tile = RectF(96f, 96f, 168f, 168f)
        android.graphics.BitmapFactory.decodeResource(r, R.drawable.kerma_mark)?.let { mark ->
            cv.save(); cv.clipPath(android.graphics.Path().apply { addRoundRect(tile, 16f, 16f, android.graphics.Path.Direction.CW) })
            cv.drawBitmap(mark, null, tile, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)); cv.restore()
        }
        cv.drawText("Kerma", 188f, 148f, paint(bold, 44f, ink))
        cv.drawText(g.group.name.take(30), 96f, 260f, paint(bold, 56f, ink))
        cv.drawText(r.getString(R.string.group_share_total, money(g.total)), 96f, 320f, paint(regular, 32f, grey))
        cv.drawText(r.getString(R.string.group_settle_up), 96f, 410f, paint(semi, 34f, grey))
        var y = 490f
        if (rows.isEmpty()) {
            cv.drawText(r.getString(R.string.group_all_settled), 96f, y, paint(semi, 40f, green))
        }
        val amountPaint = paint(bold, 42f, ink).apply { textAlign = Paint.Align.RIGHT }
        rows.forEach { t ->
            cv.drawText(nameOf(t.from).take(16), 96f, y, paint(semi, 40f, red))
            val fromW = paint(semi, 40f, red).measureText(nameOf(t.from).take(16))
            cv.drawText("  →  ", 96f + fromW, y, paint(regular, 40f, grey))
            val arrowW = paint(regular, 40f, grey).measureText("  →  ")
            cv.drawText(nameOf(t.to).take(16), 96f + fromW + arrowW, y, paint(semi, 40f, green))
            cv.drawText(money(t.cents), W - 96f, y, amountPaint)
            y += rowH
        }
        cv.drawText(r.getString(R.string.statement_footer), 96f, height - 96f, paint(regular, 26f, grey))
        return bmp
    }

    fun draw(ctx: Context, p: PersonUi): Bitmap {
        val r = ctx.resources
        val locale = r.configuration.locales[0]
        val dates = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
        fun day(d: Long) = LocalDate.ofEpochDay(d).format(dates)
        fun money(c: Long, cur: String) = Money.format(c, cur, locale)
        val semi = ResourcesCompat.getFont(ctx, R.font.inter_semibold) ?: Typeface.DEFAULT_BOLD
        val bold = ResourcesCompat.getFont(ctx, R.font.inter_bold) ?: Typeface.DEFAULT_BOLD
        val regular = ResourcesCompat.getFont(ctx, R.font.inter_regular) ?: Typeface.DEFAULT
        fun paint(tf: Typeface, size: Float, color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = tf; textSize = size; this.color = color }

        val green = 0xFF0EA371.toInt()
        val ink = 0xFF111113.toInt()
        val grey = 0xFF8A8F8C.toInt()
        val accent = if (p.theyOweMe) 0xFF24A148.toInt() else 0xFFE5352B.toInt()
        val open = p.open
        val rowH = 150
        val height = 520 + open.size * rowH + 170

        val bmp = Bitmap.createBitmap(W, height, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        // page with a faint mint wash, then a white card
        cv.drawRect(0f, 0f, W.toFloat(), height.toFloat(), Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, height.toFloat(), 0xFFE6F4EC.toInt(), 0xFFF4F6F5.toInt(), Shader.TileMode.CLAMP)
        })
        val card = RectF(48f, 48f, W - 48f, height - 48f)
        cv.drawRoundRect(card, 48f, 48f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt(); setShadowLayer(24f, 0f, 8f, 0x220EA371) })

        // brand row: the K tile + "Kerma", date on the right
        val tile = RectF(96f, 96f, 168f, 168f)
        android.graphics.BitmapFactory.decodeResource(r, R.drawable.kerma_mark)?.let { mark ->
            cv.save()
            cv.clipPath(android.graphics.Path().apply { addRoundRect(tile, 16f, 16f, android.graphics.Path.Direction.CW) })
            cv.drawBitmap(mark, null, tile, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            cv.restore()
        }
        cv.drawText("Kerma", 188f, 148f, paint(bold, 44f, ink))
        val today = paint(regular, 30f, grey).apply { textAlign = Paint.Align.RIGHT }
        cv.drawText(day(LocalDate.now().toEpochDay()), W - 96f, 146f, today)

        // who and how much
        cv.drawText(r.getString(R.string.statement_title, p.person.name), 96f, 260f, paint(semi, 40f, grey))
        val total = p.remaining.entries.joinToString("  ·  ") { money(it.value, it.key) }
        val line = if (p.theyOweMe) r.getString(R.string.balance_they_owe, total) else r.getString(R.string.you_owe, total)
        cv.drawText(line, 96f, 340f, paint(bold, 58f, accent))
        cv.drawLine(96f, 400f, W - 96f, 400f, Paint().apply { color = 0x1F000000; strokeWidth = 2f })

        // one row per open debt
        var y = 470f
        val amountPaint = paint(semi, 38f, ink).apply { textAlign = Paint.Align.RIGHT }
        open.sortedBy { it.debt.createdAt }.forEach { d ->
            val title = d.debt.title.ifBlank { r.getString(R.string.untitled) }
            cv.drawText(title.take(32), 96f, y, paint(semi, 38f, ink))
            cv.drawText(money(d.remaining, d.debt.currency), W - 96f, y, amountPaint)
            val sub = buildList {
                add(day(millisToEpochDay(d.debt.createdAt)))
                d.debt.dueDate?.let { add(r.getString(R.string.statement_due, day(it))) }
                if (d.paid > 0) add(r.getString(R.string.statement_repaid, money(d.paid, d.debt.currency), money(d.debt.amountCents, d.debt.currency)))
            }.joinToString("  ·  ")
            cv.drawText(sub.take(70), 96f, y + 48f, paint(regular, 28f, grey))
            y += rowH
        }
        cv.drawText(r.getString(R.string.statement_footer), 96f, height - 96f, paint(regular, 26f, grey))
        return bmp
    }
}
