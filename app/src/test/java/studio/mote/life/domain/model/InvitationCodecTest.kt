package studio.mote.life.domain.model

import java.nio.ByteBuffer
import java.util.Base64
import java.util.zip.CRC32
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class InvitationCodecTest {
    private val style = CallStyle(-1f, .75f, -.25f, .5f, 1f, -.6f, 3)
    private val book = InvitationMemory(7, 2, 1, 3, listOf(style))
    private val saved = InvitationCodec.encode(book)

    @Test
    fun preservesInterruptedCallsAndEveryRepertoireSize() {
        roundTrip(InvitationMemory())
        for (n in 0..4) {
            val styles = List(n) { style.copy(score = it * .5f - 1f, visits = it) }
            roundTrip(book.copy(styles = styles))
        }
        roundTrip(InvitationMemory(Int.MAX_VALUE, Int.MAX_VALUE,
            styles = listOf(style.copy(score = 1f, visits = Int.MAX_VALUE))))
    }

    @Test
    fun missingOldKeyAndDamagedRecordsReturnFreshMemory() {
        for (text in listOf(null, "", "!", saved.dropLast(4), saved + "AAAA", saved.repeat(500))) {
            assertBlank(text)
        }
        val original = Base64.getDecoder().decode(saved)
        for (index in listOf(5, 21, original.lastIndex)) {
            val bytes = original.copyOf()
            bytes[index] = (bytes[index].toInt() xor 1).toByte()
            assertBlank(Base64.getEncoder().encodeToString(bytes))
        }
    }

    @Test
    fun rejectsUnknownVersionsAndInconsistentLengthsWithValidCrc() {
        assertBlank(rewrite { put(0, 2) })
        for (size in listOf(0, 2, 5, -1)) assertBlank(rewrite { put(1, size.toByte()) })
        assertInvalid(book.copy(styles = List(5) { style }))
    }

    @Test
    fun countersCannotBeNegativeOverflowOrExceedAttempts() {
        for (offset in listOf(2, 6, 10, 14, 42)) assertBlank(rewrite { putInt(offset, -1) })
        assertBlank(rewrite { putInt(42, 8) })
        assertBlank(rewrite { putInt(6, Int.MAX_VALUE) })
        assertInvalid(book.copy(answered = 4))
        assertInvalid(book.copy(declined = -1))
        assertInvalid(book.copy(styles = listOf(style.copy(visits = 8))))
    }

    @Test
    fun everyMotorParameterAndScoreMustBeFiniteAndInRange() {
        for (offset in 18..38 step 4) {
            for (value in listOf(Float.NaN, Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY, -1.01f, 1.01f)) {
                assertBlank(rewrite { putFloat(offset, value) })
            }
        }
        assertInvalid(book.copy(styles = listOf(style.copy(score = Float.NaN))))
    }

    private fun roundTrip(memory: InvitationMemory) =
        assertEquals(memory, InvitationCodec.decode(InvitationCodec.encode(memory)))

    private fun assertBlank(text: String?) = assertEquals(InvitationMemory(), InvitationCodec.decode(text))

    private fun assertInvalid(memory: InvitationMemory) {
        assertThrows(IllegalArgumentException::class.java) { InvitationCodec.encode(memory) }
    }

    // Recompute CRC after changing a field so semantic validation is tested independently.
    private fun rewrite(edit: ByteBuffer.() -> Unit): String {
        val bytes = Base64.getDecoder().decode(saved)
        val payload = bytes.size - Int.SIZE_BYTES
        val buffer = ByteBuffer.wrap(bytes).apply(edit)
        buffer.putInt(payload, CRC32().apply { update(bytes, 0, payload) }.value.toInt())
        return Base64.getEncoder().encodeToString(bytes)
    }
}
