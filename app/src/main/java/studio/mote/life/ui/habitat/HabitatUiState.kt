package studio.mote.life.ui.habitat

import studio.mote.life.domain.model.*

data class HabitatUiState(val memory: Memory, val status: String, val age: Long, val warning: String, val samples: Int = 0) {
    val tip: String get() = when {
        warning.isNotEmpty() -> warning
        memory.favorite != null -> "它偏爱" + memory.favorite?.title + "。先别投喂，等它游回空礁。"
        memory.left + memory.right > 2 -> "换到同一侧连续喂几次，它的偏好会慢慢变化。"
        else -> "试试在同一侧投喂两次。等它吃完，再放下一粒。"
    }
}

sealed interface HabitatEvent {
    data class Feed(val side: Reef) : HabitatEvent
    data object Touch : HabitatEvent
    data object Pause : HabitatEvent
    data object Resume : HabitatEvent
    data object ForgetMotion : HabitatEvent
    data object LoadFailed : HabitatEvent
}