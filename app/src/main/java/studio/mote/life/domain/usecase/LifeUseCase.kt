package studio.mote.life.domain.usecase

import studio.mote.life.domain.model.*
import kotlin.math.*

/** Integrates motion in metres and seconds. Reward is earned at contact, never on button press. */
class LifeUseCase(initial: Memory) {
    val encounter = Encounter(initial.skill)
    val invitation = Invitation(initial.born, initial.invitations)
    private var sensed = false

    private fun recordInvitation() {
        if (memory.invitations === invitation.book) return
        val note = when (invitation.result) {
            CallResult.ANSWER -> "你回应了它。它记住了这段游法。"
            CallResult.SPACE -> "你退远了，它给你留了些空间。"
            CallResult.QUIET -> "它等了一会儿，又自己游开了。"
            CallResult.NONE -> if (invitation.repeated) "它又游了一遍你回应过的弧线。" else "它试着用新的弧线招呼你。"
        }
        memory = memory.copy(invitations = invitation.book, note = note)
    }
    fun forgetMotion() {
        encounter.forgetMotion()
        invitation.forget()
        memory = memory.copy(skill = SkillMemory(), invitations = invitation.book, note = "已忘记游法和邀请，进食记录仍在。")
    }
    private var modeOn = false
    private var hasPose = false
    fun sense(p: Posture?, dt: Float, enabled: Boolean) {
        sensed = true
        modeOn = enabled
        hasPose = p != null
        // Only learn from gestures when free to respond. A meal or a nap takes priority.
        val available = enabled && !sleeping && food == null && time - fedAt > 1.7f &&
            time >= frightenedUntil && time - touched > 1.65f
        encounter.update(if (available) p else null, dt, memory.trust)
        val wasInviting = invitation.active
        invitation.update(if (available) p else null, dt, encounter,
            canStart = visiting == null && appetite < .79f && tired < .82f)
        recordInvitation()
        if (!wasInviting && encounter.learning != 0f) {
            memory = memory.copy(trust = (memory.trust + encounter.learning).coerceIn(0f, 1f),
                note = if (encounter.learning > 0f) "你们一起停留了一会儿。" else "你退开时，它也停了下来。")
        }
    }

    var memory = initial
        private set
    var motion = Motion.CRUISE
        private set
    private var elapsed = 0.0
    private var offeredAt = -10f
    var time = 0f
        private set
    var x = 0f
        private set
    var y = .032f
        private set
    var z = .07f
        private set
    var vx = 0f
        private set
    var vy = 0f
        private set
    private var vz = 0f
    private var bank = 0f
    val tilt get() = (bank + encounter.tilt).coerceIn(-26f, 26f)
    var food: Reef? = null
        private set
    private var visiting: Reef? = null
    private var staying = 0f
    private var fedAt = -10f
    private var touched = -10f
    private var frightenedUntil = 0f
    private var sleeping = false
    private var nextReturn = 5f
    private val phase = (initial.born % 997L) * .0063f
    private var appetite = initial.fullness
    private var tired = initial.fatigue
    private var message = ""
    private var messageUntil = 0f
    val status: String get() = when {
        messageUntil > time -> message
        motion == Motion.HUNT -> "游向" + food?.title.orEmpty()
        motion == Motion.TURN -> "回访" + visiting?.title.orEmpty()
        motion == Motion.INVITE -> when {
            invitation.waiting -> "等你回应"
            invitation.repeated -> "再游一次"
            else -> "邀请你"
        }
        invitation.result == CallResult.ANSWER -> "收到回应"
        motion == Motion.RESPOND -> encounter.reply.label
        modeOn && !hasPose -> "等待追踪"
        modeOn && motion == Motion.CRUISE -> if (memory.invitations.attempts == 0) "等它招呼" else "试试歪头"
        else -> motion.words
    }
    val wingRate get() = when (motion) {
        Motion.INVITE -> if (invitation.waiting) 2.05f else 5.4f
        Motion.REST -> 1.15f
        Motion.HIDE -> 8f
        else -> 3.65f + 6f * abs(vx) + 1.5f * (1f - appetite)
    }
    fun snapshot(now: Long) = memory.copy(saved = now, fullness = appetite, fatigue = tired, skill = encounter.skill)
    fun resume(now: Long) {
        val updated = memory.resume(now)
        appetite = updated.fullness
        tired = updated.fatigue
        memory = updated
    }
    fun pause(now: Long) { sense(null, 0f, false); memory = snapshot(now) }

    fun offer(reef: Reef): Boolean {
        message = when {
            food != null -> "先吃这一粒"
            appetite > .79f -> "还没消化完"
            else -> {
                invitation.cancel()
                offeredAt = time
                food = reef
                visiting = null
                sleeping = false
                tired = min(tired, .85f)
                messageUntil = 0f
                return true
            }
        }
        messageUntil = time + 1.3f
        return false
    }
    fun touch() {
        sleeping = false
        tired = min(tired, .85f)
        val scared = time - touched < 1.7f || time < frightenedUntil
        val answered = if (scared) { invitation.cancel(); false } else invitation.touch()
        if (scared) frightenedUntil = time + 4.5f - memory.trust
        memory = memory.copy(
            trust = (memory.trust + if (scared) -.16f else .065f).coerceIn(0f, 1f),
            note = if (scared) "它收起双翼，退到了深水里。" else "它抬头向你游来。"
        )
        if (answered) recordInvitation()
        messageUntil = 0f
        touched = time
    }

