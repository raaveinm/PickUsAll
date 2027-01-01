@file:OptIn(kotlin.experimental.ExperimentalNativeApi::class, kotlinx.cinterop.ExperimentalForeignApi::class)

import com.raaveinm.core.database.DatabaseFactory
import com.raaveinm.core.database.entities.server.Servers
import com.raaveinm.core.model.social.ContactLevel
import com.raaveinm.core.model.user.User
import com.raaveinm.picasso.data.ApiClient
import com.raaveinm.picasso.data.repository.*
import com.raaveinm.picasso.data.server.*
import com.raaveinm.picasso.data.sync.SyncCoordinator
import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.WebSockets
import kotlinx.cinterop.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.serialization.json.*
import kotlin.native.CName

private fun JsonObject.field(key: String) = getValue(key).jsonPrimitive.content

private fun person(id: Long, name: String?, avatar: String?, level: String = "") = buildJsonObject {
    put("id", id.toString())
    put("name", name?.takeIf { it.isNotBlank() } ?: id.toString())
    put("avatar", avatar.orEmpty())
    put("level", level)
}

private fun person(id: Long, user: User?, level: String = "") =
    person(id, user?.personaName, user?.avatarFull, level)

private class Messaging(config: JsonObject, private val emit: (String) -> Unit) {
    private val server = config.field("server")
    private val ctx = ServerContext(1, server, server.replaceFirst("http", "ws") + "/ws",
        config.field("token"), config.field("account").toLong())
    private val source = object : ServerContextSource {
        override val context = flowOf(ctx)
    }
    private val job = SupervisorJob()
    private val scope = CoroutineScope(job + Dispatchers.Default + CoroutineExceptionHandler { _, _ ->
        event("error", JsonPrimitive("FAILED"))
    })
    private val http = HttpClient {
        followRedirects = false
        install(WebSockets) { pingIntervalMillis = 20_000 }
    }
    private val socket = DesktopChatTransport(http, scope)
    private val db = DatabaseFactory(config.field("path")).createDatabase()
    private val dao = db.getChatDao()
    private val api = ContactsApi(steamHttp)
    private val conversations = ConversationsApi(steamHttp)
    private val chat = ChatRepository(dao, db.getServerDao(), source, conversations, socket)
    private val social = ContactsRepository(db.getContactDao(), dao, source, api, conversations, chat)
    private val profiles = ProfilesRepository(ApiClient(steamHttp, config.field("key")), dao, db.getUserDao())
    private val sync = SyncCoordinator(source, socket, chat, social, profiles,
        isSessionRejected = { (api.contacts(it) as? ApiResult.Rejected)?.status == 401 },
        onSessionRejected = { event("rejected", JsonNull) }, scope = scope)
    private var history: Job? = null
    private var selected = 0L
    private var limit = 50

    private fun event(type: String, value: JsonElement) {
        emit(buildJsonObject { put("type", type); put("value", value) }.toString())
    }

    suspend fun start() {
        val servers = db.getServerDao()
        if (servers.getAllServers().first().isEmpty()) servers.addServer(Servers(1, server, null, 0))
        chat.events.onEach { event("error", JsonPrimitive("SEND_REJECTED")) }.launchIn(scope)
        sync.state.onEach { event("connection", JsonPrimitive(it.name)) }.launchIn(scope)
        social.contacts.onEach { list ->
            event("contacts", JsonArray(list.map { person(it.steamId, it.user, it.level.wire) }))
        }.launchIn(scope)
        for ((name, flow) in listOf("incoming" to social.incomingRequests, "outgoing" to social.outgoingRequests)) {
            flow.onEach { list ->
                event(name, JsonArray(list.map { person(it.steamId, it.user) }))
            }.launchIn(scope)
        }
        social.paletteInvites.onEach { list ->
            event("invites", JsonArray(list.map { item -> buildJsonObject {
                put("id", item.conversationRemoteId.toString())
                put("name", item.name)
                put("sender", item.inviter?.personaName ?: item.inviterSteamId.toString())
            } }))
        }.launchIn(scope)
        combine(dao.observeChats(), dao.observePalettes()) { chats, groups ->
            buildJsonArray {
                for (row in chats) add(buildJsonObject {
                    put("id", row.conversation.id.toString())
                    put("name", row.titleUser.personaName)
                    put("avatar", row.titleUser.avatarFull)
                    put("peer", row.titleUser.steamId.toString())
                    put("writable", row.conversation.writable)
                    put("last", row.conversation.lastMessage.orEmpty())
                    put("group", false)
                })
                for (row in groups) add(buildJsonObject {
                    put("id", row.conversation.id.toString())
                    put("name", row.palette.name)
                    put("group", true)
                    put("writable", row.conversation.writable)
                    put("last", row.conversation.lastMessage.orEmpty())
                    put("members", JsonArray(row.members.map { person(it.steamId, it.personaName, it.avatarFull) }))
                })
            }
        }.onEach { event("threads", it) }.launchIn(scope)
        sync.start()
    }

