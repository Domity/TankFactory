package io.github.domity.tankfactory.prismtank

import android.graphics.Bitmap
import kotlin.math.floor

object PrismTankCoder {

    init {
        System.loadLibrary("tankfactory")
    }

    enum class FillMode(val index: Int, val r: Int, val g: Int, val b: Int, val a: Int) {
        NEIGHBOR_AVERAGE(0, 0, 0, 0, 255),
        BLACK(1, 0, 0, 0, 255),
        WHITE(2, 255, 255, 255, 255),
        TRANSPARENT(3, 0, 0, 0, 0),
    }

    data class Levels(val lower: Int, val upper: Int)

    private external fun encodeNative(
        cover: Bitmap,
        secret: Bitmap,
        output: Bitmap,
        levelTables: ByteArray,
    ): Boolean

    private external fun decodeNative(
        source: Bitmap,
        output: Bitmap,
        lowerThreshold: Int,
        upperThreshold: Int,
        fillR: Int,
        fillG: Int,
        fillB: Int,
        fillA: Int,
        iterations: Int,
        channelTables: ByteArray,
    ): Boolean

    private external fun createRenderContextNative(): Long

    private external fun destroyRenderContextNative(contextHandle: Long)

    private external fun renderViewportNative(
        source: Bitmap,
        output: Bitmap,
        contextHandle: Long,
        paramVersion: Long,
        left: Double,
        top: Double,
        scale: Double,
        lowerThreshold: Int,
        upperThreshold: Int,
        fillR: Int,
        fillG: Int,
        fillB: Int,
        fillA: Int,
        iterations: Int,
        channelTables: ByteArray,
    ): Boolean

    fun encode(
        cover: Bitmap,
        secret: Bitmap,
        output: Bitmap,
        coverLevels: Levels,
        secretLevels: Levels,
        contrast: Int,
    ): Boolean {
        val tables = ByteArray(2 * TABLE_SIZE)
        buildEncodeTable(coverLevels, contrast, tables, 0)
        buildEncodeTable(secretLevels, contrast, tables, TABLE_SIZE)
        return encodeNative(cover, secret, output, tables)
    }

    fun decode(
        source: Bitmap,
        output: Bitmap,
        lowerThreshold: Int,
        upperThreshold: Int,
        contrast: Int,
        fillMode: FillMode,
        iterations: Int,
    ): Boolean {
        val tables = buildDecodeTables(lowerThreshold, upperThreshold, contrast)
        val effectiveIterations = if (fillMode == FillMode.NEIGHBOR_AVERAGE) iterations else 0
        return decodeNative(
            source,
            output,
            lowerThreshold,
            upperThreshold,
            fillMode.r,
            fillMode.g,
            fillMode.b,
            fillMode.a,
            effectiveIterations,
            tables,
        )
    }

    fun createViewportRenderer(): Long = createRenderContextNative()

    fun destroyViewportRenderer(contextHandle: Long) {
        destroyRenderContextNative(contextHandle)
    }

    fun renderViewport(
        source: Bitmap,
        output: Bitmap,
        contextHandle: Long,
        paramVersion: Long,
        left: Double,
        top: Double,
        scale: Double,
        lowerThreshold: Int,
        upperThreshold: Int,
        fillMode: FillMode,
        iterations: Int,
        tables: ByteArray,
    ): Boolean {
        val effectiveIterations = if (fillMode == FillMode.NEIGHBOR_AVERAGE) iterations else 0
        return renderViewportNative(
            source,
            output,
            contextHandle,
            paramVersion,
            left,
            top,
            scale,
            lowerThreshold,
            upperThreshold,
            fillMode.r,
            fillMode.g,
            fillMode.b,
            fillMode.a,
            effectiveIterations,
            tables,
        )
    }

    internal fun buildDecodeTables(
        lowerThreshold: Int,
        upperThreshold: Int,
        contrast: Int,
    ): ByteArray {
        val tables = ByteArray(3 * TABLE_SIZE)
        for (channel in 0 until 3) {
            buildDecodeTable(lowerThreshold, upperThreshold, contrast, tables, channel * TABLE_SIZE)
        }
        return tables
    }

    private fun buildEncodeTable(levels: Levels, contrast: Int, out: ByteArray, offset: Int) {
        val lower = levels.lower.coerceIn(0, 255)
        val upper = levels.upper.coerceIn(lower, 255)
        val span = upper - lower
        val factor = contrastFactor(contrast)
        for (v in 0 until 256) {
            val adjusted = if (contrast == 0) v else clampRound(factor * (v - 128) + 128)
            out[offset + v] = (lower + adjusted * span / 255).toByte()
        }
    }

    private fun buildDecodeTable(
        lowerThreshold: Int,
        upperThreshold: Int,
        contrast: Int,
        out: ByteArray,
        offset: Int,
    ) {
        val ratio = 255.0 / (upperThreshold - lowerThreshold)
        val factor = contrastFactor(contrast)
        for (v in 0 until 256) {
            val stretched = clampRound((v - lowerThreshold) * ratio)
            val mapped = if (contrast == 0) {
                stretched
            } else {
                clampRound(factor * (stretched - 128) + 128)
            }
            out[offset + v] = mapped.toByte()
        }
    }

    private fun contrastFactor(contrast: Int): Double {
        val clamped = contrast.coerceIn(PrismPreset.MIN_CONTRAST, PrismPreset.MAX_CONTRAST)
        return (259.0 * (clamped + 255)) / (255.0 * (259 - clamped))
    }

    private fun clampRound(value: Double): Int {
        if (value <= 0.0) return 0
        if (value >= 255.0) return 255
        val truncated = floor(value)
        val fraction = value - truncated
        val rounded = when {
            fraction < 0.5 -> truncated
            fraction > 0.5 -> truncated + 1
            truncated.toInt() % 2 == 0 -> truncated
            else -> truncated + 1
        }
        return rounded.toInt()
    }

    private const val TABLE_SIZE = 256
}
