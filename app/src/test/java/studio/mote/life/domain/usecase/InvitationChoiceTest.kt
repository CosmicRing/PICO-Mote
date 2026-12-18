package studio.mote.life.domain.usecase

import org.junit.Assert.*
import org.junit.Test
import studio.mote.life.domain.model.*
import kotlin.math.*

class InvitationChoiceTest {
    private val still = Posture(1.36f, 1f, 0f, 0f, 0f)

    private fun LifeUseCase.frames(n: Int, fps: Int = 60, input: (Int) -> Posture = { still }) {
        repeat(n) {
            sense(input(it), 1f / fps, true)
            step(1f / fps)
        }
    }

    private fun LifeUseCase.nextCall(fps: Int): CallStyle {
        repeat(7 * fps) {
            frames(1, fps)
            if (invitation.active) return invitation.style!!
        }
        error("No invitation")
    }

    // Race the same animal against itself. Hold seed, clock, body and skill fixed,
    // and vary only its earlier experience of a response.
    @Test fun changingTheResponseChangesTheNextPhysicalPath() {
        for (fps in listOf(30, 60, 72, 90)) {
            val seed = Memory(1_711_222_333_000L)
            fun experience(direction: Int): InvitationMemory {
                val subject = LifeUseCase(seed)
                subject.nextCall(fps)
                subject.frames(fps, fps)
                subject.frames(fps, fps) {
                    still.copy(range = still.range + .18f * direction * min(1f, it / (.72f * fps)))
                }
                val book = subject.memory.invitations
                assertEquals(1, book.answered + book.declined)
                return InvitationCodec.decode(InvitationCodec.encode(book))
            }
            val close = experience(-1)
            val away = experience(1)
            val a = LifeUseCase(seed.copy(invitations = close))
            val b = LifeUseCase(seed.copy(invitations = away))
            val selected = a.nextCall(fps)
            val other = b.nextCall(fps)
            assertEquals(close.styles.single().copy(visits = 2), selected)
            assertNotEquals(selected.copy(score = 0f, visits = 1), other)
            var gap = 0f
            repeat(2 * fps) {
                a.frames(1, fps)
                b.frames(1, fps)
                gap = max(gap, sqrt((a.x-b.x).pow(2)+(a.y-b.y).pow(2)+(a.z-b.z).pow(2)))
            }
            println("invitation at $fps Hz, peak path separation = ${gap*1000} mm")
            assertTrue(gap > .015f)
        }
    }

    @Test fun demonstrationsShapeAnUntriedInvitationBeforeAnyFeedback() {
        val seed = Memory(1_711_222_333_000L)
        fun teach(sign: Int): CallStyle {
            val ray = LifeUseCase(seed)
            ray.frames(840) {
                val t = it * 2 * PI * .65 / 60
                still.copy(palmX = .14f * sin(t).toFloat(), palmY = sign * .07f * cos(t).toFloat())
            }
            assertEquals(0, ray.memory.invitations.attempts)
            return LifeUseCase(seed.copy(skill = ray.encounter.skill)).nextCall(60)
        }
        val a = teach(1)
        val b = teach(-1)
        assertTrue(abs(a.lift-b.lift) + abs(a.curl-b.curl) > .1f)
    }

    @Test fun thirtyMinutesOfResponsesKeepTheRepertoireBoundedAndLeaveTimeToSleep() {
        val ray = LifeUseCase(Memory(1_711_222_333_000L))
        var sleeping = 0
        var repeated = 0
        var novel = 0
        repeat(30 * 60 * 60) {
            val invite = ray.invitation
            val respond = invite.active && invite.age >= .9f
            ray.frames(1) { if (respond) still.copy(palmX = .1f) else still }
            if (ray.motion == Motion.REST) sleeping++
            if (invite.active && invite.age == 0f) {
                if (invite.repeated) repeated++ else novel++
            }
            assertTrue(ray.x.isFinite() && abs(ray.x) < .36f && abs(ray.y) < .17f && abs(ray.z) < .24f)
        }
        val m = ray.memory.invitations
        println("simulated 30 min, attempts=${m.attempts}, answered=${m.answered}, repeats=$repeated, new=$novel")
        assertTrue(sleeping > 60 && repeated > 5 && novel > 4)
        assertEquals(4, m.styles.size)
        assertEquals(0, ray.encounter.samples)
        assertEquals(m, InvitationCodec.decode(InvitationCodec.encode(m)))
    }
}