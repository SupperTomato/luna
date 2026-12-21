package dev.hermeskotlin.core.replyviews5

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.readRawBytes
import io.ktor.http.HttpHeaders
import io.ktor.http.contentLength
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull

/**
 * OpenStreetMap's standard raster tiles for a places card's map, fetched only once the user taps Show map, and then
 * only the tiles in view (MapCamera5.tiles), as OSM's tile usage policy asks (operations.osmfoundation.org/policies/
 * tiles): an honest User-Agent naming the app (nothing about the user or their gateway), at most two requests at a
 * time, each tile kept in memory for as long as the app runs so a pan back or a second card fetches nothing again, and
 * no prefetching or bulk loading. A tile request tells OpenStreetMap's servers the device's address and the area shown.
 *
 * [client] must carry no gateway credentials (CoreModule gives it the public-web engine link previews use).
 */
class Places5Tiles(private val client: HttpClient, private val baseUrl: String = BASE_URL) {
    private val permits = Semaphore(2)
    private val lock = Mutex()
    private val cache = LinkedHashMap<String, ByteArray>()
    private val failed = HashSet<String>()

    /** The PNG bytes of tile [z]/[x]/[y], or null when it can't be had (offline, refused, too large). */
    suspend fun tile(z: Int, x: Int, y: Int): ByteArray? {
        val n = 1 shl z.coerceIn(0, 19)
        if (z !in 0..19 || x !in 0 until n || y !in 0 until n) return null
        val key = "$z/$x/$y"
        lock.withLock {
            cache[key]?.let { bytes -> cache.remove(key); cache[key] = bytes; return bytes }
            if (key in failed) return null
        }
        return permits.withPermit {
            lock.withLock { cache[key] }?.let { return@withPermit it }
            val bytes = try {
                withTimeoutOrNull(TIMEOUT_MS) {
                    val response: HttpResponse = client.get("$baseUrl$key.png") {
                        header(HttpHeaders.UserAgent, USER_AGENT)
                        header(HttpHeaders.Accept, "image/png,image/*")
                    }
                    if (!response.status.isSuccess() || (response.contentLength() ?: 0) > MAX_TILE_BYTES) null
                    else response.readRawBytes().takeIf { it.isNotEmpty() && it.size <= MAX_TILE_BYTES }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            lock.withLock {
                if (bytes != null) {
                    cache[key] = bytes
                    while (cache.size > MAX_CACHED) cache.remove(cache.keys.first())
                } else if (failed.size < 500) {
                    failed += key
                }
            }
            bytes
        }
    }

    /** Forgets tiles that failed, so a retry fetches them again. */
    suspend fun retryFailed() = lock.withLock { failed.clear() }

    companion object {
        const val BASE_URL = "https://tile.openstreetmap.org/"

        /** Names the app and where it comes from; never a person, device or gateway. */
        const val USER_AGENT = "Luna/1.0 (open-source Hermes chat app; places map)"
        const val ATTRIBUTION = "© OpenStreetMap contributors"
        const val COPYRIGHT_URL = "https://www.openstreetmap.org/copyright"
        private const val MAX_CACHED = 256
        private const val MAX_TILE_BYTES = 512L * 1024
        private const val TIMEOUT_MS = 15_000L
    }
}
