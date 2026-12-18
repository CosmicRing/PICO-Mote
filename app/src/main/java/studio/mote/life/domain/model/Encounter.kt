package studio.mote.life.domain.model

import kotlin.math.abs
import kotlin.math.exp

/** Instantaneous geometry in the habitat's axes. Never written to disk. */
data class Posture(
    val range: Float, val facing: Float, val roll: Float, val lateral: Float,
    val height: Float, val palmX: Float? = null, val palmY: Float = 0f
) {
    internal fun usable(dt: Float) = range in .1f..10f && roll.isFinite() && facing.isFinite() &&
        lateral.isFinite() && height.isFinite() && palmX?.isFinite() != false && palmY.isFinite() &&
        dt in .00001f..0.08f
}

enum class Reply(val label: String) {
    NONE(""), APPROACH("靠近你"), MIRROR("跟你歪头"), HAND("跟着你的手"),
    BACK("让开一点"), STARTLE("缩进深处"), CONTINUE("接着游")
}

/** A fast reflex sits above slower social responses. Silence never counts as rejection. */
class Encounter(initial: SkillMemory = SkillMemory()) {
    internal val model = MotionLearner(initial)
    val skill get() = model.snapshot()
    val samples get() = model.samples
    fun forgetMotion() = model.forget()
    private var startX = 0f
    private var startY = 0f
    private var wasHand = false
    private var retreatDistance = 0f
    var reply = Reply.NONE
        private set
    var tilt = 0f
        private set
    var x = 0f
        private set
    var y = 0f
        private set
    var depth = 0f
        private set
    var learning = 0f
        private set
    private var baseline = 0f
    private var range = 0f
    private var dwell = 0f
    private var pause = 0f
    private var rest = 0f
    private var engaged = 0f
    private var rewarded = false
    private var interaction = 0f

    fun update(p: Posture?, seconds: Float, trust: Float) {
        learning = 0f
        if (p == null || !p.usable(seconds)) {
            model.release()
            wasHand = false
            retreatDistance = 0f
            x = 0f
            y = 0f
            depth = 0f
            reply = Reply.NONE
            interaction = 0f
            baseline = 0f
            pause = 0f
            rest = 0f
            engaged = 0f
            dwell = 0f
            tilt = 0f
            rewarded = false
            return
        }
        if (baseline == 0f || abs(range-p.range) > .85f) {
            model.release()
            startX = p.lateral
            startY = p.height
            wasHand = false
            retreatDistance = 0f
            reply = Reply.NONE
            pause = 0f
            rest = 0f
            interaction = 0f
            baseline = p.range
            range = p.range
            dwell = 0f
            engaged = 0f
            rewarded = false
        }
        val k = 1f - exp(-seconds * 8f)
        val speed = (range - p.range) * k / seconds
        range += (p.range - range) * k
        pause = (pause - seconds).coerceAtLeast(0f)
        rest = (rest - seconds).coerceAtLeast(0f)
        val looking = p.facing > .82f
        val mirroring = looking && abs(p.roll) > (if (reply == Reply.MIRROR) 6f else 11f)
        val shifted = abs(p.lateral - startX) > .08f || abs(p.height - startY) > .08f
        val inviting = looking && (p.palmX != null || mirroring || shifted || baseline - range > .09f || range < 1.04f)
        dwell = if (inviting) dwell + seconds else 0f
        if (speed > .84f + trust * .36f && looking) pause = 1.9f
        // Withdrawing just as the ray comes close shortens its next approach.
        retreatDistance = if (looking && engaged > .3f && speed < -.20f)
            retreatDistance - speed * seconds else 0f
        val pullingBack = retreatDistance > .06f && speed < -.35f && engaged < 3.8f
        if (pullingBack) {
            learning = -.07f
            rest = 2.6f
        }
        // A valid head pose and facing the animal remain necessary throughout a continuation.
        val released = (wasHand && p.palmX == null) || !inviting || model.extending
        wasHand = p.palmX != null
        reply = when {
            pause > 0f -> Reply.STARTLE
            p.range < .58f || rest > 0f -> Reply.BACK
            !looking -> Reply.NONE
            released && p.palmX == null && !mirroring && model.extend(seconds) -> Reply.CONTINUE
            !inviting || dwell < .28f -> Reply.NONE
            p.palmX != null -> Reply.HAND
            mirroring -> Reply.MIRROR
            else -> Reply.APPROACH
        }
        val social = reply == Reply.HAND || reply == Reply.APPROACH || reply == Reply.MIRROR
        engaged = if (social) engaged + seconds else 0f
        interaction = if (reply == Reply.HAND || reply == Reply.MIRROR) interaction + seconds else 0f
        if (interaction > 2.4f && !rewarded) {
            rewarded = true
            learning = .04f
        }
        if (!inviting) rewarded = false
        if (social) {
            val hand = p.palmX != null
            model.observe(hand, p.palmX ?: (p.lateral * .45f), if (hand) p.palmY else p.height * .32f,
                -p.roll, baseline - range, seconds)
        } else if (reply != Reply.CONTINUE) model.release()
        if (engaged > 6f && !model.moving) rest = 2.1f
        val goal = model.target
        tilt += (goal[2] * MotionLearner.ROLL - tilt) * k * .48f
        x += (goal[0] * MotionLearner.WIDTH - x) * k
        y += ((goal[1] * MotionLearner.HEIGHT).coerceAtLeast(-.09f) - y) * k
        val reach = (.12f + trust * .085f + .052f * goal[3]).coerceAtMost(.205f)
        depth = reach.coerceAtMost((p.range - .56f).coerceAtLeast(0f))
    }
}
