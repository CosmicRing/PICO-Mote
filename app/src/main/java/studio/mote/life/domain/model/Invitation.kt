package studio.mote.life.domain.model

import kotlin.math.*
import kotlin.random.Random

/** Motor parameters, not sampled positions. Only this small repertoire survives a restart. */
data class CallStyle(
    val swing: Float, val lift: Float, val curl: Float, val pace: Float, val reach: Float,
    val score: Float = 0f, val visits: Int = 0
)
data class InvitationMemory(
    val attempts: Int = 0, val answered: Int = 0, val declined: Int = 0, val quiet: Int = 0,
    val styles: List<CallStyle> = emptyList()
)

enum class CallResult { NONE, ANSWER, SPACE, QUIET }

/**
 * One invitation at a time. Only a new, sustained change AFTER the signal can
 * update its score. A broken observation window is censored, not a refusal.
 */
class Invitation internal constructor(private val born: Long, initial: InvitationMemory) {
    var book = initial
        private set
    private var slot = -1
    val active get() = slot >= 0
    val style get() = book.styles.getOrNull(slot)
    var repeated = false
        private set
    var age = 0f
        private set
    private val duration get() = 2.05f - .4f * (style?.pace ?: 0f)
    val waiting get() = active && age >= duration
    var result = CallResult.NONE
        private set
    var remaining = 0f
        private set
    private var pending = 0f
    private var still = 0f
    private var refRange = 0f
    private var refX = 0f
    private var refY = 0f
    private var near = 0f
    private var far = 0f
    private var palm = 0f
    private var silences = 0

    // A forward curl slows to a hover. Each path comes from five continuous
    // coefficients. Keep the same coefficients when trying a successful signal again.
    var x = 0f
        private set
    var y = 0f
        private set
    var z = 0f
        private set
    var bank = 0f
        private set
    val glint get() = if (active) {
        if (waiting) .22f else .16f + .23f * sin(PI.toFloat() * age / duration).pow(2)
    } else if (result == CallResult.ANSWER) .33f * (remaining / 1.8f) else 0f

    private fun move() {
        val a = style ?: return
        val t = min(1f, age / duration)
        val arc = sin(PI.toFloat() * t)
        val turn = sin(2f * PI.toFloat() * t)
        val lean = t * t * (3f - 2f * t)
        x = .17f * a.swing * arc + .074f * a.curl * turn + .024f * a.swing * lean
        y = .036f + .083f * a.lift * arc - .048f * a.swing * turn + .012f * lean
        z = .048f + (.082f + .034f * a.reach) * lean + .032f * arc
        bank = 19f * a.swing * arc + 12f * a.curl * turn + 6f * a.lift * lean
    }

    // At cold start sample a new movement. After practice, also probe the actual
    // learned dynamics of the animal. These queries never update the learner.
    private fun invent(rng: Random, model: MotionLearner): CallStyle {
        fun noise() = rng.nextFloat() * 2f - 1f
        fun mix(v: Float) = (.76f * v + .8f * noise()).coerceIn(-1f, 1f)
        val right = model.freeSwim(0f, 0f, 0f, .32f, 0f, 0f)
        val lift = mix(right[1])
        val reach = mix(right[3])
        val curl = mix(right[1] - right[2] * .4f)
        val up = model.freeSwim(0f, 0f, 0f, 0f, .26f, 0f)
        val lean = mix(up[0])
        val swing = if (lean < 0f) -.42f + .58f * lean else .42f + .58f * lean
        return CallStyle(swing, lift, curl, mix(up[1]), reach)
    }

