@file:OptIn(kotlin.experimental.ExperimentalNativeApi::class, kotlinx.cinterop.ExperimentalForeignApi::class)

import com.raaveinm.picasso.data.ApiClient
import com.raaveinm.picasso.data.LibraryError
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.cinterop.*
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlin.native.CName

typealias GameSink = CFunction<(COpaquePointer?, Int, CPointer<ByteVar>, Int, Int, CPointer<ByteVar>) -> Unit>

/**
 * Worker thread only. The callback runs synchronously for each game.
 * Both strings are borrowed UTF-8 and must be copied before the callback returns.
 * No callback or caller-owned pointer survives this call.
 */
@CName("picasso_load_library")
fun loadLibrary(
    id: CPointer<ByteVar>?,
    key: CPointer<ByteVar>?,
    context: COpaquePointer?,
    sink: CPointer<GameSink>?
): Int {
    if (key == null || sink == null) return 1
    return try {
        val steamId = profileId(id)
        if (steamId == 0L) return 1
        val token = key.toKString()
        if (token.isBlank()) return 1
        val games = runBlocking {
            HttpClient {
                followRedirects = false
                install(HttpTimeout) { requestTimeoutMillis = 20_000 }
                install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            }.use { ApiClient(it, token).getOwnedGames(steamId) }
        }
        for (game in games) memScoped {
            sink(context, game.appId, game.name.cstr.ptr, game.playtimeForever,
                game.rtimeLastPlayed, game.imgIconUrl.cstr.ptr)
        }
        0
    } catch (_: LibraryError.Denied) {
        2
    } catch (_: LibraryError.Private) {
        3
    } catch (_: Throwable) {
        // Never let exceptions or request URLs containing credentials cross the ABI.
        4
    }
}
