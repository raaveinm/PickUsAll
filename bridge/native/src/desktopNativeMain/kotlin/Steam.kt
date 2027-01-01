@file:OptIn(kotlin.experimental.ExperimentalNativeApi::class, kotlinx.cinterop.ExperimentalForeignApi::class)

import com.raaveinm.picasso.data.*
import io.ktor.client.*
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.cinterop.*
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import kotlin.native.CName
import kotlin.time.Clock

internal val steamHttp by lazy {
    HttpClient {
        followRedirects = false
        install(HttpTimeout) { requestTimeoutMillis = 20_000 }
        install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true; coerceInputValues = true }) }
    }
}

private suspend fun execute(args: JsonObject, key: String): JsonElement? {
    fun field(name: String) = args.getValue(name).jsonPrimitive.content
    val api = ApiClient(steamHttp, key)
    val steam = SteamService(api)
    val auth = AuthApi(steamHttp)
    return when (field("op")) {
        "profile" -> steam.profile(field("query"))
        "background" -> buildJsonObject {
            val path = api.getProfileBackground(field("id").toLong())?.imageLarge.orEmpty()
            put("image", when {
                path.isBlank() -> ""
                path.startsWith("https://") -> path
                else -> "https://cdn.fastly.steamstatic.com/steamcommunity/public/images/$path"
            })
        }
        "friends" -> steam.friends(field("id").toLong())
        "store" -> steam.store(field("id").toInt(), field("country"), field("language"))
        "proton" -> buildJsonObject {
            put("tier", api.protonSummary(field("id").toInt())?.tier?.name.orEmpty())
        }
        "begin" -> buildJsonObject { put("url", auth.beginLoginUrl(field("server"), field("state"))) }
        "poll" -> {
            val session = auth.pollLogin(field("server"), field("state"))
            buildJsonObject {
                if (session != null && session.userId > 0 && session.isValidAt(Clock.System.now().toEpochMilliseconds())) {
                    put("id", session.userId.toString())
                    put("expires", session.expiresAtEpochMs.toString())
                    put("token", session.token)
                }
            }
        }
        "logout" -> {
            auth.logout(field("server"), field("token"))
            JsonObject(emptyMap())
        }
        else -> null
    }
}

typealias SteamSink = CFunction<(COpaquePointer?, CPointer<ByteVar>) -> Unit>

// Blocking worker call. The reply is UTF-8 borrowed only for the callback's duration.
@CName("picasso_steam_request")
fun steamRequest(input: CPointer<ByteVar>?, key: CPointer<ByteVar>?, context: COpaquePointer?,
                 sink: CPointer<SteamSink>?): Int {
    if (input == null || sink == null) return 1
    return try {
        val args = Json.parseToJsonElement(input.toKString()).jsonObject
        val token = key?.toKString().orEmpty()
        val response = runBlocking { execute(args, token) } ?: return 2
        memScoped { sink(context, response.toString().cstr.ptr) }
        0
    } catch (_: Throwable) {
        // Do not propagate Ktor URLs, keys or session data into logs.
        3
    }
}
