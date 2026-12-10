package com.wiremit

import com.fasterxml.jackson.annotation.JsonInclude
import com.fasterxml.jackson.core.JsonProcessingException
import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.SerializationFeature
import com.wiremit.config.DatabaseConfig
import com.wiremit.config.DatabaseFactory
import com.wiremit.domain.ErrorResponse
import com.wiremit.repository.TransferRepository
import com.wiremit.routes.healthRoutes
import com.wiremit.routes.transferRoutes
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.jackson.jackson
import io.ktor.server.application.Application
import io.ktor.server.application.call
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.callloging.CallLogging
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.response.respond
import io.ktor.server.routing.routing
import javax.sql.DataSource

fun main() {
    val port = System.getenv("PORT")?.toIntOrNull() ?: 8080
    val dbConfig = DatabaseConfig.fromEnv()
    val dataSource = DatabaseFactory.createDataSource(dbConfig)

    Runtime.getRuntime().addShutdownHook(Thread {
        dataSource.close()
    })

    embeddedServer(Netty, port = port, host = "0.0.0.0") {
        configureApp(dataSource)
    }.start(wait = true)
}

fun Application.configureApp(dataSource: DataSource) {
    val repository = TransferRepository(dataSource)

    install(CallLogging)
    install(ContentNegotiation) {
        jackson {
            setSerializationInclusion(JsonInclude.Include.NON_NULL)
            enable(SerializationFeature.WRITE_BIGDECIMAL_AS_PLAIN)
            disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
        }
    }
    install(StatusPages) {
        exception<BadRequestException> { call, cause ->
            call.respond(
                HttpStatusCode.BadRequest,
                ErrorResponse(cause.message ?: "Malformed request body")
            )
        }
        exception<JsonProcessingException> { call, _ ->
            call.respond(
                HttpStatusCode.BadRequest,
                ErrorResponse("Invalid JSON payload or field types")
            )
        }
        exception<Throwable> { call, cause ->
            call.application.environment.log.error("Unhandled exception", cause)
            call.respond(
                HttpStatusCode.InternalServerError,
                ErrorResponse("Internal server error")
            )
        }
    }

    routing {
        healthRoutes(dataSource)
        transferRoutes(repository)
    }
}
