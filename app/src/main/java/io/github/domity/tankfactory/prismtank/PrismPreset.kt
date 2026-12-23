package io.github.domity.tankfactory.prismtank

data class PrismPreset(
    val levelLow: Int,
    val levelHigh: Int,
    val reverse: Boolean,
    val lowerThreshold: Int,
    val upperThreshold: Int,
    val fillMode: Int,
    val iterations: Int,
) {
    fun serialize() = listOf(
        MAGIC, levelLow, levelHigh, if (reverse) 1 else 0, lowerThreshold, upperThreshold, fillMode, iterations
    ).joinToString("|")

    companion object {
        private const val MAGIC = "TankFactoryPrism"
        const val MAX_CONTRAST = 255
        const val MAX_ITERATIONS = 100

        fun parse(raw: String): PrismPreset? {
            val fields = raw.split('|')
            if (fields.size != 8 || fields[0] != MAGIC) return null
            val values = fields.drop(1).map { it.toIntOrNull() ?: return null }
            val (low, high, reverse, lower, upper) = values
            val valid = low in 0..255 && high in 0..255 && reverse in 0..1 && lower in 0..254 &&
                upper in lower + 1..255 && values[5] in 0..3 && values[6] in 0..MAX_ITERATIONS
            return if (valid) PrismPreset(low, high, reverse == 1, lower, upper, values[5], values[6]) else null
        }
    }
}
