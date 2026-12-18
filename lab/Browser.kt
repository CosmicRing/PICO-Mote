@file:OptIn(ExperimentalJsExport::class)
import studio.mote.life.domain.model.*
import studio.mote.life.domain.usecase.LifeUseCase
import kotlin.math.PI

private fun decodeCalls(a: FloatArray?): InvitationMemory {
    if (a == null || a.size !in 4..32 || (a.size - 4) % 7 != 0 ||
        (0..3).any { a[it] !in 0f..10_000_000f || a[it] % 1f != 0f } ||
        a[1] + a[2] + a[3] > a[0]) return InvitationMemory()
    val styles = mutableListOf<CallStyle>()
    for (i in 4 until a.size step 7) {
        if ((i..i+5).any { a[it] !in -1f..1f } || a[i+6] !in 0f..a[0] || a[i+6]%1f != 0f)
            return InvitationMemory()
        styles.add(CallStyle(a[i], a[i+1], a[i+2], a[i+3], a[i+4], a[i+5], a[i+6].toInt()))
    }
    return InvitationMemory(a[0].toInt(), a[1].toInt(), a[2].toInt(), a[3].toInt(), styles)
}

@JsExport
class Swim(count: Int, raw: FloatArray, calls: FloatArray? = null) {
    private val seed = if (count in 0..1000000 && raw.size == SkillMemory.SIZE &&
        raw.all { it.isFinite() && it in -4f..4f }) SkillMemory(count, raw) else SkillMemory()
    private val animal = LifeUseCase(Memory(1614145012000L, skill = seed, invitations = decodeCalls(calls)))
    private var phase = 0f
    private val row = FloatArray(15)
    private val call get() = animal.invitation
    val attempts get() = call.book.attempts
    val answered get() = call.book.answered
    val declined get() = call.book.declined
    val quiet get() = call.book.quiet
    val inviting get() = call.active
    fun repertoire(): FloatArray {
        val values = mutableListOf(attempts.toFloat(), answered.toFloat(), declined.toFloat(), quiet.toFloat())
        for (a in call.book.styles) {
            values.addAll(listOf(a.swing, a.lift, a.curl, a.pace, a.reach, a.score, a.visits.toFloat()))
        }
        return values.toFloatArray()
    }
    val samples: Int get() = animal.encounter.samples
    fun weights() = animal.encounter.skill.weights
    fun forget() = animal.forgetMotion()
    fun wake() = animal.touch()

    fun step(dt: Float, tracking: Boolean, hand: Boolean, x: Float, y: Float,
             range: Float, roll: Float): FloatArray {
        val input = if (tracking) Posture(range, 1f, roll, 0f, 0f, if (hand) x else null, y) else null
        animal.sense(input, dt, true)
        animal.step(dt.coerceAtMost(.12f))
        phase = (phase + dt.coerceAtMost(.12f) * animal.wingRate) % (PI.toFloat() * 100f)
        val e = animal.encounter
        row[0] = range
        row[1] = roll
        row[2] = if (hand) x else -1f
        row[3] = y
        row[4] = animal.x
        row[5] = animal.y
        row[6] = animal.z
        row[7] = animal.vx
        row[8] = animal.vy
        row[9] = animal.tilt
        row[10] = phase
        row[11] = animal.time
        row[12] = animal.memory.trust
        row[13] = when (animal.motion) {
            Motion.INVITE -> if (call.waiting) 10f else if (call.repeated) 11f else 9f
            Motion.YIELD -> 13f
            Motion.REST -> 7f
            Motion.GREET -> 8f
            Motion.HIDE -> 5f
            else -> if (call.result == CallResult.ANSWER) 12f else e.reply.ordinal.toFloat()
        }
        row[14] = call.glint
        return row
    }
}