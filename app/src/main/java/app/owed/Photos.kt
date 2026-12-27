package app.owed

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.LruCache
import androidx.compose.runtime.mutableIntStateOf
import android.media.ExifInterface
import java.io.File

/**
 * People's photos: small square JPEGs inside the app's private storage only
 * (files/photos/<person id>.jpg). Never in the gallery, never uploaded; part of backups;
 * removed by "Erase all data" with everything else.
 */
object Photos {
    const val SIZE = 384

    /** Bumped on every change, so pictures on screen refresh. */
    val revision = mutableIntStateOf(0)
    private val cache = LruCache<Long, Bitmap>(48)

    private fun dir(ctx: Context) = File(ctx.filesDir, "photos").apply { mkdirs() }
    private fun file(ctx: Context, id: Long) = File(dir(ctx), "$id.jpg")

    fun has(ctx: Context, id: Long) = file(ctx, id).exists()

    fun load(ctx: Context, id: Long): Bitmap? {
        cache.get(id)?.let { return it }
        val f = file(ctx, id)
        if (!f.exists()) return null
        return BitmapFactory.decodeFile(f.path)?.also { cache.put(id, it) }
    }

    /** Reads a picture from the camera, gallery or a contact, upright and scaled down for cropping. */
    fun decode(ctx: Context, uri: Uri, max: Int = 1600): Bitmap? = runCatching {
        val r = ctx.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        r.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= max || bounds.outHeight / (sample * 2) >= max) sample *= 2
        val bmp = r.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
            ?: return@runCatching null
        val turn = r.openInputStream(uri)?.use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f
        if (turn == 0f) bmp else Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(turn) }, true)
    }.getOrNull()

    /** Saves the chosen square of [src] (in its own pixels) as this person's photo. */
    fun save(ctx: Context, id: Long, src: Bitmap, left: Int, top: Int, side: Int) {
        val s = side.coerceAtMost(minOf(src.width, src.height)).coerceAtLeast(1)
        val x = left.coerceIn(0, src.width - s)
        val y = top.coerceIn(0, src.height - s)
        val square = Bitmap.createScaledBitmap(Bitmap.createBitmap(src, x, y, s, s), SIZE, SIZE, true)
        file(ctx, id).outputStream().use { square.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        cache.put(id, square)
        bump()
    }

    /** Tells the screens a photo changed (on the main thread, wherever the change happened). */
    private fun bump() = android.os.Handler(android.os.Looper.getMainLooper()).post { revision.intValue++ }

    fun delete(ctx: Context, id: Long) {
        file(ctx, id).delete()
        cache.remove(id)
        bump()
    }

    fun all(ctx: Context): Map<Long, ByteArray> =
        dir(ctx).listFiles().orEmpty().mapNotNull { f -> f.nameWithoutExtension.toLongOrNull()?.let { it to f.readBytes() } }.toMap()

    /** After a restore: the photos are exactly those in the backup. */
    fun replaceAll(ctx: Context, photos: Map<Long, ByteArray>) {
        clear(ctx)
        photos.forEach { (id, bytes) -> file(ctx, id).writeBytes(bytes) }
        bump()
    }

    /** Removes photos of people who no longer exist (after the undo time has passed). */
    fun prune(ctx: Context, peopleIds: Set<Long>) {
        dir(ctx).listFiles().orEmpty().forEach { f ->
            val id = f.nameWithoutExtension.toLongOrNull()
            if (id == null || id !in peopleIds) { f.delete(); id?.let { cache.remove(it) } }
        }
    }

    fun clear(ctx: Context) {
        dir(ctx).deleteRecursively()
        cache.evictAll()
    }
}

/**
 * Receipt pictures for group expenses: files/receipts/<expense id>.jpg, at most 1600 px on the
 * long side, in the app's private storage only. Part of backups, removed by "Erase all data".
 */
object Receipts {
    private const val MAX = 1600

    /** Receipt keys: group expenses use their own id; income/expenses and debts get their own ranges. */
    fun txnKey(id: Long) = -id
    fun debtKey(id: Long) = DEBT_BASE + id
    const val DEBT_BASE = 1_000_000_000_000L

    /** Bumped on every change, so pictures on screen refresh. */
    val revision = mutableIntStateOf(0)

    private fun dir(ctx: Context) = File(ctx.filesDir, "receipts").apply { mkdirs() }
    private fun file(ctx: Context, id: Long) = File(dir(ctx), "$id.jpg")
    private fun bump() = android.os.Handler(android.os.Looper.getMainLooper()).post { revision.intValue++ }

    fun has(ctx: Context, id: Long) = file(ctx, id).exists()

    /** The receipt, scaled down to about [max] px (a thumbnail, or full size for the viewer). */
    fun load(ctx: Context, id: Long, max: Int = MAX): Bitmap? = runCatching {
        val f = file(ctx, id)
        if (!f.exists()) return@runCatching null
        val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, b)
        var sample = 1
        while (b.outWidth / (sample * 2) >= max && b.outHeight / (sample * 2) >= max) sample *= 2
        BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }.getOrNull()

    /** A picture from the camera or gallery, upright, scaled and compressed, ready to keep. */
    fun encode(ctx: Context, uri: Uri): ByteArray? {
        val bmp = Photos.decode(ctx, uri, MAX) ?: return null
        val scale = MAX.toFloat() / maxOf(bmp.width, bmp.height)
        val fit = if (scale < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true) else bmp
        return java.io.ByteArrayOutputStream().also { fit.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
    }

    fun write(ctx: Context, id: Long, bytes: ByteArray) { file(ctx, id).writeBytes(bytes); bump() }
    fun delete(ctx: Context, id: Long) { file(ctx, id).delete(); bump() }

    fun all(ctx: Context): Map<Long, ByteArray> =
        dir(ctx).listFiles().orEmpty().mapNotNull { f -> f.nameWithoutExtension.toLongOrNull()?.let { it to f.readBytes() } }.toMap()

    /** After a restore: the receipts are exactly those in the backup. */
    fun replaceAll(ctx: Context, items: Map<Long, ByteArray>) {
        clear(ctx)
        items.forEach { (id, bytes) -> file(ctx, id).writeBytes(bytes) }
        bump()
    }

    /** Removes receipts of expenses that no longer exist (after the undo time has passed). */
    fun prune(ctx: Context, expenseIds: Set<Long>) {
        dir(ctx).listFiles().orEmpty().forEach { f ->
            val id = f.nameWithoutExtension.toLongOrNull()
            if (id == null || id !in expenseIds) f.delete()
        }
    }

    fun clear(ctx: Context) { dir(ctx).deleteRecursively(); bump() }
}
