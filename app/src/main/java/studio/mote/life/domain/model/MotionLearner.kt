package studio.mote.life.domain.model

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Predict 300 ms of displacement from the present pose and velocity.
 * Normalized LMS updates only from later observations, never from our own movement.
 * Hands and unassisted head movements have separate 4 x 8 maps.
 */
internal class MotionLearner(initial: SkillMemory) {
    private val weights = initial.weights.copyOf()
    var samples = initial.samples
        private set
    fun snapshot() = SkillMemory(samples, weights.copyOf())

    // Only these bounded working buffers contain transient normalized geometry.
    private val cruise = FloatArray(8)
    private val drift = FloatArray(4)
    private val previous = FloatArray(4)
    private val now = FloatArray(4)
    private val velocity = FloatArray(4)
    private val features = FloatArray(8)
    private val past = Array(HORIZON) { FloatArray(8) }
    private var cursor = 0
    private var count = 0
    private var palmOriginX = 0f
    private var palmOriginY = 0f
    private var source = -1
    private var remainder = 0f
    private var energy = 0f
    val target = FloatArray(4)
    var extending = false
        private set
    private var extension = 0f
    val moving get() = energy > .13f

    fun release() {
        if (source == -1) return
        source = -1
        palmOriginX = 0f
        palmOriginY = 0f
        remainder = 0f
        count = 0
        cursor = 0
        energy = 0f
        extending = false
        extension = 0f
        previous.fill(0f)
        now.fill(0f)
        velocity.fill(0f)
        features.fill(0f)
        target.fill(0f)
        for (row in past) row.fill(0f)
    }

    fun forget() {
        release()
        weights.fill(0f)
        drift.fill(0f)
        samples = 0
    }

    private fun predict(row: Int, inputs: FloatArray, channel: Int = source): Float {
        val base = row * SkillMemory.FEATURES + channel
        var result = 0f
        for (j in 0..7) result += inputs[j] * weights[base + j]
        return result.coerceIn(-1.6f, 1.6f)
    }

    /** Read only. Apply familiar curvature and timing to spontaneous swimming.
     * The habitat supplies the current body state. It is never used as a training label. */
    fun freeSwim(x: Float, y: Float, z: Float, vx: Float, vy: Float, vz: Float): FloatArray {
        if (samples == 0) return drift
        cruise[0] = (x / WIDTH).coerceIn(-1f, 1f)
        cruise[1] = (y / HEIGHT).coerceIn(-1f, 1f)
        cruise[2] = (-vx * 2f).coerceIn(-1f, 1f)
        cruise[3] = (z / REACH).coerceIn(-1f, 1f)
        cruise[4] = vx / (3.5f * WIDTH)
        cruise[5] = vy / (3.5f * HEIGHT)
        cruise[6] = 0f
        cruise[7] = vz / (3.5f * REACH)
        val gain = min(1f, samples / 60f)
        for (i in 0..3) {
            drift[i] = gain * (predict(i, cruise, 0) + predict(i, cruise, 8)).coerceIn(-1f, 1f)
        }
        return drift
    }

    private fun train(old: FloatArray) {
        var norm = .22f
        for (v in old) norm += v * v
        var distance = 0f
        for (j in 0..3) {
            val change = features[j] - old[j]
            distance += change * change
        }
        // Reject sensor jitter and stationary hands rather than training on idle frames.
        if (distance < .0036f) return
        for (i in 0..3) {
            val error = (features[i] - old[i] - predict(i, old)).coerceIn(-1.35f, 1.35f)
            val gain = .18f * error / norm
            val base = i * SkillMemory.FEATURES + source
            for (j in 0..7) {
                weights[base + j] = (weights[base + j] * .9994f + gain * old[j]).coerceIn(-4f, 4f)
            }
        }
        samples = min(1_000_000, samples + 1)
    }

    fun observe(hand: Boolean, x: Float, y: Float, roll: Float, reach: Float, dt: Float) {
        val channel = if (hand) 8 else 0
        if (source != channel || extending) release()
        // Slide the hand's reference frame only at a habitat edge. A seated user can
        // draw below the centre of the volume without flattening every sample to -1.
        if (hand) {
            palmOriginX = palmOriginX.coerceIn(x - WIDTH, x + WIDTH)
            palmOriginY = palmOriginY.coerceIn(y - HEIGHT, y + HEIGHT)
        }
        now[0] = ((x - palmOriginX) / WIDTH).coerceIn(-1f, 1f)
        now[1] = ((y - palmOriginY) / HEIGHT).coerceIn(-1f, 1f)
        now[2] = (roll / ROLL).coerceIn(-1f, 1f)
        now[3] = (reach / REACH).coerceIn(-1f, 1f)
        if (source == -1) {
            source = channel
            now.copyInto(previous)
        }
        val alpha = 1f - exp(-dt * 10f)
        var movement = 0f
        for (i in 0..3) {
            val rate = ((now[i] - previous[i]) / (dt * 3.5f)).coerceIn(-1.6f, 1.6f)
            velocity[i] += (rate - velocity[i]) * alpha
            movement += velocity[i] * velocity[i]
        }
        energy = sqrt(movement)
        // Resample at 20 Hz so a faster display doesn't learn a different gesture.
        remainder += dt
        while (remainder >= PERIOD) {
            remainder -= PERIOD
            val u = (1f - remainder / dt).coerceIn(0f, 1f)
            for (i in 0..3) {
                features[i] = previous[i] + u * (now[i] - previous[i])
                features[i+4] = velocity[i]
            }
            val old = past[cursor]
            if (count == HORIZON) train(old) else count++
            features.copyInto(old)
            cursor = (cursor + 1) % HORIZON
        }
        for (i in 0..3) {
            features[i] = now[i]
            features[i+4] = velocity[i]
        }
        val confidence = min(1f, samples / 42f) * min(1f, energy * 3.2f)
        for (i in 0..3) {
            val lead = predict(i, features) * confidence
            target[i] = (now[i] + .82f * lead).coerceIn(-1f, 1f)
        }
        now.copyInto(previous)
    }

    /** Finish a gesture after the invitation ends. Stop on uncertainty or loss of tracking. */
    fun extend(dt: Float): Boolean {
        if (source == -1 || samples < 16 || !moving || extension >= .9f) return false
        if (!extending) {
            var signal = 0f
            for (i in 0..3) signal += abs(predict(i, features))
            if (signal < .13f) return false
            extending = true
        }
        extension += dt
        val amplitude = 1f - (extension / .9f).coerceAtMost(1f)
        for (i in 0..3) now[i] = (predict(i, features) * amplitude).coerceIn(-.95f, .95f)
        for (i in 0..3) {
            features[i] = (features[i] + now[i] * dt / .30f).coerceIn(-1f, 1f)
            features[i + 4] += (now[i] - features[i + 4]) * (1f - exp(-dt * 7f))
            target[i] = (features[i] + .58f * now[i]).coerceIn(-1f, 1f)
        }
        return true
    }

    companion object {
        private const val PERIOD = .05f
        private const val HORIZON = 6
        const val WIDTH = .235f
        const val HEIGHT = .104f
        const val ROLL = 26f
        const val REACH = .42f
    }
}
