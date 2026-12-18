@file:OptIn(ExperimentalJsExport::class)
import studio.mote.life.domain.model.*
import studio.mote.life.domain.usecase.LifeUseCase
import kotlin.math.PI

@JsExport
class Swim(count: Int, raw: FloatArray) {
    private val seed = if (count in 0..1000000 && raw.size == SkillMemory.SIZE &&
        raw.all { it.isFinite() && it in -4f..4f }) SkillMemory(count, raw) else SkillMemory()
    private val animal = LifeUseCase(Memory(1614145012000L, skill = seed))
    private var phase = 0f
    private val row = FloatArray(14)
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
            Motion.REST -> 7f
            Motion.GREET -> 8f
            Motion.HIDE -> 5f
            else -> e.reply.ordinal.toFloat()
        }
        return row
    }
}