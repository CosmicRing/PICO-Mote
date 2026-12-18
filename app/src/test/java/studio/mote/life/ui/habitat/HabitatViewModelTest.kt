package studio.mote.life.ui.habitat

import org.junit.Assert.*
import org.junit.Test
import studio.mote.life.data.repository.MemoryRepository
import studio.mote.life.domain.model.*

class HabitatViewModelTest {
    private val now = 1000000L
    private class Store(var value: Memory? = null) : MemoryRepository {
        override fun read() = value
        override fun save(m: Memory) { value = m }
    }

    @Test fun createsJustOneIndividual() {
        val store = Store()
        val model = HabitatViewModel(store) { now }
        assertEquals(now, model.state.value.memory.born)
        assertEquals(now, HabitatViewModel(store) { now + 100 }.life.memory.born)
    }

    @Test fun mealSurvivesReopen() {
        val data = Store()
        val model = HabitatViewModel(data) { now }
        model.onEvent(HabitatEvent.Feed(Reef.LEFT))
        repeat(120) { model.advance(.03f) }
        assertEquals(1, HabitatViewModel(data) { now + 3000 }.state.value.memory.left)
    }

    @Test fun noExtraMealWhenPaused() {
        val model = HabitatViewModel(Store()) { now }
        model.onEvent(HabitatEvent.Feed(Reef.RIGHT))
        model.onEvent(HabitatEvent.Pause)
        repeat(100) { model.advance(.1f) }
        assertEquals(0, model.life.memory.right)
        model.onEvent(HabitatEvent.Resume)
        repeat(100) { model.advance(.1f) }
        assertEquals(1, model.life.memory.right)
    }

    @Test fun badDataResetsToSafeState() {
        val model = HabitatViewModel(Store(Memory(now, trace = Float.NaN))) { now }
        assertTrue(model.state.value.warning.isNotEmpty())
        assertTrue(model.life.memory.valid())
    }

    @Test fun touchChangesTrustAndPersistsImmediately() {
        val data = Store()
        val model = HabitatViewModel(data) { now }
        model.onEvent(HabitatEvent.Touch)
        val gain = data.value!!.trust
        model.onEvent(HabitatEvent.Touch)
        assertTrue(data.value!!.trust < gain)
    }
}