package studio.mote.life.domain.model

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionLearningTest {
    private val fps = 60
    private val dt = 1f / fps
    private val trust = .25f
    private val facing = Posture(range = 1.2f, facing = 1f, roll = 0f, lateral = 0f, height = 0f)

    @Test
    fun oppositePracticeChangesTheVerticalResponseToTheSameHorizontalSweep() {
        val clockwise = sweep(practice(1f))
        val counterclockwise = sweep(practice(-1f))
        assertDifferentPaths(clockwise, counterclockwise)
    }

    @Test
    fun reloadingPreservesBothTheLearnedPathAndItsDifferenceFromOppositePractice() {
        fun reload(direction: Float): FloatArray {
            val learned = practice(direction).skill
            val restored = SkillMemory.decode(learned.encode())
            assertEquals(learned.samples, restored.samples)
            // Both start at rest so the last position of the training loop cannot explain the path.
            val expected = sweep(Encounter(learned))
            val actual = sweep(Encounter(restored))
            assertArrayEquals(expected, actual, .0001f)
            return actual
        }
        assertDifferentPaths(reload(1f), reload(-1f))
    }

    @Test
    fun missingTruncatedOrCorruptDataGivesTheSameResponseAsANewAnimal() {
        val encoded = practice(1f).skill.encode()
        val middle = encoded.length / 2
        val malformed = encoded.replaceRange(middle, middle + 1, "!")
        // Change a weight while keeping both the encoded length and Base64 alphabet valid.
        val corrupt = encoded.replaceRange(middle, middle + 1, if (encoded[middle] == 'A') "B" else "A")
        val blank = sweep(Encounter())
        for (data in listOf(null, "", "invalid", encoded.dropLast(1), malformed, corrupt)) {
            val restored = SkillMemory.decode(data)
            assertEquals(0, restored.samples)
            assertArrayEquals(blank, sweep(Encounter(restored)), .0001f)
        }
    }

    @Test
    fun aSeatedUserCanTeachBelowTheHabitatAndStartFreshOnTheNextReach() {
        val animal = Encounter()
        repeat(4 * fps) { frame ->
            val y = -.28f + .055f * sin(2.0 * PI * frame / fps).toFloat()
            animal.update(facing.copy(palmX = .05f, palmY = y), dt, trust)
        }
        assertTrue(animal.samples > 40)
        animal.update(null, dt, trust)
        repeat(fps) { animal.update(facing.copy(palmX = 0f, palmY = 0f), dt, trust) }
        assertEquals(0f, animal.y, .001f)
    }

    @Test
    fun isolatedFramesCannotTeachMotionAcrossTrackingGaps() {
        val animal = Encounter()
        repeat(fps * 4) { frame ->
            val hand = facing.copy(palmX = if (frame % 2 == 0) -.14f else .14f)
            animal.update(hand, dt, trust)
            if (frame % 2 == 0) animal.update(null, dt, trust) else animal.update(hand, .2f, trust)
            assertEquals(Reply.NONE, animal.reply)
        }
        assertEquals(0, animal.skill.samples)
    }

    @Test
    fun finishingAGestureWithoutTheHandNeverTrainsOnItsOwnMovement() {
        val animal = practice(1f, release = false)
        val before = animal.skill.encode()
        animal.update(facing, dt, trust)
        assertEquals(Reply.CONTINUE, animal.reply)
        repeat(2 * fps) { animal.update(facing, dt, trust) }
        assertEquals(Reply.NONE, animal.reply)
        assertEquals(before, animal.skill.encode())
    }

    @Test
    fun silenceAndStationaryHandsNeitherTeachNorErasePractice() {
        val animal = practice(1f)
        val before = animal.skill.encode()
        for (posture in listOf(null, facing, facing.copy(palmX = .1f, palmY = .03f))) {
            repeat(4 * fps) { animal.update(posture, dt, trust) }
            assertEquals(before, animal.skill.encode())
        }
    }

    @Test
    fun retreatAndStartleStillOverrideALearnedGesture() {
        val animal = practice(-1f)
        val hand = facing.copy(palmX = -.14f)
        repeat(fps) { animal.update(hand, dt, trust) }
        assertEquals(Reply.HAND, animal.reply)
        animal.update(hand.copy(range = .87f, palmX = -.12f), dt, trust)
        assertEquals(Reply.STARTLE, animal.reply)

        animal.update(null, dt, trust)
        repeat(fps) { frame ->
            animal.update(hand.copy(range = .52f, palmX = -.14f + .28f * frame / fps), dt, trust)
            assertEquals(Reply.BACK, animal.reply)
        }
        assertEquals(0f, animal.depth, .001f)
    }

    private fun practice(direction: Float, release: Boolean = true): Encounter {
        val animal = Encounter()
        repeat(14 * fps) { frame ->
            val phase = 2.0 * PI * .65 * frame / fps
            val hand = facing.copy(
                palmX = .14f * sin(phase).toFloat(),
                palmY = direction * .07f * cos(phase).toFloat()
            )
            animal.update(hand, dt, trust)
        }
        if (release) animal.update(null, dt, trust)
        assertTrue("Moving hands should produce training samples", animal.skill.samples > 0)
        return animal
    }

    private fun sweep(animal: Encounter) = FloatArray(fps) { frame ->
        val x = -.14f * cos(PI * frame / (fps - 1)).toFloat()
        animal.update(facing.copy(palmX = x, palmY = 0f), dt, trust)
        animal.y
    }

    private fun assertDifferentPaths(first: FloatArray, second: FloatArray) {
        // Ignore the settling period so residual height cannot pass the learning check.
        val gap = (fps / 2 until fps).maxOf { abs(first[it] - second[it]) }
        assertTrue("Expected over 8 mm of vertical separation, got ${gap * 1000f} mm", gap > .008f)
    }
}