    fun step(seconds: Float) {
        if (!sensed) invitation.cancel()
        sensed = false
        if (!seconds.isFinite() || seconds <= 0f) return
        var left = min(.25f, seconds)
        while (left > 0f) {
            val h = min(left, 1f / 60)
            integrate(h)
            left -= h
        }
    }

    private fun integrate(h: Float) {
        elapsed += h.toDouble()
        time = elapsed.toFloat()
        appetite = max(0f, appetite - h * (.034f + abs(vx) * .028f))
        tired = (tired + h * (if (sleeping) -.13f else .014f + abs(vx) * .025f)).coerceIn(0f, 1f)
        if (sleeping && tired <= .06f) sleeping = false
        if (tired >= 1f && food == null) {
            invitation.cancel()
            sleeping = true
            visiting = null
            staying = 0f
        }
        if (!invitation.active && invitation.remaining == 0f && food == null && visiting == null && time >= nextReturn && appetite < .79f &&
            !sleeping && time >= frightenedUntil && time - touched > 2f) {
            visiting = memory.favorite
            staying = 0f
        }

        motion = when {
            time < frightenedUntil -> Motion.HIDE
            time - touched < 1.65f -> Motion.GREET
            encounter.reply == Reply.STARTLE -> Motion.RESPOND
            invitation.result == CallResult.SPACE -> Motion.YIELD
            encounter.reply == Reply.BACK -> Motion.RESPOND
            sleeping -> Motion.REST
            food != null -> Motion.HUNT
            time - fedAt < 1.7f -> Motion.EAT
            invitation.active -> Motion.INVITE
            encounter.reply != Reply.NONE -> Motion.RESPOND
            visiting != null -> Motion.TURN
            appetite > .79f -> Motion.FULL
            else -> Motion.CRUISE
        }

        if (motion != Motion.TURN) staying = 0f
        val reef = food ?: visiting
        val side = reef?.sign ?: 0
        val tx: Float
        val ty: Float
        val tz: Float
        var freeBank = 0f
        when (motion) {
            Motion.INVITE -> {
                tx = invitation.x
                ty = invitation.y
                tz = invitation.z
                freeBank = invitation.bank
            }
            Motion.YIELD -> { tx = .4f * x; ty = .036f; tz = -.075f }
            Motion.RESPOND -> {
                if (encounter.reply == Reply.STARTLE || encounter.reply == Reply.BACK) {
                    tx = -.06f * cos(phase)
                    ty = .074f
                    tz = -.115f
                } else {
                    tx = encounter.x
                    ty = encounter.y
                    tz = encounter.depth
                }
            }
            Motion.HUNT, Motion.TURN -> { tx = side * REEF_X; ty = FEED_Y; tz = FEED_Z }
            Motion.HIDE -> { tx = -.065f * cos(phase); ty = .108f; tz = -.117f }
            Motion.GREET -> { tx = .016f * sin(phase); ty = .05f; tz = .127f + .066f * memory.trust }
            Motion.EAT -> { tx = x; ty = -.036f; tz = .082f }
            Motion.REST -> { tx = .12f * (memory.favorite?.sign ?: 0); ty = -.118f; tz = .01f }
            else -> {
                val u = time * (.61f + .05f * sin(phase)) + phase
                val drift = encounter.model.freeSwim(x, y - .043f, z - .04f, vx, vy, vz)
                tx = .158f * sin(u) + .045f * sin(u * .47f) + .062f * drift[0]
                ty = (.043f + .045f * cos(1.58f * u) + .023f * sin(u * .36f) + .066f * drift[1])
                    .coerceIn(-.105f, .128f)
                tz = .04f + .074f * sin(.72f * u) + .031f * memory.trust + .046f * drift[3]
                freeBank = 18f * drift[2]
            }
        }
        bank += (freeBank - bank) * (1f - exp(-5f*h))
        // Near-critical damping gives the animal inertia without teleporting on reversal.
        val speed = when (motion) {
            Motion.HIDE -> 6.8f
            Motion.INVITE -> 6.4f
            Motion.RESPOND -> if (encounter.reply == Reply.STARTLE) 7.8f else 4.2f + 2f * min(1f, encounter.samples / 48f)
            Motion.REST -> 1.65f
            Motion.HUNT -> 3.45f
            else -> 2.75f
        }
        fun velocity(v: Float, dx: Float) = (v + h * speed * (speed * dx - 2f*v)).coerceIn(-.39f, .39f)
        vx = velocity(vx, tx-x)
        vy = velocity(vy, ty-y)
        vz = velocity(vz, tz-z)
        x += h*vx
        y += h*vy
        z += h*vz
        if (abs(x-tx) > .025f || abs(y-ty) > .025f || abs(z-tz) > .025f || reef == null) return
        if (motion == Motion.HUNT && time - offeredAt > .65f) {
            memory = memory.copy(
                left = memory.left + if (reef == Reef.LEFT) 1 else 0,
                right = memory.right + if (reef == Reef.RIGHT) 1 else 0,
                trace = memory.trace * .72f + side,
                trust = min(1f, memory.trust + .058f),
                note = "它在" + reef.title + "吃下了一粒光。"
            )
            appetite = min(1f, appetite + .355f)
            food = null
            fedAt = time
            nextReturn = time + 5f
            motion = Motion.EAT
        } else if (motion == Motion.TURN) {
            staying += h
            if (staying >= 1.65f) {
                memory = memory.copy(returns = memory.returns+1, note = reef.title + "没有食物，它还是回来了。")
                visiting = null
                nextReturn = time + 17f + 6f*appetite
                motion = Motion.CRUISE
            }
        }
    }
    companion object {
        const val REEF_X = .30f
        const val FEED_Y = -.092f
        const val FEED_Z = .075f
    }
}
