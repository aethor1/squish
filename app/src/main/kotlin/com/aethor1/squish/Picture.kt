package com.aethor1.squish

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import java.io.File
import java.io.IOException
import java.time.LocalDate

private const val WIDTH = 1080
private const val EDGE = 90f

fun drawPicture(context: Context, skin: Skin, year: Int, days: Map<LocalDate, Day>, title: String? = null, lines: List<String> = emptyList()): Bitmap {
    val height = if (title == null) 1680 else 1920
    val bitmap = Bitmap.createBitmap(WIDTH, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(skin.mat)
    val words = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = ResourcesCompat.getFont(context, R.font.bricolage) ?: Typeface.DEFAULT_BOLD
    }
    fun write(text: String, x: Float, y: Float, size: Float, color: Int) {
        words.textSize = size
        words.color = color
        canvas.drawText(text, x, y, words)
    }
    var top = 240f
    if (title == null) {
        write("$year", EDGE - 6, 170f, 120f, skin.text)
    } else {
        write("My $year", EDGE, 170f, 48f, skin.quiet)
        words.textSize = 100f
        while (words.measureText(title) > WIDTH - EDGE * 2) words.textSize -= 2f
        write(title, EDGE - 4, 285f, words.textSize, skin.text)
        lines.forEachIndexed { i, line -> write(line, EDGE, 385f + i * 66f, 46f, skin.text) }
        top = 385f + lines.size * 66f
    }
    words.textAlign = Paint.Align.RIGHT
    write("Squish", WIDTH - EDGE, if (title == null) 170f else height - 60f, 44f, skin.quiet)
    canvas.translate(EDGE, top)
    TilePainter(skin).board(canvas, BoardLayout(WIDTH - EDGE * 2, height - top - if (title == null) EDGE else 140f, 9f), year, days, null)
    return bitmap
}

fun sharePicture(context: Context, bitmap: Bitmap, year: Int): Intent {
    val folder = File(context.cacheDir, "shared").apply { mkdirs() }
    val file = File(folder, "squish-$year.png")
    file.outputStream().use { if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) throw IOException() }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND)
        .setType("image/png")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = android.content.ClipData.newRawUri(null, uri)
    return Intent.createChooser(send, "Share your $year")
}
