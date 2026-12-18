package studio.mote.life.domain.model

import java.nio.ByteBuffer
import java.util.Base64
import java.util.zip.CRC32

/** Big-endian 32-bit fields: version, sample count, 64 float weights, CRC32. */
class SkillMemory(val samples: Int = 0, val weights: FloatArray = FloatArray(SIZE)) {
    override fun equals(other: Any?) = other is SkillMemory &&
        samples == other.samples && weights.contentEquals(other.weights)

    override fun hashCode() = 31 * samples + weights.contentHashCode()

    private fun valid() = samples in 0..1_000_000 && weights.size == SIZE &&
        weights.all { it.isFinite() && it in -4f..4f }

    fun encode(): String {
        require(valid()) { "Invalid skill memory" }
        val buffer = ByteBuffer.allocate(RECORD_BYTES).putInt(VERSION).putInt(samples)
        for (weight in weights) buffer.putFloat(weight)
        buffer.putInt(checksum(buffer.array()))
        return Base64.getEncoder().encodeToString(buffer.array())
    }

    companion object {
        const val FEATURES = 16
        const val OUTPUTS = 4
        const val SIZE = FEATURES * OUTPUTS
        private const val VERSION = 1
        private const val PAYLOAD_BYTES = 2 * Int.SIZE_BYTES + SIZE * Float.SIZE_BYTES
        private const val RECORD_BYTES = PAYLOAD_BYTES + Int.SIZE_BYTES
        private const val TEXT_LENGTH = ((RECORD_BYTES + 2) / 3) * 4

        private fun checksum(bytes: ByteArray) =
            CRC32().apply { update(bytes, 0, PAYLOAD_BYTES) }.value.toInt()

        fun decode(text: String?): SkillMemory {
            if (text == null || text.length != TEXT_LENGTH) return SkillMemory()
            val bytes = try {
                Base64.getDecoder().decode(text)
            } catch (_: IllegalArgumentException) {
                return SkillMemory()
            }
            // Reject noncanonical padding bits too, even if they decode to the same bytes.
            if (bytes.size != RECORD_BYTES || Base64.getEncoder().encodeToString(bytes) != text)
                return SkillMemory()
            val buffer = ByteBuffer.wrap(bytes)
            if (buffer.int != VERSION || buffer.getInt(PAYLOAD_BYTES) != checksum(bytes))
                return SkillMemory()
            val memory = SkillMemory(buffer.int, FloatArray(SIZE) { buffer.float })
            return if (memory.valid()) memory else SkillMemory()
        }
    }
}
