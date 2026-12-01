package com.lvsmsmch.aichat.analytics

import com.lvsmsmch.aichat.auth.database.tokens.session_tokens.SessionRepository
import com.lvsmsmch.aichat.db.Db
import com.lvsmsmch.aichat.db.Tables
import com.lvsmsmch.aichat.utils.getUserIp
import com.lvsmsmch.aichat.utils.logger
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.util.AttributeKey
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.sql.insertIgnore
import org.jetbrains.exposed.sql.deleteWhere
import org.jetbrains.exposed.sql.SqlExpressionBuilder.less
import java.time.Instant
import java.util.UUID

val AnalyticsUser = AttributeKey<String>("analytics-user")
val AnalyticsResults = AttributeKey<Int>("analytics-results")
private val StartedAt = AttributeKey<Long>("analytics-started")

@Serializable
data class ProductEvent(
    val id: String,
    val name: String,
    val occurredAt: String,
    val sessionId: String = "",
    val screen: String = "unknown",
    val source: String = "unknown",
    val properties: Map<String, String> = emptyMap(),
    val debug: Boolean = false,
)
@Serializable
data class EventBatch(val events: List<ProductEvent>)

/** No request bodies, credentials, message text or profile fields enter telemetry. */
object AnalyticsPolicy {
    private val key = Regex("[a-z][a-z0-9_]{0,63}")
    private val properties = setOf("path", "method", "status", "duration_ms", "query", "result_count",
        "entity_id", "category", "section", "position", "action", "value", "step", "reason",
        "view_id", "origin_view_id", "source_section", "source_category", "source_query", "platform",
        "entry_screen", "entry_view_id", "elapsed_ms", "success", "field", "count", "cursor", "sort", "app_version")
    fun valid(event: ProductEvent, now: Instant = Instant.now()): Boolean {
        val time = runCatching { Instant.parse(event.occurredAt) }.getOrNull() ?: return false
        return event.id.length in 1..80 && key.matches(event.name) && event.sessionId.length <= 80 &&
            event.screen.length <= 100 && event.source.length <= 100 && event.properties.size <= 24 &&
            time >= now.minusSeconds(14 * 86400L) && time <= now.plusSeconds(300) &&
            event.properties.all { (k, v) -> k in properties && v.length <= 300 }
    }
    fun googleTest(ip: String) = listOf("66.249.", "74.125.", "64.233.").any(ip::startsWith)
}

private data class OwnedEvent(val userId: String, val event: ProductEvent, val test: Boolean)

