package com.lvsmsmch.aichat.analytics

import com.lvsmsmch.aichat.auth.database.tokens.session_tokens.SessionRepository
import com.lvsmsmch.aichat.auth.database.tokens.session_tokens.SessionDbo
import io.ktor.client.request.*
import io.ktor.client.statement.bodyAsText
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.server.testing.testApplication
import io.mockk.*
import kotlin.test.*

class AnalyticsEndpointTest {
 @Test fun `batch identity is always the authenticated account regardless of payload`() = testApplication {
  val sessions=mockk<SessionRepository>()
  coEvery { sessions.verifyToken(any()) } returns SessionDbo(token="test-token",userId="authenticated-user",ipAddress="127.0.0.1")
  mockkObject(ProductAnalytics)
  coEvery { ProductAnalytics.ingest(any(),any(),any()) } just Runs
  application { routing { productAnalyticsRoutes(sessions) } }
  try {
   val response=client.post("/analytics/events") {
    contentType(ContentType.Application.Json)
    setBody("""{"userId":"forged-user","events":[{"id":"1","name":"screen_view","occurredAt":"2026-12-01T10:00:00Z"}]}""")
   }
   assertEquals(HttpStatusCode.NoContent,response.status)
   coVerify(exactly=1) { ProductAnalytics.ingest("authenticated-user",any(),any()) }
  } finally { unmockkObject(ProductAnalytics) }
 }
 @Test fun `telemetry failures cannot change an existing response without new client headers`() = testApplication {
  mockkObject(ProductAnalytics)
  every { ProductAnalytics.start(any()) } just Runs
  every { ProductAnalytics.record(any(),any(),any()) } throws IllegalStateException("test storage failure")
  application {
   configureProductAnalytics()
   routing { get("/legacy") { call.attributes.put(AnalyticsUser,"user");call.respondText("unchanged") } }
  }
  try {
   val response=client.get("/legacy")
   assertEquals(HttpStatusCode.OK,response.status)
   assertEquals("unchanged",response.bodyAsText())
  } finally { unmockkObject(ProductAnalytics) }
 }
}
