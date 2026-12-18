package studio.mote.life.domain.model

import java.nio.ByteBuffer
import java.util.Base64
import java.util.zip.CRC32
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SkillMemoryTest {
    private val weights = FloatArray(SkillMemory.SIZE) { (it - 32) / 8f }.apply {
        this[1] = -0f
        this[2] = Float.MIN_VALUE
        this[lastIndex] = 4f
    }
    private val saved = SkillMemory(42, weights).encode()

    @Test
    fun roundTripPreservesEveryBitAtBothSampleLimits() {
        for (count in listOf(0, 42, 1_000_000)) {
            val encoded = SkillMemory(count, weights).encode()
            val restored = SkillMemory.decode(encoded)
            assertEquals(count, restored.samples)
            assertArrayEquals(weights, restored.weights, 0f)
            assertEquals(encoded, restored.encode())
        }
    }

    @Test
    fun rejectsMissingMalformedTruncatedAndOversizedRecords() {
        for (text in listOf(null, "", "!".repeat(saved.length), saved.dropLast(1),
            saved + "=", saved.repeat(1_000), saved.dropLast(2) + "AA")) {
            assertBlank(text)
        }
    }

    @Test
    fun detectsCorruptionInSampleCountWeightOrChecksum() {
        val source = Base64.getDecoder().decode(saved)
        for (index in listOf(7, 11, source.lastIndex)) {
            val bytes = source.copyOf()
            bytes[index] = (bytes[index].toInt() xor 1).toByte()
            assertBlank(Base64.getEncoder().encodeToString(bytes))
        }
    }

    @Test
    fun validChecksumCannotOverrideVersionOrValueLimits() {
        assertBlank(rewrite { putInt(0, 2) })
        for (count in listOf(-1, 1_000_001)) {
            assertBlank(rewrite { putInt(4, count) })
            assertThrows(IllegalArgumentException::class.java) { SkillMemory(count).encode() }
        }
        for (bad in listOf(Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, -4.01f, 4.01f)) {
            assertBlank(rewrite { putFloat(8, bad) })
            val memory = SkillMemory()
            memory.weights[memory.weights.lastIndex] = bad
            assertThrows(IllegalArgumentException::class.java) { memory.encode() }
        }
    }

    @Test
    fun encoderRequiresExactlyOneWeightPerFeatureAndOutput() {
        for (size in listOf(0, SkillMemory.SIZE - 1, SkillMemory.SIZE + 1)) {
            assertThrows(IllegalArgumentException::class.java) { SkillMemory(1, FloatArray(size)).encode() }
        }
    }

    private fun rewrite(edit: ByteBuffer.() -> Unit): String {
        val bytes = Base64.getDecoder().decode(saved)
        val payload = bytes.size - Int.SIZE_BYTES
        val buffer = ByteBuffer.wrap(bytes).apply(edit)
        buffer.putInt(payload, CRC32().apply { update(bytes, 0, payload) }.value.toInt())
        return Base64.getEncoder().encodeToString(bytes)
    }

    private fun assertBlank(text: String?) {
        val memory = SkillMemory.decode(text)
        assertEquals(0, memory.samples)
        assertArrayEquals(FloatArray(SkillMemory.SIZE), memory.weights, 0f)
    }
}