/** Bounded, lossy server telemetry: storage failure can never fail a business request. */
object ProductAnalytics {
    private val pending = Channel<OwnedEvent>(1024)
    private val testUsers = System.getenv("ANALYTICS_TEST_USER_IDS").orEmpty().split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    private val json = Json { ignoreUnknownKeys = true }
    fun record(call: ApplicationCall, name: String, properties: Map<String, String>) {
        val user = call.attributes.getOrNull(AnalyticsUser) ?: return
        val event = ProductEvent(UUID.randomUUID().toString(), name, Instant.now().toString(),
            call.request.headers["X-Analytics-Session"].orEmpty().take(80),
            call.request.headers["X-Analytics-Screen"].orEmpty().ifBlank { "unknown" }.take(100),
            call.request.headers["X-Analytics-Source"].orEmpty().ifBlank { "unknown" }.take(100),
            properties.mapValues { it.value.take(300) },
            call.request.headers["X-Analytics-Debug"] == "1")
        pending.trySend(OwnedEvent(user, event, event.debug || user in testUsers || AnalyticsPolicy.googleTest(call.getUserIp())))
    }
    private suspend fun save(events: List<OwnedEvent>) = Db.dbQuery {
        events.forEach { owned ->
            val e = owned.event
            Tables.AnalyticsEvents.insertIgnore {
                it[userId] = owned.userId; it[eventId] = e.id
                it[name] = e.name; it[occurredAt] = e.occurredAt; it[receivedAt] = Instant.now().toString()
                it[sessionId] = e.sessionId; it[screen] = e.screen; it[sourceScreen] = e.source
                it[properties] = json.encodeToString(e.properties); it[isTest] = owned.test
            }
        }
    }
    suspend fun ingest(user: String, batch: EventBatch, test: Boolean) {
        require(batch.events.size in 1..50) { "Invalid analytics batch" }
        // An unrecoverable event must not poison otherwise valid offline batches forever.
        val valid = batch.events.filter { AnalyticsPolicy.valid(it) }
        if (valid.isNotEmpty()) save(valid.map { OwnedEvent(user, it, test || it.debug || user in testUsers) })
    }
    fun start(app: Application) {
        app.launch(Dispatchers.IO) {
            for (first in pending) {
                val batch = mutableListOf(first)
                while (batch.size < 50) batch += pending.tryReceive().getOrNull() ?: break
                try { save(batch) }
                catch (e: CancellationException) { throw e }
                catch (_: Exception) { logger.warn("Analytics batch dropped; business requests unaffected") }
            }
        }
        app.launch(Dispatchers.IO) {
            while (isActive) {
                delay(24 * 60 * 60 * 1000L)
                runCatching { Db.dbQuery {
                    Tables.AnalyticsEvents.deleteWhere { receivedAt less Instant.now().minusSeconds(180 * 86400L).toString() }
                } }
            }
        }
    }
}

private val AnalyticsPlugin = createApplicationPlugin("ProductAnalytics") {
    onCall { call -> call.attributes.put(StartedAt, System.nanoTime()) }
    onCallRespond { call, body ->
        runCatching {
            val path = call.request.path()
            if (!path.startsWith("/analytics/") && !path.startsWith("/images/") && path != "/health") {
                val props = mutableMapOf("path" to path, "method" to call.request.httpMethod.value,
                    "status" to (call.response.status()?.value ?: 200).toString(),
                    "duration_ms" to ((System.nanoTime() - (call.attributes.getOrNull(StartedAt) ?: System.nanoTime())) / 1_000_000).toString())
                if (body is com.lvsmsmch.aichat.utils.ApiResponse<*>) {
                    props["status"] = body.status.toString()
                    body.error?.code?.let { props["reason"] = it }
                }
                for ((header, key) in mapOf("View" to "view_id", "Origin" to "origin_view_id", "Section" to "source_section", "Category" to "source_category", "Query" to "source_query", "Entry" to "entry_screen", "EntryView" to "entry_view_id")) {
                    call.request.headers["X-Analytics-$header"]?.let { value ->
                        props[key] = runCatching { java.net.URLDecoder.decode(value, "UTF-8") }.getOrDefault("")
                    }
                }
                for ((param, key) in mapOf("searchQuery" to "query", "category" to "category", "cursor" to "cursor", "sortCriteria" to "sort")) {
                    call.request.queryParameters[param]?.let { props[key] = it }
                }
                call.attributes.getOrNull(AnalyticsResults)?.let { props["result_count"] = it.toString() }
                ProductAnalytics.record(call, if (path.endsWith("/search") && !props["query"].isNullOrBlank()) "search_completed" else "api_request", props)
            }
        }
    }
}

fun Application.configureProductAnalytics() {
    ProductAnalytics.start(this)
    install(AnalyticsPlugin)
}
fun Route.productAnalyticsRoutes(sessions: SessionRepository) {
    post("/analytics/events") {
        val user = sessions.verifyToken(call).userId
        val body = call.receiveText()
        require(body.length <= 64_000) { "Analytics payload too large" }
        val batch = Json { ignoreUnknownKeys = true }.decodeFromString<EventBatch>(body)
        ProductAnalytics.ingest(user, batch, AnalyticsPolicy.googleTest(call.getUserIp()))
        call.respond(HttpStatusCode.NoContent)
    }
}
