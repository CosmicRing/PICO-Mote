package studio.mote.life.domain.model

import kotlin.math.abs

enum class Reef(val sign: Int, val title: String) {
    LEFT(-1, "左礁"), RIGHT(1, "右礁")
}

enum class Motion(val words: String) {
    CRUISE("自在巡游"), HUNT("正在觅食"), FULL("正在消化"), EAT("吃到了"),
    TURN("回访空礁"), GREET("向你游来"), HIDE("受惊躲避"), REST("正在小憩"), RESPOND("回应动作"), INVITE("邀请你"), YIELD("留点空间")
}

/** The trace is recent evidence. Lifetime meal totals never override it. */
data class Memory(
    val born: Long, val saved: Long = born, val left: Int = 0, val right: Int = 0,
    val returns: Int = 0, val trace: Float = 0f, val fullness: Float = .16f,
    val fatigue: Float = 0f, val trust: Float = .25f, val note: String = "今天第一次见面。",
    val skill: SkillMemory = SkillMemory(),
    val invitations: InvitationMemory = InvitationMemory()
) {
    val favorite: Reef? get() = when {
        abs(trace) < 1.55f -> null
        trace < 0 -> Reef.LEFT
        else -> Reef.RIGHT
    }
    fun valid() = born > 0 && saved > 0 && left >= 0 && right >= 0 && returns >= 0 &&
        trace in -4f..4f && fullness in 0f..1f && fatigue in 0f..1f && trust in 0f..1f

    fun resume(now: Long): Memory {
        val away = (now - saved).coerceIn(0L, 86_400_000L) / 1000f
        return copy(saved = now, fullness = (fullness - away / 7200f).coerceAtLeast(0f),
            fatigue = (fatigue - away / 1200f).coerceAtLeast(0f))
    }
}
