package studio.mote.life.data.repository

import android.content.SharedPreferences
import studio.mote.life.domain.model.InvitationCodec
import studio.mote.life.domain.model.Memory
import studio.mote.life.domain.model.SkillMemory

interface MemoryRepository {
    fun read(): Memory?
    fun save(m: Memory)
}

class LocalMemoryRepository(private val p: SharedPreferences) : MemoryRepository {
    override fun read(): Memory? {
        if (!p.contains("birth")) return null
        return Memory(
            p.getLong("birth", 0L), p.getLong("saved", 0L),
            p.getInt("left", 0), p.getInt("right", 0), p.getInt("returns", 0),
            p.getFloat("trace", 0f), p.getFloat("full", .16f),
            p.getFloat("fatigue", 0f), p.getFloat("trust", .25f),
            p.getString("note", null).orEmpty(),
            SkillMemory.decode(runCatching { p.getString("motionV1", null) }.getOrNull()),
            invitations = InvitationCodec.decode(runCatching { p.getString("invitationsV1", null) }.getOrNull())
        )
    }

    override fun save(m: Memory) {
        p.edit().putLong("birth", m.born).putLong("saved", m.saved)
            .putInt("left", m.left).putInt("right", m.right).putInt("returns", m.returns)
            .putFloat("trace", m.trace).putFloat("full", m.fullness)
            .putFloat("fatigue", m.fatigue).putFloat("trust", m.trust)
            .putString("note", m.note).putString("motionV1", m.skill.encode())
            .putString("invitationsV1", InvitationCodec.encode(m.invitations)).apply()
    }
}
