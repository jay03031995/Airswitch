package app.airswitch.data.room

import app.airswitch.core.ApplicationScope
import app.airswitch.data.EventCategory
import app.airswitch.data.EventLog
import app.airswitch.data.LogEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RoomEventLog @Inject constructor(
    private val dao: EventDao,
    @ApplicationScope private val scope: CoroutineScope,
) : EventLog {

    override fun log(category: EventCategory, message: String) {
        val at = System.currentTimeMillis()
        scope.launch(Dispatchers.IO) {
            dao.insert(EventEntity(atMs = at, category = category.name, message = message.take(200)))
            dao.trim(KEEP)
        }
    }

    override fun recent(limit: Int): Flow<List<LogEntry>> = dao.recent(limit).map { list ->
        list.map { e ->
            LogEntry(
                id = e.id,
                atMs = e.atMs,
                category = runCatching { EventCategory.valueOf(e.category) }.getOrDefault(EventCategory.SYSTEM),
                message = e.message,
            )
        }
    }

    override suspend fun clear() = dao.clear()

    private companion object { const val KEEP = 300 }
}
