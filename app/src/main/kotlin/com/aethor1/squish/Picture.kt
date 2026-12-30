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
private const val HEIGHT = 1680
private const val EDGE = 90f

fun drawPicture(context: Context, skin: Skin, year: Int, days: Map<LocalDate, Day>): Bitmap {
    val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(skin.mat)
    val words = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = ResourcesCompat.getFont(context, R.font.bricolage) ?: Typeface.DEFAULT_BOLD
        color = skin.text
        textSize = 120f
    }
    canvas.drawText("$year", EDGE - 6, 170f, words)
    words.textSize = 44f
    words.color = skin.quiet
    words.textAlign = Paint.Align.RIGHT
    canvas.drawText("Squish", WIDTH - EDGE, 170f, words)
    canvas.translate(EDGE, 240f)
    TilePainter(skin).board(canvas, BoardLayout(WIDTH - EDGE * 2, HEIGHT - 240f - EDGE, 9f), year, days, null)
    return bitmap
}

fun drawRecap(context: Context, skin: Skin, recap: Recap, lines: List<String>): Bitmap {
    val bitmap = Bitmap.createBitmap(WIDTH, 1920, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(skin.mat)
    val words = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = ResourcesCompat.getFont(context, R.font.bricolage) ?: Typeface.DEFAULT_BOLD
        color = skin.quiet
        textSize = 48f
    }
    canvas.drawText("My ${recap.year}", EDGE, 170f, words)
    words.color = skin.text
    words.textSize = 100f
    while (words.measureText(recap.title) > WIDTH - EDGE * 2) words.textSize -= 2f
    canvas.drawText(recap.title, EDGE - 4, 285f, words)
    words.textSize = 46f
    lines.forEachIndexed { i, line -> canvas.drawText(line, EDGE, 385f + i * 66f, words) }
    val top = 385f + lines.size * 66f
    canvas.drawText("Squish", WIDTH - EDGE - words.measureText("Squish"), 1920f - 60f, words.apply { color = skin.quiet })
    canvas.translate(EDGE, top)
    TilePainter(skin).board(canvas, BoardLayout(WIDTH - EDGE * 2, 1920f - 140f - top, 9f), recap.year, recap.days, null)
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
