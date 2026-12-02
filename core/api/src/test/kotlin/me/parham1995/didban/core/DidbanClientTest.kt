package me.parham1995.didban.core

import com.google.common.truth.Truth.assertThat
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress

class DidbanClientTest {
    private lateinit var server: HttpServer
    private val requests = mutableListOf<Recorded>()

    private data class Recorded(
        val method: String,
        val path: String,
        val authorization: String?,
        val contentType: String?,
        val body: String,
    )

    private var answer: (HttpExchange) -> Pair<Int, String> = { 200 to resource("travel.json") }

    @Before
    fun start() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            synchronized(requests) {
                requests +=
                    Recorded(
                        exchange.requestMethod,
                        exchange.requestURI.path,
                        exchange.requestHeaders.getFirst("Authorization"),
                        exchange.requestHeaders.getFirst("Content-Type"),
                        exchange.requestBody.readBytes().decodeToString(),
                    )
            }
            val (code, body) = answer(exchange)
            val bytes = body.toByteArray()
            exchange.sendResponseHeaders(code, if (bytes.isEmpty()) -1 else bytes.size.toLong())
            if (bytes.isNotEmpty()) exchange.responseBody.use { it.write(bytes) }
            exchange.close()
        }
        server.start()
    }

    @After
    fun stop() = server.stop(0)

    private fun client() = DidbanClient("127.0.0.1", "s3cret-token", server.address.port)

    @Test
    fun `GET sends the token and parses the state`() =
        runBlocking {
            val state = client().travel()

            assertThat(state.mode).isEqualTo(Modes.UPLINK)
            assertThat(requests.single().path).isEqualTo("/api/travel")
            assertThat(requests.single().authorization).isEqualTo("Bearer s3cret-token")
        }

    @Test
    fun `a body goes as JSON`() =
        runBlocking {
            answer = { 200 to """{"until":"2026-12-02T19:00:00+01:00"}""" }

            val window = client().openPortal(5)

            assertThat(window.end).isNotNull()
            val request = requests.single()
            assertThat(request.method).isEqualTo("POST")
            assertThat(request.path).isEqualTo("/api/travel/portal")
            assertThat(request.contentType).isEqualTo("application/json")
            assertThat(request.body).isEqualTo("""{"minutes":5}""")
        }

    @Test
    fun `priority, forget and the self-test use their routes`() =
        runBlocking {
            val uuid = "6b1c3c4e-2f0a-4c8b-9d2e-1a2b3c4d5e6f"
            answer = { 204 to "" }
            client().setPriority(uuid, 20)
            client().forget(uuid)
            client().connect(uuid)
            answer = { 200 to """{"ok":true,"output":"PASS  x\n"}""" }
            val result = client().selfTest(failClosed = true)

            assertThat(requests.map { "${it.method} ${it.path}" })
                .containsExactly(
                    "PUT /api/travel/networks/$uuid/priority",
                    "DELETE /api/travel/networks/$uuid",
                    "POST /api/travel/networks/$uuid/connect",
                    "POST /api/travel/selftest",
                ).inOrder()
            assertThat(requests[0].body).isEqualTo("""{"priority":20}""")
            assertThat(requests[3].body).isEqualTo("""{"fail_closed":true}""")
            assertThat(result.ok).isTrue()
        }

    @Test
    fun `403 and 409 are told apart from other errors`() {
        answer = { 403 to "forbidden\n" }
        assertThrows(ApiException.Forbidden::class.java) { runBlocking { client().travel() } }

        answer = { 409 to "a self-test is already running\n" }
        val busy = assertThrows(ApiException.Busy::class.java) { runBlocking { client().selfTest(false) } }
        assertThat(busy.message).isEqualTo("a self-test is already running")

        answer = { 502 to "nmcli: exit status 10\n" }
        val http = assertThrows(ApiException.Http::class.java) { runBlocking { client().scan() } }
        assertThat(http.code).isEqualTo(502)
        assertThat(http.message).doesNotContain("s3cret")
    }

    @Test
    fun `a public host is refused before any request`() {
        assertThrows(ApiException.NotPrivate::class.java) { runBlocking { DidbanClient("8.8.8.8", "t").travel() } }
    }

    @Test
    fun `an id that is not a UUID never leaves the phone`() {
        assertThrows(IllegalArgumentException::class.java) { runBlocking { client().forget("../portal") } }
        assertThat(requests).isEmpty()
    }

    @Test
    fun `the probe finds a node, reports a 403, and skips anything else`() =
        runBlocking {
            val probe = httpProbe("t", server.address.port)
            assertThat(probe("127.0.0.1")).isInstanceOf(Probe.Found::class.java)
            answer = { 403 to "forbidden" }
            assertThat(probe("127.0.0.1")).isEqualTo(Probe.Forbidden("127.0.0.1"))
            answer = { 200 to """{"hello":"world"}""" }
            assertThat(probe("127.0.0.1")).isEqualTo(Probe.Miss)
            answer = { 200 to "<html>" }
            assertThat(probe("127.0.0.1")).isEqualTo(Probe.Miss)
        }
}
