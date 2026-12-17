package com.photosync.desktop.server

import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.install
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.applicationEnvironment
import io.ktor.server.engine.connector
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.netty.NettyApplicationEngine
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.routing.Routing
import io.ktor.server.routing.routing
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import java.net.InetAddress

data class ServerStatus(
    val running: Boolean = false,
    val port: Int = 0,
    val errorMessage: String? = null,
)

/**
 * Embedded Ktor Netty server hosting the PhotoSync local-network API.
 */
class PhotoSyncServer(
    private val host: String = "0.0.0.0",
    private val requestedPort: Int = DEFAULT_PORT,
    val serverName: String = resolveHostName(),
    private val extraRoutes: Routing.() -> Unit = {},
) : AutoCloseable {

    private var engine: EmbeddedServer<NettyApplicationEngine, NettyApplicationEngine.Configuration>? = null
    private val _status = MutableStateFlow(ServerStatus())
    val status: StateFlow<ServerStatus> = _status.asStateFlow()

    val actualPort: Int
        get() = _status.value.port

    @Synchronized
    fun start(): Int {
        engine?.let {
            return _status.value.port
        }

        val env = applicationEnvironment()
        val created = embeddedServer(
            factory = Netty,
            environment = env,
            configure = {
                connector {
                    this.host = this@PhotoSyncServer.host
                    this.port = requestedPort
                }
            },
        ) {
            install(ContentNegotiation) {
                json(Json { ignoreUnknownKeys = true })
            }
            routing {
                extraRoutes()
            }
        }.start(wait = false)

        val resolvedPort = runBlocking {
            created.engine.resolvedConnectors().first().port
        }
        engine = created
        _status.value = ServerStatus(running = true, port = resolvedPort)
        return resolvedPort
    }

    @Synchronized
    override fun close() {
        engine?.stop(gracePeriodMillis = 200, timeoutMillis = 1000)
        engine = null
        _status.value = ServerStatus(running = false, port = 0)
    }

    companion object {
        const val DEFAULT_PORT = 8443

        fun resolveHostName(): String =
            runCatching { InetAddress.getLocalHost().hostName }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?: "PhotoSync-PC"
    }
}
