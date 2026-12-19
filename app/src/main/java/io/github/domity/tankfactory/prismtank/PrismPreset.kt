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

    fun serialize(): String = buildString {
        append(MAGIC)
        append('|').append(levelLow)
        append('|').append(levelHigh)
        append('|').append(if (reverse) 1 else 0)
        append('|').append(lowerThreshold)
        append('|').append(upperThreshold)
        append('|').append(fillMode)
        append('|').append(iterations)
    }

    companion object {
        private const val MAGIC = "TankFactoryPrism"
        private const val FIELD_COUNT = 8
        const val MIN_CONTRAST = -255
        const val MAX_CONTRAST = 255
        const val MAX_ITERATIONS = 100
        const val MIN_LEVEL = 0
        const val MAX_LEVEL = 255

        fun parse(raw: String?): PrismPreset? {
            if (raw.isNullOrEmpty()) return null
            val fields = raw.split('|')
            if (fields.size != FIELD_COUNT || fields[0] != MAGIC) return null

            val levelLow = fields[1].toIntOrNull() ?: return null
            if (levelLow !in MIN_LEVEL..MAX_LEVEL) return null

            val levelHigh = fields[2].toIntOrNull() ?: return null
            if (levelHigh !in MIN_LEVEL..MAX_LEVEL) return null

            val reverse = when (fields[3]) {
                "0" -> false
                "1" -> true
                else -> return null
            }

            val lower = fields[4].toIntOrNull() ?: return null
            val upper = fields[5].toIntOrNull() ?: return null
            if (lower !in 0..254 || upper !in lower + 1..255) return null

            val fillMode = fields[6].toIntOrNull() ?: return null
            if (fillMode !in 0..3) return null

            val iterations = fields[7].toIntOrNull() ?: return null
            if (iterations !in 0..MAX_ITERATIONS) return null

            return PrismPreset(
                levelLow = levelLow,
                levelHigh = levelHigh,
                reverse = reverse,
                lowerThreshold = lower,
                upperThreshold = upper,
                fillMode = fillMode,
                iterations = iterations,
            )
        }
    }
}
