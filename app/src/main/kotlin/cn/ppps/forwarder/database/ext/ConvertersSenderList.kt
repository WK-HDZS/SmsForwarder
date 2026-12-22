package cn.ppps.forwarder.database.ext

import androidx.room.TypeConverter
import cn.ppps.forwarder.core.Core
import cn.ppps.forwarder.database.entity.Sender
import cn.ppps.forwarder.utils.isSupportedSenderType

class ConvertersSenderList {

    @TypeConverter
    fun stringToObject(value: String): List<Sender> {
        val ids = parseIds(value) ?: return emptyList()
        val senders = Core.sender.getByIds(ids, value)
            .filter { isSupportedSenderType(it.type) }
        // Treat a syntactically valid but stale/unknown ID as invalid too.
        // Returning a partial list could silently retarget the rule to the
        // remaining channel(s); an invalid relation must disable the whole rule.
        val idSet = ids.toSet()
        val senderIds = senders.map { it.id }
        return if (ids.size == idSet.size && senderIds.size == idSet.size &&
            senderIds.toSet() == idSet) senders else emptyList()
    }

    /**
     * A malformed serialized list invalidates the whole relation.  Do not
     * salvage valid tokens: doing so could silently retarget a rule to a
     * different channel after an export/import or a hand-edited backup.
     */
    internal companion object {
        fun parseIds(value: String): List<Long>? {
            if (value.isBlank()) return emptyList()
            val tokens = value.split(',')
            if (tokens.any { it.trim().isEmpty() }) return null
            return try {
                tokens.map { token ->
                    val normalized = token.trim()
                    if (!normalized.matches(Regex("[0-9]+"))) return null
                    normalized.toLong().also { if (it <= 0L) return null }
                }
            } catch (_: NumberFormatException) {
                null
            }
        }
    }

    @TypeConverter
    fun objectToString(list: List<Sender>): String {
        return list.joinToString(",") { it.id.toString() }
    }
}