    private fun begin(p: Posture, model: MotionLearner) {
        val rng = Random(born xor (book.attempts.toLong() * 1_000_003L))
        val styles = book.styles.toMutableList()
        val best = styles.indices.maxByOrNull { styles[it].score } ?: -1
        // Reuse good responses, but keep exploring. Retire the weakest when full.
        repeated = best >= 0 && styles[best].score > .08f &&
            (styles[best].visits == 1 || rng.nextFloat() < .52f + .36f * styles[best].score)
        if (repeated) slot = best else {
            val fresh = invent(rng, model)
            if (styles.size < 4) {
                slot = styles.size
                styles.add(fresh)
            } else {
                slot = styles.indices.filter { it != best || styles[best].score <= 0f }
                    .minBy { styles[it].score }
                styles[slot] = fresh
            }
        }
        styles[slot] = styles[slot].copy(visits = styles[slot].visits + 1)
        book = book.copy(attempts = book.attempts + 1, styles = styles)
        refRange = p.range
        age = 0f
        near = 0f
        far = 0f
        palm = 0f
        result = CallResult.NONE
        move()
    }

    private fun finish(outcome: CallResult) {
        val choices = book.styles.toMutableList()
        if (outcome != CallResult.QUIET) {
            val reward = if (outcome == CallResult.ANSWER) 1f else -1f
            val a = choices[slot]
            choices[slot] = a.copy(score = .46f * a.score + .54f * reward)
        }
        silences = if (outcome == CallResult.QUIET) min(3, silences + 1) else 0
        book = when (outcome) {
            CallResult.ANSWER -> book.copy(answered = book.answered + 1, styles = choices)
            CallResult.SPACE -> book.copy(declined = book.declined + 1, styles = choices)
            CallResult.QUIET -> book.copy(quiet = book.quiet + 1)
            else -> return
        }
        result = outcome
        remaining = if (outcome == CallResult.QUIET) 0f else 1.8f
        pending = when (outcome) {
            CallResult.ANSWER -> 6f
            CallResult.SPACE -> 28f
            else -> 8f + 9f * silences
        }
        slot = -1
        still = 0f
    }

    internal fun cancel() {
        if (active) pending = max(pending, 4f)
        slot = -1
        still = 0f
        remaining = 0f
        result = CallResult.NONE
    }

    internal fun forget() {
        cancel()
        pending = 0f
        silences = 0
        repeated = false
        book = InvitationMemory()
    }

    internal fun touch(): Boolean {
        if (!active || age < .45f) { cancel(); return false }
        finish(CallResult.ANSWER)
        return true
    }

    internal fun update(p: Posture?, dt: Float, e: Encounter, canStart: Boolean) {
        if (p == null || !p.usable(dt) || p.facing < .85f || p.range !in .65f..3.4f ||
            e.reply == Reply.STARTLE) {
            cancel()
            return
        }
        pending = max(0f, pending - dt)
        remaining = max(0f, remaining - dt)
        if (remaining == 0f) result = CallResult.NONE
        if (!active) {
            if (pending > 0f || !canStart || p.range < .95f || p.palmX != null || abs(p.roll) > 8f ||
                e.reply !in IDLE || e.model.moving || book.attempts == Int.MAX_VALUE) {
                still = 0f
                return
            }
            if (still == 0f || abs(p.range - refRange) > .038f ||
                abs(p.lateral - refX) > .045f || abs(p.height - refY) > .045f) {
                refRange = p.range
                refX = p.lateral
                refY = p.height
                still = 0f
            }
            still += dt
            if (still >= 4.4f) begin(p, e.model)
            return
        }
        age += dt
        val delta = refRange - p.range
        // Ignore pre-existing movement and implausible jumps. A user who turns
        // away, or an interrupted sensor stream, gives us no preference evidence.
        if (abs(delta) > .55f || (age < .4f && (abs(delta) > .055f || p.palmX != null))) {
            cancel()
            return
        }
        if (age >= .4f) {
            near = if (delta >= .10f) near + dt else 0f
            far = if (delta <= -.115f) far + dt else 0f
            palm = if (p.palmX != null && delta > -.055f) palm + dt else 0f
        }
        when {
            far >= .23f -> finish(CallResult.SPACE)
            near >= .22f || palm >= .34f -> finish(CallResult.ANSWER)
            age >= 6.8f -> finish(CallResult.QUIET)
            else -> move()
        }
    }

    private companion object {
        val IDLE = setOf(Reply.NONE, Reply.APPROACH)
    }
}