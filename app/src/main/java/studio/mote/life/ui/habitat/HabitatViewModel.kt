package studio.mote.life.ui.habitat

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import studio.mote.life.data.repository.MemoryRepository
import studio.mote.life.domain.model.Memory
import studio.mote.life.domain.model.Posture
import studio.mote.life.domain.usecase.LifeUseCase

class HabitatViewModel(
    private val repository: MemoryRepository,
    private val clock: () -> Long = System::currentTimeMillis
) : ViewModel() {
    private var warning = ""
    private val first = runCatching {
        repository.read()?.also { require(it.valid()) }?.resume(clock())
    }.getOrElse { warning = "旧记录无法读取，从初见开始。"; null } ?: Memory(clock())
    val life = LifeUseCase(first)
    private var active = true
    private var savedAt = 0f
    private var savedSamples = life.encounter.samples
    private var updatedAt = 0f
    private val mutableState = MutableStateFlow(view())
    val state = mutableState.asStateFlow()

    init { persist() }

    private fun view() = HabitatUiState(life.memory, life.status,
        (clock() - life.memory.born).coerceAtLeast(0L) / 60000, warning, life.encounter.samples)

    private fun persist() {
        runCatching { repository.save(life.snapshot(clock())) }
            .onFailure { warning = "记录暂时只能保留在本次相遇中。" }
        savedAt = life.time
        savedSamples = life.encounter.samples
    }

    fun onEvent(event: HabitatEvent) {
        when (event) {
            is HabitatEvent.Feed -> life.offer(event.side)
            HabitatEvent.Touch -> { life.touch(); persist() }
            HabitatEvent.Pause -> { life.pause(clock()); active = false; persist() }
            HabitatEvent.Resume -> if (!active) { life.resume(clock()); active = true }
            HabitatEvent.ForgetMotion -> { life.forgetMotion(); persist() }
            HabitatEvent.LoadFailed -> warning = "水域加载失败，请关掉水域再打开。"
        }
        mutableState.value = view()
    }

    // Called directly on the Spatial scene update, bypassing Compose for motion.
    fun advance(dt: Float, posture: Posture? = null, room: Boolean = false) {
        if (!active) return
        val last = life.memory
        life.sense(posture, dt, room)
        life.step(dt)
        val changed = last !== life.memory
        val learned = savedSamples != life.encounter.samples
        if (changed || life.time - savedAt > (if (learned) 2f else 8f)) persist()
        if (changed || life.time - updatedAt > .16f) {
            updatedAt = life.time
            mutableState.value = view()
        }
    }

    override fun onCleared() {
        if (active) persist()
    }
}
