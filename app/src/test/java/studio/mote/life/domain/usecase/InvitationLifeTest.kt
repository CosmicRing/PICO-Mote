package studio.mote.life.domain.usecase

import kotlin.math.roundToInt
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import studio.mote.life.domain.model.Memory
import studio.mote.life.domain.model.Motion
import studio.mote.life.domain.model.Posture
import studio.mote.life.domain.model.Reef

class InvitationLifeTest {
    private val born = 1_711_222_333_000L
    private val dt = 1f / 60
    private val calm = Posture(1.36f, 1f, 0f, 0f, 0f)
    private val hand = calm.copy(palmX = .12f, palmY = .04f)

    @Test
    fun onlyAQuietIntervalWithSensingAndAFacingUserStartsAnInvitation() {
        val life = LifeUseCase(Memory(born))
        repeat(9 * 60) { life.frame(calm, enabled = false) }
        life.hold(9f, null)
        life.hold(9f, calm.copy(facing = .2f))
        life.hold(9f, hand)
        assertEquals(0, life.memory.invitations.attempts)

        val releasedAt = life.time
        life.awaitMotion(Motion.INVITE, 9)
        assertTrue(life.time - releasedAt >= 4f)
        assertEquals(1, life.memory.invitations.attempts)
        assertEquals(0, life.memory.invitations.answered)
    }

    @Test
    fun approachingAfterTheSignalRewardsOneStyleOnlyOnce() {
        val life = firstInvitation()
        life.hold(.8f)
        life.changeDistance(-.15f)
        life.hold(.5f, calm.copy(range = 1.21f))
        life.assertSingleAnswer()
        val answered = life.memory.invitations
        life.hold(2f, hand.copy(range = 1.21f))
        life.touch()
        life.frame()
        assertEquals(answered, life.memory.invitations)
    }

    @Test
    fun separatedFlashesOfThePalmCannotAccumulateIntoAnAnswer() {
        val life = firstInvitation()
        life.hold(.8f)
        repeat(2) {
            life.hold(.2f, hand)
            life.hold(.25f)
        }
        assertEquals(Motion.INVITE, life.motion)
        assertEquals(0, life.memory.invitations.answered)
        life.hold(.6f, hand)
        life.assertSingleAnswer()
    }

    @Test
    fun aSingleTouchDuringTheWaitCountsEvenWithoutAPostureChange() {
        val life = firstInvitation()
        life.hold(3f)
        assertEquals(Motion.INVITE, life.motion)
        life.touch()
        life.hold(.5f)
        life.assertSingleAnswer()
    }

    @Test
    fun aSustainedRetreatGivesSpaceAndDelaysTheNextAttempt() {
        val life = firstInvitation()
        life.hold(.8f)
        life.changeDistance(.18f)
        val away = calm.copy(range = 1.54f)
        life.hold(.5f, away)
        assertEquals(Motion.YIELD, life.motion)
        val book = life.memory.invitations
        assertEquals(1, book.declined)
        assertEquals(0, book.answered + book.quiet)
        val score = book.styles.single().score
        assertTrue(score >= -1f && score < 0f)
        val beforeYield = life.z
        life.hold(.6f, away)
        assertTrue(life.z < beforeYield)
        life.hold(12f, away)
        assertEquals(book, life.memory.invitations)
    }

    @Test
    fun silenceChangesOnlyTheQuietCountEvenForAPreviouslySuccessfulStyle() {
        val life = firstInvitation()
        life.hold(.8f)
        life.hold(.6f, hand)
        life.assertSingleAnswer()
        val preferred = life.memory.invitations.styles.single()
        life.awaitMotion(Motion.INVITE, 20)
        val before = life.memory.invitations
        assertEquals(2, before.attempts)
        assertEquals(preferred.copy(visits = 2), before.styles.single())
        val trust = life.memory.trust
        life.hold(8f)
        assertEquals(before.copy(quiet = 1), life.memory.invitations)
        assertEquals(trust, life.memory.trust, 0f)
    }