    private suspend fun observe(id: Long, older: Boolean) {
        history?.cancelAndJoin()
        selected = id
        limit = if (older) limit + 50 else 50
        history = dao.observeHistory(id, limit).onEach { rows ->
            val more = rows.size >= limit || dao.isHistoryExhausted(id) == false
            event("history", buildJsonObject {
                put("id", id.toString())
                put("more", more)
                putJsonArray("rows") {
                    for ((message, sender) in rows.asReversed()) add(buildJsonObject {
                        put("id", message.id.toString())
                        put("mine", message.senderSteamId == ctx.selfSteamId)
                        put("sender", sender.personaName)
                        put("text", message.textMessage)
                        put("status", message.status.name)
                        put("time", message.timestamp)
                    })
                }
            })
        }.launchIn(scope)
    }

    private fun opened(result: ConversationResult): String = when (result) {
        is ConversationResult.Ready -> {
            event("open", JsonPrimitive(result.localId.toString()))
            "OK"
        }
        ConversationResult.NotAllowed -> "NOT_ALLOWED"
        ConversationResult.Offline -> "OFFLINE"
        is ConversationResult.Invalid -> "INVALID"
        else -> "FAILED"
    }

    suspend fun command(args: JsonObject): String {
        val op = args.field("op")
        val id = args["id"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0
        val result = when (op) {
            "select" -> { observe(id, false); return "OK" }
            "older" -> {
                if (id != selected) return "INVALID"
                if (dao.countMessages(id) <= limit && !chat.loadOlder(id)) return "OFFLINE"
                observe(id, true)
                return "OK"
            }
            "send" -> {
                val text = args.field("text").trim()
                if (text.isEmpty() || id != selected) return "INVALID"
                val remote = dao.remoteIdOnServer(id, ctx.serverId) ?: return "INVALID"
                if (dao.findConversation(ctx.serverId, remote)?.writable != true) return "NOT_ALLOWED"
                chat.sendMessage(id, ctx.selfSteamId, text)
                return "OK"
            }
            "retry" -> { chat.retryFailed(id); return "OK" }
            "deleteMessage" -> return if (chat.deleteMessage(id)) "OK" else "FAILED"
            "deleteDm" -> return if (chat.deleteDm(id)) "OK" else "FAILED"
            "dm" -> return opened(chat.createDm(id))
            "create" -> return opened(chat.createPalette(args.field("name").trim(),
                args.getValue("members").jsonArray.map { it.jsonPrimitive.content.toLong() }.distinct()))
            "invite" -> return opened(chat.invite(id, args.field("user").toLong()))
            "join" -> social.acceptPaletteInvite(id)
            "dismiss" -> social.declinePaletteInvite(id)
            "request" -> social.request(id)
            "accept" -> social.accept(id)
            "decline" -> social.declineOrWithdraw(id)
            "remove" -> social.remove(id)
            "level" -> social.setLevel(id, ContactLevel.fromWire(args.field("level")) ?: return "INVALID")
            "refresh" -> {
                if (!social.refresh(ctx)) return "OFFLINE"
                profiles.hydrateStubs()
                return "OK"
            }
            else -> return "INVALID"
        }
        if (result == SocialResult.OK || result == SocialResult.PENDING) scope.launch { profiles.hydrateStubs() }
        return result.name
    }

    suspend fun close() {
        job.cancelAndJoin()
        socket.close()
        http.close()
        db.close()
    }
}

// The Qt worker serializes open/command/close. Event bytes are valid only inside the callback.
@CName("picasso_messaging_open")
fun messagingOpen(input: CPointer<ByteVar>?, context: COpaquePointer?, sink: CPointer<SteamSink>?): COpaquePointer? {
    if (input == null || sink == null) return null
    return try {
        val session = Messaging(Json.parseToJsonElement(input.toKString()).jsonObject) { value ->
            memScoped { sink(context, value.cstr.ptr) }
        }
        try {
            runBlocking { session.start() }
            StableRef.create(session).asCPointer()
        } catch (e: Throwable) {
            runBlocking { session.close() }
            null
        }
    } catch (_: Throwable) { null }
}

@CName("picasso_messaging_command")
fun messagingCommand(handle: COpaquePointer?, input: CPointer<ByteVar>?, context: COpaquePointer?, sink: CPointer<SteamSink>?) {
    if (handle == null || input == null || sink == null) return
    try {
        val args = Json.parseToJsonElement(input.toKString()).jsonObject
        val result = runBlocking { handle.asStableRef<Messaging>().get().command(args) }
        memScoped { sink(context, result.cstr.ptr) }
    } catch (_: Throwable) {
        memScoped { sink(context, "FAILED".cstr.ptr) }
    }
}

@CName("picasso_messaging_close")
fun messagingClose(handle: COpaquePointer?) {
    if (handle == null) return
    val ref = handle.asStableRef<Messaging>()
    try { runBlocking { ref.get().close() } } catch (_: Throwable) { /* Never unwind across C. */ }
    finally { ref.dispose() }
}
