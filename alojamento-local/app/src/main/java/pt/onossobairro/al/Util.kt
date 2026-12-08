package pt.onossobairro.al

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Base64
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream
import java.text.NumberFormat
import java.util.Locale

private val PT = Locale.forLanguageTag("pt-PT")

fun euro(v: Double?): String {
    if (v == null) return "—"
    val nf = NumberFormat.getNumberInstance(PT)
    nf.minimumFractionDigits = 2
    nf.maximumFractionDigits = 2
    return nf.format(v) + " €"
}

/** Número para mostrar num campo de texto (vírgula decimal, sem separador de milhares). */
fun fmtNum(v: Double?): String {
    if (v == null) return ""
    val r = Math.round(v * 10000) / 10000.0
    val s = if (r == Math.floor(r) && Math.abs(r) < 1e15) r.toLong().toString() else r.toString()
    return s.replace('.', ',')
}

/** Lê "12,5", "12.5", "1 234,56 €" → 12.5 / 1234.56. Vazio → null. */
fun parseNum(s: String): Double? {
    var t = s.trim().replace("€", "").replace("%", "").replace(" ", "").replace(" ", "")
    if (t.isEmpty()) return null
    if (t.contains(',')) t = t.replace(".", "").replace(',', '.')
    return t.toDoubleOrNull()
}

/** Foto reduzida (máx. 1600 px, JPEG 85 %) em base64, rodada de acordo com o EXIF. */
fun fotoBase64(ctx: Context, uri: Uri, maxLado: Int = 1600): String {
    val cr = ctx.contentResolver
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    cr.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, opts) }
    var sample = 1
    while (opts.outWidth / (sample * 2) >= maxLado || opts.outHeight / (sample * 2) >= maxLado) sample *= 2
    val bmp0 = cr.openInputStream(uri).use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: throw IllegalStateException("Não consegui abrir a foto.")
    val rot = try {
        cr.openInputStream(uri).use { ExifInterface(it!!) }.let {
            when (it.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }
    } catch (e: Exception) { 0f }
    var bmp = bmp0
    val maior = maxOf(bmp.width, bmp.height)
    if (maior > maxLado) {
        val f = maxLado.toFloat() / maior
        bmp = Bitmap.createScaledBitmap(bmp, (bmp.width * f).toInt(), (bmp.height * f).toInt(), true)
    }
    if (rot != 0f) {
        bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(rot) }, true)
    }
    val out = ByteArrayOutputStream()
    bmp.compress(Bitmap.CompressFormat.JPEG, 85, out)
    return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
}

/** Ficheiro (PDF ou imagem) em base64, com o tipo. Fotos são reduzidas. */
fun ficheiroBase64(ctx: Context, uri: Uri): Pair<String, String> {
    val mime = ctx.contentResolver.getType(uri) ?: "application/pdf"
    if (mime.startsWith("image/")) return fotoBase64(ctx, uri, 2400) to "image/jpeg"
    val bytes = ctx.contentResolver.openInputStream(uri).use { it!!.readBytes() }
    if (bytes.size > 20 * 1024 * 1024) throw IllegalStateException("O ficheiro é demasiado grande (máx. 20 MB).")
    return Base64.encodeToString(bytes, Base64.NO_WRAP) to mime
}
