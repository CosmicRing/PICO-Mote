package studio.mote.life.domain.usecase

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import studio.mote.life.domain.model.Memory
import studio.mote.life.domain.model.Motion
import studio.mote.life.domain.model.Reef

class LifeUseCaseTest {
    private val born = 1_760_000_000_000L
    private val life = LifeUseCase(Memory(born))

    @Test
    fun firstEncounterHasNoLearnedReefOrInventedVisits() {
        assertEquals(Motion.CRUISE, life.motion)
        assertNull(life.food)
        assertNull(life.memory.favorite)
        repeat(15 * 60) { life.step(1f / 60) }
        assertEquals(0, life.memory.left + life.memory.right)
        assertEquals(0, life.memory.returns)
        assertTrue(life.snapshot(born + 15_000).valid())
    }

    @Test
    fun foodIsExclusiveAndOnlyCountsOnContact() {
        val initial = life.memory
        assertTrue(life.offer(Reef.RIGHT))
        assertFalse(life.offer(Reef.LEFT))
        life.step(.25f)
        assertEquals(Motion.HUNT, life.motion)
        assertEquals(Reef.RIGHT, life.food)
        assertEquals(initial, life.memory)

        life.advanceUntil { food == null }
        life.assertAt(Reef.RIGHT)
        assertEquals(Motion.EAT, life.motion)
        assertEquals(1, life.memory.right)
        assertEquals(0, life.memory.left)
        assertNull(life.memory.favorite)
        repeat(10 * 60) { life.step(1f / 60) }
        assertEquals(1, life.memory.right)
        assertEquals(0, life.memory.returns)
    }

    @Test
    fun twoMealsBringItBackToTheEmptyReefAndOnlyStayingCounts() {
        life.feed(Reef.LEFT)
        assertNull(life.memory.favorite)
        life.feed(Reef.LEFT)
        assertEquals(Reef.LEFT, life.memory.favorite)
        life.advanceUntil { motion == Motion.TURN }
        assertNull(life.food)
        life.advanceUntil { x <= -LifeUseCase.REEF_X + .025f }
        repeat(45) { life.step(1f / 60) }
        life.assertAt(Reef.LEFT)
        assertEquals(0, life.memory.returns)
        life.advanceUntil { memory.returns == 1 }
        life.assertAt(Reef.LEFT)
        assertEquals(2, life.memory.left)
        assertEquals(0, life.memory.right)
        assertEquals(Motion.CRUISE, life.motion)
    }

    @Test
    fun recentMealsCanReversePreferenceDespiteMoreLifetimeMealsOnTheLeft() {
        repeat(5) { life.feed(Reef.LEFT) }
        assertEquals(Reef.LEFT, life.memory.favorite)
        life.feed(Reef.RIGHT)
        assertNull(life.memory.favorite)
        repeat(3) { life.feed(Reef.RIGHT) }
        assertTrue(life.memory.left > life.memory.right)
        assertEquals(Reef.RIGHT, life.memory.favorite)
        val previous = life.memory.returns
        life.advanceUntil { memory.returns > previous }
        life.assertAt(Reef.RIGHT)
    }

    @Test
    fun aFullAnimalRefusesFoodUntilItDigests() {
        life.feed(Reef.RIGHT)
        life.feed(Reef.RIGHT)
        assertFalse(life.offer(Reef.LEFT))
        assertNull(life.food)
        life.feed(Reef.LEFT)
        assertEquals(1, life.memory.left)
        assertEquals(2, life.memory.right)
    }

    @Test
    fun rapidTouchesCauseRetreatThenFeedingResumesWithoutAnotherOffer() {
        val trust = life.memory.trust
        life.touch()
        life.step(.25f)
        assertEquals(Motion.GREET, life.motion)
        assertTrue(life.memory.trust > trust)
        val near = life.z
        life.touch()
        assertTrue(life.offer(Reef.RIGHT))
        repeat(60) { life.step(1f / 60) }
        assertEquals(Motion.HIDE, life.motion)
        assertTrue(life.z < near)
        assertTrue(life.memory.trust < trust)
        assertEquals(0, life.memory.right)
        life.advanceUntil { motion == Motion.HUNT }
        life.advanceUntil { food == null }
        life.assertAt(Reef.RIGHT)
        assertEquals(1, life.memory.right)
    }

