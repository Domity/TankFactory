package io.github.domity.tankfactory.miragetank

import android.graphics.Bitmap

data class MirageParams(
    val coverGain: Float = 1f,
    val innerGain: Float = 1f,
    val threshold: Float = 127f,
    val colorMode: Boolean = false,
    val innerScale: Float = 0.3f,
    val coverScale: Float = 0.2f,
    val innerDesat: Float = 0f,
    val coverDesat: Float = 0f,
    val innerWeight: Float = 0.7f,
)

object MirageTankCoder {
    init {
        System.loadLibrary("tankfactory")
    }

    private external fun encodeGray(
        cover: Bitmap,
        inner: Bitmap,
        output: Bitmap,
        coverGain: Float,
        innerGain: Float,
        threshold: Int,
    )

    private external fun encodeColor(
        cover: Bitmap,
        inner: Bitmap,
        output: Bitmap,
        innerScale: Float,
        coverScale: Float,
        innerDesat: Float,
        coverDesat: Float,
        innerWeight: Float,
    )

    fun encode(cover: Bitmap, inner: Bitmap, output: Bitmap, params: MirageParams) = with(params) {
        if (colorMode) {
            encodeColor(cover, inner, output, innerScale, coverScale, innerDesat, coverDesat, innerWeight)
        } else {
            encodeGray(cover, inner, output, coverGain, innerGain, threshold.toInt())
        }
    }
}
