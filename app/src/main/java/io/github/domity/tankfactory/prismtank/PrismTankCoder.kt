package io.github.domity.tankfactory.prismtank

import android.graphics.Bitmap
import io.github.domity.tankfactory.R
import kotlin.math.round

data class PrismLevels(val low: Int = 24, val high: Int = 42, val reverse: Boolean = false)

data class PrismDecode(
    val lower: Int = 0,
    val upper: Int = 24,
    val contrast: Int = 0,
    val fillMode: PrismTankCoder.FillMode = PrismTankCoder.FillMode.NEIGHBOR_AVERAGE,
    val iterations: Int = 16,
)

object PrismTankCoder {
    init {
        System.loadLibrary("tankfactory")
    }

    enum class FillMode(val color: Int, val label: Int) {
        NEIGHBOR_AVERAGE(0xFF shl 24, R.string.prism_tank_fill_neighbor),
        BLACK(0xFF shl 24, R.string.prism_tank_fill_black),
        WHITE(-1, R.string.prism_tank_fill_white),
        TRANSPARENT(0, R.string.prism_tank_fill_transparent),
    }

    private external fun encode(cover: Bitmap, secret: Bitmap, output: Bitmap, tables: ByteArray)

    external fun decode(
        source: Bitmap,
        output: Bitmap,
        lower: Int,
        upper: Int,
        fill: Int,
        iterations: Int,
        table: ByteArray,
    )

    external fun createRenderer(width: Int, height: Int): Long

    external fun destroyRenderer(handle: Long)

    external fun render(
        handle: Long,
        source: Bitmap,
        output: Bitmap,
        left: Double,
        top: Double,
        scale: Double,
        version: Long,
        lower: Int,
        upper: Int,
        fill: Int,
        iterations: Int,
        table: ByteArray,
    )

    class Decoder(private val params: PrismDecode, private val version: Long) {
        private val iterations =
            if (params.fillMode == FillMode.NEIGHBOR_AVERAGE) params.iterations else 0
        private val table = ByteArray(256).also {
            val stretch = 255.0 / (params.upper - params.lower)
            val gain = 259.0 * (params.contrast + 255) / (255.0 * (259 - params.contrast))
            for (value in 0..255) {
                val stretched = round((value - params.lower) * stretch).coerceIn(0.0, 255.0)
                it[value] = round(gain * (stretched - 128) + 128).coerceIn(0.0, 255.0).toInt().toByte()
            }
        }

        fun next(params: PrismDecode) = Decoder(params, version + 1)

        fun decode(source: Bitmap, output: Bitmap) = decode(
            source, output, params.lower, params.upper, params.fillMode.color, iterations, table
        )

        fun render(handle: Long, source: Bitmap, output: Bitmap, left: Double, top: Double, scale: Double) =
            render(
                handle, source, output, left, top, scale, version,
                params.lower, params.upper, params.fillMode.color, iterations, table,
            )
    }

    fun encode(cover: Bitmap, secret: Bitmap, output: Bitmap, levels: PrismLevels) {
        val tables = ByteArray(512)
        val coverBase = if (levels.reverse) 0 else levels.high
        val secretBase = if (levels.reverse) 255 - levels.low else 0
        for (value in 0..255) {
            tables[value] = (coverBase + value * (255 - levels.high) / 255).toByte()
            tables[256 + value] = (secretBase + value * levels.low / 255).toByte()
        }
        encode(cover, secret, output, tables)
    }
}