    @Test
    fun interruptedObservationIsCancelledAndCannotLaterTimeOutAsSilence() {
        val interruptions = mapOf<String, (LifeUseCase) -> Unit>(
            "tracking lost" to { it.frame(null) },
            "no new frame" to { it.step(dt) },
            "turned away" to { it.frame(calm.copy(facing = .2f, range = 1.55f)) },
            "sensing off" to { it.frame(calm, enabled = false) },
            "long frame" to { it.frame(calm, seconds = .2f) },
            "distance jump" to { it.frame(calm.copy(range = 2.1f)) },
            "paused" to {
                it.pause(born + 6_000)
                it.resume(born + 66_000)
            },
            "feeding" to { assertTrue(it.offer(Reef.RIGHT)) }
        )
        for ((reason, interrupt) in interruptions) {
            val life = firstInvitation()
            life.hold(1f)
            val before = life.memory.invitations
            interrupt(life)
            life.frame()
            assertNotEquals(reason, Motion.INVITE, life.motion)
            life.hold(7f)
            assertEquals(reason, before, life.memory.invitations)
        }
    }

    @Test
    fun anAlreadyMovingHandCannotAnswerAnInvitationThatHasJustStarted() {
        val life = firstInvitation()
        val before = life.memory.invitations
        life.hold(.8f, hand)
        assertNotEquals(Motion.INVITE, life.motion)
        assertEquals(before, life.memory.invitations)
    }

    @Test
    fun aColdStartKeepsLearnedResponsesAndForgettingClearsBothKindsOfLearning() {
        val life = firstInvitation()
        life.hold(.8f)
        repeat(120) { frame ->
            life.frame(hand.copy(palmX = .14f * sin(frame * .08f)))
        }
        life.assertSingleAnswer()
        val saved = life.snapshot(born + 8_000)
        assertTrue(saved.skill.samples > 0)
        assertEquals(life.memory.invitations, saved.invitations)
        val restored = LifeUseCase(saved)
        restored.resume(born + 68_000)
        assertEquals(saved.invitations, restored.memory.invitations)
        restored.awaitMotion(Motion.INVITE, 10)
        assertEquals(saved.invitations.styles.single().copy(visits = 2),
            restored.memory.invitations.styles.single())

        restored.forgetMotion()
        restored.frame()
        assertNotEquals(Motion.INVITE, restored.motion)
        val cleared = restored.snapshot(born + 78_000)
        assertEquals(Memory(born).invitations, cleared.invitations)
        assertEquals(0, cleared.skill.samples)
        assertEquals(cleared.invitations, LifeUseCase(cleared).memory.invitations)
    }

    @Test
    fun unbrokenAttentionStillAllowsRestAndInvitationsResumeAfterWaking() {
        val life = firstInvitation()
        life.awaitMotion(Motion.REST, 90)
        val asleep = life.memory.invitations
        assertTrue(asleep.quiet > 0)
        assertEquals(0, asleep.answered + asleep.declined)
        repeat(4 * 60) {
            life.frame()
            assertEquals(Motion.REST, life.motion)
            assertEquals(asleep, life.memory.invitations)
        }
        life.awaitMotion(Motion.INVITE, 55)
        assertEquals(asleep.attempts + 1, life.memory.invitations.attempts)
    }

    private fun firstInvitation(): LifeUseCase {
        val life = LifeUseCase(Memory(born))
        life.awaitMotion(Motion.INVITE, 8)
        assertTrue("First invitation at ${life.time}s", life.time in 4f..7f)
        val book = life.memory.invitations
        assertEquals(1, book.attempts)
        assertEquals(0, book.answered + book.declined + book.quiet)
        assertEquals(1, book.styles.single().visits)
        assertEquals(0f, book.styles.single().score, 0f)
        return life
    }

    private fun LifeUseCase.assertSingleAnswer() {
        val book = memory.invitations
        assertEquals(1, book.attempts)
        assertEquals(1, book.answered)
        assertEquals(0, book.declined + book.quiet)
        val style = book.styles.single()
        assertEquals(1, style.visits)
        assertTrue(style.score > 0f && style.score <= 1f)
    }

    private fun LifeUseCase.frame(p: Posture? = calm, enabled: Boolean = true, seconds: Float = dt) {
        sense(p, seconds, enabled)
        step(seconds)
    }

    private fun LifeUseCase.hold(seconds: Float, p: Posture? = calm) {
        repeat((seconds * 60).roundToInt()) { frame(p) }
    }

    private fun LifeUseCase.changeDistance(delta: Float) {
        repeat(48) { frame(calm.copy(range = calm.range + delta * (it + 1) / 48)) }
    }

    private fun LifeUseCase.awaitMotion(expected: Motion, seconds: Int) {
        repeat(seconds * 60) {
            frame()
            if (motion == expected) return
        }
        fail("Expected $expected within $seconds seconds, got $motion at $time s")
    }
}