    @Test
    fun restoredMemoryKeepsLearningAndAppliesTimeAwayOnce() {
        life.feed(Reef.LEFT)
        life.feed(Reef.LEFT)
        life.advanceUntil { memory.returns == 1 }
        val savedAt = born + (life.time * 1000).toLong()
        life.pause(savedAt)
        val saved = life.memory
        assertEquals(life.snapshot(savedAt), saved)
        val now = savedAt + 60_000
        val restored = LifeUseCase(saved)
        restored.resume(now)
        val resumed = restored.snapshot(now)
        assertEquals(saved.fullness - 60f / 7200, resumed.fullness, .0001f)
        assertEquals(saved.fatigue - 60f / 1200, resumed.fatigue, .0001f)
        assertEquals(
            saved,
            resumed.copy(saved = savedAt, fullness = saved.fullness, fatigue = saved.fatigue)
        )
        restored.resume(now)
        assertEquals(resumed, restored.snapshot(now))
        restored.advanceUntil { memory.returns == 2 }
        restored.assertAt(Reef.LEFT)
    }

    @Test
    fun corruptMemoriesAreRejectedAndClockRollbackDoesNotAddHungerOrFatigue() {
        val saved = Memory(born, saved = born + 100_000, fullness = .4f, fatigue = .3f)
        assertFalse(saved.copy(left = -1).valid())
        assertFalse(saved.copy(trace = Float.NaN).valid())
        assertFalse(saved.copy(trust = Float.POSITIVE_INFINITY).valid())
        assertEquals(saved.copy(saved = born), saved.resume(born))
        val afterDays = saved.resume(born + 3 * 86_400_000L)
        assertEquals(0f, afterDays.fullness, .0001f)
        assertEquals(0f, afterDays.fatigue, .0001f)
    }

    @Test
    fun fatigueTriggersRestAndRecoveryAndTouchCanWakeItEarly() {
        val activeRate = life.wingRate
        life.advanceUntil(90) { motion == Motion.REST }
        assertTrue(life.wingRate < activeRate)
        life.advanceUntil { motion == Motion.CRUISE }
        assertTrue(life.snapshot(born + 90_000).fatigue < .1f)
        life.advanceUntil(90) { motion == Motion.REST }
        life.touch()
        life.step(.1f)
        assertEquals(Motion.GREET, life.motion)
    }

    @Test
    fun thirtyMinutesAtDifferentFrameRatesStayBoundedAndResponsive() {
        for (fps in listOf(30, 72, 90)) {
            val animal = LifeUseCase(Memory(born))
            val seen = mutableSetOf<Motion>()
            // Schedule by input frames so the same interactions occur at every frame rate.
            repeat(30 * 60) { second ->
                val context = "$fps Hz, $second s"
                val reef = if (second / 300 % 2 == 0) Reef.LEFT else Reef.RIGHT
                when (second % 60) {
                    0, 5 -> assertTrue(context, animal.offer(reef))
                    25, 26 -> animal.touch()
                }
                repeat(fps) {
                    animal.step(1f / fps)
                    seen.add(animal.motion)
                    assertTrue(context, animal.x in -0.34f..0.34f)
                    assertTrue(context, animal.y in -0.15f..0.15f)
                    assertTrue(context, animal.z in -0.15f..0.22f)
                    assertTrue(context, animal.wingRate.isFinite() && animal.wingRate > 0f)
                }
                assertTrue(context, animal.snapshot(born + (second + 1) * 1000L).valid())
                if (second % 60 == 59) {
                    assertNull(context, animal.food)
                    assertEquals(context, 2 * (second / 60 + 1), animal.memory.left + animal.memory.right)
                }
            }
            assertEquals(30, animal.memory.left)
            assertEquals(30, animal.memory.right)
            assertTrue(animal.memory.returns > 1)
            assertTrue(seen.containsAll(listOf(Motion.GREET, Motion.HIDE, Motion.REST, Motion.TURN)))
            animal.feed(Reef.LEFT)
            assertEquals(31, animal.memory.left)
        }
    }

    private fun LifeUseCase.feed(reef: Reef) {
        advanceUntil { snapshot(born).fullness <= .79f }
        assertTrue(offer(reef))
        advanceUntil { food == null }
        assertAt(reef)
    }

    private fun LifeUseCase.assertAt(reef: Reef) {
        assertEquals(reef.sign * LifeUseCase.REEF_X, x, .025f)
        assertEquals(LifeUseCase.FEED_Y, y, .025f)
        assertEquals(LifeUseCase.FEED_Z, z, .025f)
    }

    private fun LifeUseCase.advanceUntil(seconds: Int = 15, reached: LifeUseCase.() -> Boolean) {
        repeat(seconds * 60) {
            if (reached()) return
            step(1f / 60)
        }
        assertTrue("Timed out after $seconds s at $time s, motion=$motion, food=$food", reached())
    }
}
