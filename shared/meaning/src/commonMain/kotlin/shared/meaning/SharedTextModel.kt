package shared.meaning

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** One open model for everyone who needs it at the same time, closed when the last one is done. */
class SharedTextModel(private val source: TextModelSource) {
    private val lock = Mutex()
    private var model: TextModel? = null
    private var users = 0

    val id: String get() = source.id

    suspend fun <T> use(block: suspend (TextModel) -> T): T {
        val open = lock.withLock {
            (model ?: source.open().also { model = it }).also { users++ }
        }
        try {
            return block(open)
        } finally {
            // Also when the user has left: nobody else would close it.
            withContext(NonCancellable) {
                lock.withLock {
                    users--
                    if (users == 0) {
                        model = null
                        open.close()
                    }
                }
            }
        }
    }
}
