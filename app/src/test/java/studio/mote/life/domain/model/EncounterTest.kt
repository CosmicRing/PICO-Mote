package studio.mote.life.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EncounterTest {
    private val encounter = Encounter()
    private val still = Posture(range = 1.6f, facing = 1f, roll = 0f, lateral = 0f, height = 0f)
    private val tilted = still.copy(roll = 18f)
    private val near = still.copy(range = .95f)
    private val dt = 1f / 60

    @Test
    fun missingOrInvalidFramesSilenceAnActiveReplyWithoutTeachingRejection() {
        val invalid = listOf(
            null, still.copy(range = Float.NaN), still.copy(range = .05f),
            still.copy(facing = Float.POSITIVE_INFINITY), still.copy(roll = Float.NaN),
            still.copy(lateral = Float.NaN), still.copy(height = Float.NaN),
            still.copy(palmX = Float.NaN), still.copy(palmY = Float.POSITIVE_INFINITY)
        )
        for (posture in invalid) {
            hold(tilted, 60)
            assertEquals(Reply.MIRROR, encounter.reply)
            encounter.update(posture, dt, .5f)
            assertEquals(Reply.NONE, encounter.reply)
            assertEquals(0f, encounter.learning, 0f)
            assertEquals(0f, encounter.tilt, 0f)
        }
        assertTrue(hold(null, 180).isEmpty())
    }

    @Test
    fun lookingAwayOrBrieflyTiltingDoesNotInviteAResponse() {
        assertTrue(hold(tilted.copy(facing = .4f, palmX = .1f), 180).isEmpty())
        assertEquals(Reply.NONE, encounter.reply)
        hold(tilted, 12)
        assertEquals(Reply.NONE, encounter.reply)
        hold(still, 60)
        assertEquals(Reply.NONE, encounter.reply)
    }

    @Test
    fun mirroringReversesRollLimitsTiltAndDoesNotFlickerAtTheThreshold() {
        hold(tilted, 105)
        assertEquals(Reply.MIRROR, encounter.reply)
        assertEquals(-18f, encounter.tilt, .2f)
        hold(still.copy(roll = 8f), 12)
        assertEquals(Reply.MIRROR, encounter.reply)
        hold(still.copy(roll = 5f), 12)
        assertEquals(Reply.NONE, encounter.reply)
        hold(still.copy(roll = 8f), 30)
        assertEquals(Reply.NONE, encounter.reply)
        hold(still.copy(roll = -42f), 105)
        assertEquals(Reply.MIRROR, encounter.reply)
        assertTrue(encounter.tilt in 25f..26f)
    }

    @Test
    fun aSlowLeanInvitesApproachAtDifferentFrameRates() {
        for (fps in listOf(30, 72, 90)) {
            val animal = Encounter()
            repeat(fps * 2) { frame ->
                val range = still.range - .15f * frame / fps
                animal.update(still.copy(range = range), 1f / fps, .5f)
                assertTrue(animal.reply == Reply.NONE || animal.reply == Reply.APPROACH)
                assertEquals(0f, animal.learning, 0f)
            }
            assertEquals("$fps Hz", Reply.APPROACH, animal.reply)
            assertTrue(animal.depth > 0f)
        }
    }

    @Test
    fun aSuddenApproachStartlesThenSettlesWithoutPunishingTheUser() {
        hold(still, 30)
        repeat(12) { frame ->
            encounter.update(still.copy(range = still.range - .4f * (frame + 1) / 12), dt, .5f)
        }
        assertEquals(Reply.STARTLE, encounter.reply)
        val settled = still.copy(range = 1.2f)
        assertTrue(hold(settled, 60).isEmpty())
        assertEquals(Reply.STARTLE, encounter.reply)
        assertTrue(hold(settled, 100).isEmpty())
        assertEquals(Reply.APPROACH, encounter.reply)
    }

    @Test
    fun evenWithAnOfferedHandTheAnimalLeavesSpaceInFrontOfTheFace() {
        val close = still.copy(range = .63f, palmX = .1f)
        hold(close, 60)
        assertEquals(Reply.HAND, encounter.reply)
        assertTrue(encounter.depth in 0f..0.071f)
        hold(close.copy(range = .54f), 60)
        assertEquals(Reply.BACK, encounter.reply)
        assertEquals(0f, encounter.depth, .001f)
    }

    @Test
    fun handFollowingIsBoundedAndReleasesWhenThePalmDisappears() {
        hold(still.copy(palmX = .75f, palmY = .5f), 75)
        assertEquals(Reply.HAND, encounter.reply)
        assertTrue(encounter.x in 0.23f..0.235f)
        assertTrue(encounter.y in 0.1f..0.104f)
        hold(still.copy(palmX = -.75f, palmY = -.5f), 60)
        assertTrue(encounter.x in -0.235f..-0.23f)
        assertTrue(encounter.y in -0.09f..-0.085f)
        assertTrue(hold(still, 60).isEmpty())
        assertEquals(Reply.NONE, encounter.reply)
        assertEquals(0f, encounter.x, .001f)
        assertEquals(0f, encounter.y, .001f)
    }

    @Test
    fun trackingLossResetsTheDistanceBaselineAndRequiresFreshDwell() {
        hold(tilted, 90)
        assertTrue(hold(null, 12).isEmpty())
        hold(near, 10)
        assertEquals(Reply.NONE, encounter.reply)
        assertTrue(hold(near, 30).isEmpty())
        assertEquals(Reply.APPROACH, encounter.reply)
    }

    @Test
    fun withdrawingDuringContactTeachesOnlyOnceAndTemporarilyPausesFollowing() {
        val hand = near.copy(palmX = .1f)
        hold(hand, 60)
        assertEquals(Reply.HAND, encounter.reply)
        val withdrawn = hand.copy(range = 1.09f)
        assertEquals(listOf(-.07f), hold(withdrawn, 90))
        assertEquals(Reply.BACK, encounter.reply)
        assertTrue(hold(withdrawn, 90).isEmpty())
        assertEquals(Reply.HAND, encounter.reply)
    }

    @Test
    fun turningAwayWhileMovingBackDoesNotTeachRejection() {
        hold(near, 60)
        assertEquals(Reply.APPROACH, encounter.reply)
        assertTrue(hold(near.copy(range = 1.09f, facing = .2f), 90).isEmpty())
        assertEquals(Reply.NONE, encounter.reply)
    }

    @Test
    fun timeSpentNearbyDoesNotTurnAFleetingHandDetectionIntoAReward() {
        assertTrue(hold(near, 180).isEmpty())
        val offered = near.copy(palmX = .1f)
        assertTrue(hold(offered, 1).isEmpty())
        assertTrue(hold(near, 30).isEmpty())
        assertTrue(hold(offered, 120).isEmpty())
        assertEquals(listOf(.04f), hold(offered, 30))
    }

    @Test
    fun sustainedMirroringEarnsOnceThenRestsUntilANewInvitation() {
        assertEquals(listOf(.04f), hold(tilted, 400))
        assertEquals(Reply.BACK, encounter.reply)
        assertTrue(hold(tilted, 270).isEmpty())
        assertEquals(Reply.MIRROR, encounter.reply)
        hold(still, 60)
        assertEquals(listOf(.04f), hold(tilted, 180))
    }

    // Capture every nonzero learning pulse, including ones that disappear by the next frame.
    private fun hold(posture: Posture?, frames: Int): List<Float> = buildList {
        repeat(frames) {
            encounter.update(posture, dt, .5f)
            if (encounter.learning != 0f) add(encounter.learning)
        }
    }
}
