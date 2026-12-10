package com.wiremit.config

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import javax.sql.DataSource

data class DatabaseConfig(
    val jdbcUrl: String,
    val username: String,
    val password: String,
    val driverClassName: String = "org.postgresql.Driver",
    val maxPoolSize: Int = 10
) {
    companion object {
        fun fromEnv(env: Map<String, String> = System.getenv()): DatabaseConfig {
            val explicitUrl = env["DATABASE_URL"]?.takeIf { it.isNotBlank() }
            val host = env["DB_HOST"] ?: "localhost"
            val port = env["DB_PORT"] ?: "5432"
            val dbName = env["DB_NAME"] ?: "wiremit_transfers"
            val user = env["DB_USER"] ?: "wiremit"
            val password = env["DB_PASSWORD"] ?: "wiremit_local_dev_password"

            val jdbcUrl = explicitUrl ?: "jdbc:postgresql://$host:$port/$dbName"
            return DatabaseConfig(
                jdbcUrl = jdbcUrl,
                username = user,
                password = password
            )
        }
    }
}

object DatabaseFactory {
    fun createDataSource(config: DatabaseConfig): HikariDataSource {
        val hikariConfig = HikariConfig().apply {
            jdbcUrl = config.jdbcUrl
            username = config.username
            password = config.password
            driverClassName = config.driverClassName
            maximumPoolSize = config.maxPoolSize
            isAutoCommit = true
            validationTimeout = 3000
            connectionTimeout = 5000
        }
        return HikariDataSource(hikariConfig)
    }

    fun isHealthy(dataSource: DataSource): Boolean {
        return try {
            dataSource.connection.use { conn ->
                conn.prepareStatement("SELECT 1").use { stmt ->
                    stmt.executeQuery().use { rs -> rs.next() }
                }
            }
        } catch (_: Exception) {
            false
        }
    }
}
