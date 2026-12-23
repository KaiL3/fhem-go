package io.github.kail3.fhemgo.core.data.device

import io.github.kail3.fhemgo.core.data.di.ApplicationScope
import io.github.kail3.fhemgo.core.data.session.SessionManager
import io.github.kail3.fhemgo.core.model.FhemIconImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** FHEM icons of the active instance, loaded once and kept in memory. */
interface IconRepository {

    /**
     * @param name icon name as in `icon` or `devStateIcon`, without colour.
     * @return null if the instance has no such icon or it cannot be loaded right now.
     */
    suspend fun icon(name: String): FhemIconImage?
}

@Singleton
class SessionIconRepository @Inject constructor(
    private val sessions: SessionManager,
    @param:ApplicationScope private val scope: CoroutineScope,
) : IconRepository {

    /** Loads in flight and results by instance and name; an icon is requested only once. */
    private val cache = ConcurrentHashMap<String, Deferred<FhemIconImage?>>()

    override suspend fun icon(name: String): FhemIconImage? {
        val session = sessions.session.value ?: return null
        val instance = sessions.activeInstance.value?.id?.value ?: return null
        if (name.isBlank()) return null
        val key = "$instance/$name"
        if (cache.size > MAX_ENTRIES) cache.clear()
        val load = cache.computeIfAbsent(key) {
            // Lazy: the load must not finish (and remove itself) before it is stored.
            scope.async(start = CoroutineStart.LAZY) {
                try {
                    session.withConnection { it.icon(name) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Not connected or a network error: try again next time.
                    cache.remove(key)
                    null
                }
            }
        }
        return load.await()
    }

    private companion object {
        const val MAX_ENTRIES = 500
    }
}
