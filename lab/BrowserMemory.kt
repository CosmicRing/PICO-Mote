package studio.mote.life.domain.model

// The desktop lab uses JSON in localStorage instead of Android's binary preferences.
class SkillMemory(val samples: Int = 0, val weights: FloatArray = FloatArray(SIZE)) {
    companion object {
        const val FEATURES = 16
        const val OUTPUTS = 4
        const val SIZE = FEATURES * OUTPUTS
    }
}