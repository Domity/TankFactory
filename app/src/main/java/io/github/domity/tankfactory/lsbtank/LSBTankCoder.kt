package io.github.domity.tankfactory.lsbtank

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import io.github.domity.tankfactory.ui.components.toArgb
import java.io.ByteArrayOutputStream
import kotlin.math.sqrt

object LsbTankCoder {
    init {
        System.loadLibrary("tankfactory")
    }

    private external fun embed(tank: Bitmap, payload: ByteArray, compress: Int)

    private external fun extract(tank: Bitmap): ByteArray?

    fun encode(cover: Bitmap, hidden: Bitmap, compress: Int): Bitmap {
        val payload = ByteArrayOutputStream().also {
            hidden.compress(Bitmap.CompressFormat.WEBP_LOSSLESS, 100, it)
        }.toByteArray()
        val capacity = (payload.size.toLong() * 8 / compress).toFloat()
        val available = (cover.width.toLong() * cover.height * 3).toFloat()
        val zoom = sqrt(capacity / available * if (compress >= 6) 1.05f else 1.01f)
        val tank = Bitmap.createScaledBitmap(
            cover, (cover.width * zoom).toInt(), (cover.height * zoom).toInt(), true
        )
        embed(tank, payload, compress)
        return tank
    }

    fun decode(tank: Bitmap): Bitmap? =
        extract(tank)?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }?.toArgb()
}
