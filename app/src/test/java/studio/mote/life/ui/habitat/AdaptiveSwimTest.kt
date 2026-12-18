package studio.mote.life.ui.habitat

import org.junit.Assert.*
import org.junit.Test
import studio.mote.life.data.repository.MemoryRepository
import studio.mote.life.domain.model.*
import kotlin.math.*

class AdaptiveSwimTest {
    private class Store(var saved: Memory) : MemoryRepository {
        override fun read() = saved
        override fun save(m: Memory) { saved = m }
    }
    private val still = Posture(1.2f, 1f, 0f, 0f, 0f)
    private val start = 1711222333000L

    private fun practice(model: HabitatViewModel, direction: Float, fps: Int, duration: Int) {
        repeat(fps * duration) { f ->
            val t = 2 * PI * .65 * f / fps
            model.advance(1f / fps, still.copy(palmX=.14f * sin(t).toFloat(),
                palmY=.07f * cos(t).toFloat() * direction), true)
        }
    }
    private fun path(store: Store, fps: Int): FloatArray {
        val model = HabitatViewModel(store) { start }
        return FloatArray(fps) { f ->
            model.advance(1f/fps, still.copy(palmX = -.14f * cos(PI*f/(fps-1)).toFloat()), true)
            model.life.y
        }
    }
    @Test fun nativeSwimPathsDivergeAfterReloadEvenWithIdenticalTrustAndInput() {
        for (fps in listOf(30, 60, 72, 90)) {
            val stores = listOf(1f, -1f).map { direction ->
                val store = Store(Memory(start))
                val model = HabitatViewModel(store) { start }
                practice(model, direction, fps, 14)
                model.onEvent(HabitatEvent.Pause)
                assertTrue(store.saved.skill.samples > 200)
                store.saved = store.saved.copy(skill = SkillMemory.decode(store.saved.skill.encode()))
                store
            }
            assertEquals(stores[0].saved.trust, stores[1].saved.trust, 0f)
            val a = path(stores[0], fps)
            val b = path(stores[1], fps)
            val gap = (fps / 2 until fps).maxOf { abs(a[it] - b[it]) }
            println("rate=$fps peak displacement difference = ${gap * 1000} mm")
            assertTrue("rate=$fps gap=$gap",gap > .009f)
        }
    }

    @Test fun spontaneousSwimmingUsesTheLearnedStyleWithoutTrainingOnItself() {
        val swimmers = listOf(1f,-1f).map { direction ->
            val m = HabitatViewModel(Store(Memory(start))) { start }
            practice(m, direction, 60, 14)
            // Same body, clock and trust. Only the acquired motion parameters differ.
            HabitatViewModel(Store(Memory(start, skill = m.life.encounter.skill))) { start }
        }
        val before = swimmers.map { it.life.encounter.skill.encode() }
        var gap = 0f
        repeat(600) {
            for (m in swimmers) m.advance(1f / 60)
            gap = max(gap,abs(swimmers[0].life.y - swimmers[1].life.y))
        }
        println("spontaneous swimming peak displacement difference = ${gap*1000} mm")
        assertTrue("Autonomous paths should diverge, gap=$gap",gap > .009f)
        assertEquals(before, swimmers.map { it.life.encounter.skill.encode() })
    }

    @Test fun laterPracticeCanReverseTheLearnedCurve() {
        val store = Store(Memory(start))
        val m = HabitatViewModel(store) { start }
        practice(m, 1f, 60, 12)
        val original = m.life.snapshot(start)
        m.advance(.02f, null, true)
        practice(m, -1f, 60, 12)
        val updated = m.life.snapshot(start)
        val a = path(Store(original),60)
        val b = path(Store(updated),60)
        val frame = (35..59).maxBy { abs(a[it] - b[it]) }
        assertTrue(a[frame] * b[frame] < 0f)
    }

    @Test fun resetAffectsOnlyMotionAndSurvivesRestart() {
        val store = Store(Memory(start, left=2, trace=-1.72f))
        val model = HabitatViewModel(store) { start }
        practice(model, 1f, 60, 4)
        assertTrue(store.saved.skill.samples > 0)
        val old = model.life.snapshot(start)
        model.onEvent(HabitatEvent.ForgetMotion)
        val next = HabitatViewModel(store) { start }.life
        assertEquals(0, next.encounter.samples)
        assertEquals(old.left, next.memory.left)
        assertEquals(old.favorite, next.memory.favorite)
        assertEquals(old.trust, next.memory.trust,0f)
    }

    @Test fun longFrameGapDoesNotTeachRejectionOrCompleteAGesture() {
        val e = Encounter()
        repeat(60) { e.update(still.copy(palmX=.09f),1f/60f,.25f) }
        e.update(still.copy(range=1.4f,palmX=-.1f),.12f,.25f)
        assertEquals(Reply.NONE, e.reply)
        assertEquals(0f, e.learning, 0f)
        assertEquals(0, e.samples)
    }

    @Test fun sustainedAttentionDoesNotPreventSleepWithAFavouriteReef() {
        val store = Store(Memory(start, left=2, trace=-1.72f))
        val model = HabitatViewModel(store) { start }
        var slept = false
        repeat(90*60) {
            model.advance(1f/60, still.copy(palmX=.12f*sin(it*.05f)), true)
            slept = slept || model.life.motion == Motion.REST
        }
        assertTrue(slept)
    }
}