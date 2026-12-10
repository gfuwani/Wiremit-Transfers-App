package com.wiremit.routes

import com.wiremit.config.DatabaseFactory
import com.wiremit.domain.HealthResponse
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.call
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import javax.sql.DataSource

fun Route.healthRoutes(dataSource: DataSource) {
    get("/health") {
        if (DatabaseFactory.isHealthy(dataSource)) {
            call.respond(HttpStatusCode.OK, HealthResponse(status = "ok"))
        } else {
            call.respond(
                HttpStatusCode.ServiceUnavailable,
                HealthResponse(status = "error", message = "Database connection unavailable")
            )
        }
    }
}
