package studio.mote.life.domain.model

import kotlin.math.abs
import kotlin.math.exp

/** Instantaneous geometry in the habitat's axes. Never written to disk. */
data class Posture(
    val range: Float, val facing: Float, val roll: Float, val lateral: Float,
    val height: Float, val palmX: Float? = null, val palmY: Float = 0f
)

enum class Reply(val label: String) {
    NONE(""), APPROACH("靠近你"), MIRROR("跟你歪头"), HAND("跟着你的手"),
    BACK("让开一点"), STARTLE("缩进深处")
}

/** A fast reflex sits above slower social responses. Silence never counts as rejection. */
class Encounter {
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
        if (p == null || p.range !in .1f..10f || !p.roll.isFinite() ||
            !p.facing.isFinite() || !p.lateral.isFinite() || !p.height.isFinite() ||
            p.palmX?.isFinite() == false || !p.palmY.isFinite() ||
            seconds !in .00001f..0.25f) {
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
        val inviting = looking && (p.palmX != null || mirroring || baseline - range > .09f || range < 1.04f)
        dwell = if (inviting) dwell + seconds else 0f
        if (speed > .84f + trust * .36f && looking) pause = 1.9f
        // Withdrawing just as the ray comes close shortens its next approach.
        val pullingBack = looking && speed < -.35f && engaged > .3f && engaged < 3.8f
        if (pullingBack) {
            learning = -.07f
            rest = 2.6f
        }
        reply = when {
            pause > 0f -> Reply.STARTLE
            p.range < .58f || rest > 0f -> Reply.BACK
            !looking || !inviting || dwell < .28f -> Reply.NONE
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
        if (engaged > 6f) rest = 2.1f
        val hand = reply == Reply.HAND
        tilt += ((if (reply == Reply.MIRROR) -p.roll.coerceIn(-26f, 26f) else 0f) - tilt) * k * .48f
        x += (((if (hand) p.palmX!! else p.lateral * .45f).coerceIn(-.235f, .235f)) - x) * k
        y += ((if (hand) p.palmY else p.height * .32f).coerceIn(-.09f,.104f) - y) * k
        depth = (.12f + trust * .085f).coerceAtMost((range - .56f).coerceAtLeast(0f))
    }
}
