package studio.mote.life.domain.model

import java.nio.ByteBuffer
import java.util.Base64
import java.util.zip.CRC32

/** Version byte, style count byte, four counters, variable-length repertoire and CRC32. */
object InvitationCodec {
    private const val VERSION = 1
    private const val MAX_STYLES = 4
    private const val FIXED_BYTES = 2 + 4 * Int.SIZE_BYTES + Int.SIZE_BYTES
    private const val STYLE_BYTES = 6 * Float.SIZE_BYTES + Int.SIZE_BYTES
    private const val MAX_BYTES = FIXED_BYTES + MAX_STYLES * STYLE_BYTES
    private const val MAX_TEXT = ((MAX_BYTES + 2) / 3) * 4

    private fun Float.inRange() = isFinite() && this in -1f..1f

    private fun InvitationMemory.valid() =
        attempts >= 0 && answered >= 0 && declined >= 0 && quiet >= 0 &&
            // An interrupted call has no outcome. Widen before adding to prevent overflow.
            answered.toLong() + declined + quiet <= attempts &&
            styles.size <= MAX_STYLES && styles.all {
                it.visits in 0..attempts && it.swing.inRange() && it.lift.inRange() &&
                    it.curl.inRange() && it.pace.inRange() && it.reach.inRange() && it.score.inRange()
            }

    private fun checksum(bytes: ByteArray) =
        CRC32().apply { update(bytes, 0, bytes.size - Int.SIZE_BYTES) }.value.toInt()

    fun encode(m: InvitationMemory): String {
        require(m.valid()) { "Invalid invitation memory" }
        val buffer = ByteBuffer.allocate(FIXED_BYTES + STYLE_BYTES * m.styles.size)
        buffer.put(VERSION.toByte()).put(m.styles.size.toByte())
        buffer.putInt(m.attempts).putInt(m.answered).putInt(m.declined).putInt(m.quiet)
        for (style in m.styles) {
            buffer.putFloat(style.swing).putFloat(style.lift).putFloat(style.curl)
            buffer.putFloat(style.pace).putFloat(style.reach).putFloat(style.score).putInt(style.visits)
        }
        buffer.putInt(checksum(buffer.array()))
        return Base64.getEncoder().encodeToString(buffer.array())
    }

    fun decode(s: String?): InvitationMemory {
        if (s.isNullOrEmpty() || s.length > MAX_TEXT) return InvitationMemory()
        val bytes = try {
            Base64.getDecoder().decode(s)
        } catch (_: IllegalArgumentException) {
            return InvitationMemory()
        }
        if (bytes.size !in FIXED_BYTES..MAX_BYTES || Base64.getEncoder().encodeToString(bytes) != s)
            return InvitationMemory()
        val buffer = ByteBuffer.wrap(bytes)
        if (buffer.get().toInt() != VERSION) return InvitationMemory()
        val count = buffer.get().toInt()
        if (count !in 0..MAX_STYLES || bytes.size != FIXED_BYTES + count * STYLE_BYTES ||
            buffer.getInt(bytes.size - Int.SIZE_BYTES) != checksum(bytes)) return InvitationMemory()

        val memory = InvitationMemory(buffer.int, buffer.int, buffer.int, buffer.int, List(count) {
            CallStyle(buffer.float, buffer.float, buffer.float, buffer.float,
                buffer.float, buffer.float, buffer.int)
        })
        return if (memory.valid()) memory else InvitationMemory()
    }
}
