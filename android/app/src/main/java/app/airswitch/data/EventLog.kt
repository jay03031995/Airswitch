package app.airswitch.data

import kotlinx.coroutines.flow.Flow

enum class EventCategory { BLUETOOTH, MEDIA, CALL, COMPANION, AUTOMATION, SYSTEM }

/** One local diagnostics entry. Never contains phone numbers, contacts or track titles. */
data class LogEntry(val id: Long, val atMs: Long, val category: EventCategory, val message: String)

interface EventLog {
    fun log(category: EventCategory, message: String)
    fun recent(limit: Int): Flow<List<LogEntry>>
    suspend fun clear()
}
