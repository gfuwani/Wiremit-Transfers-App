package com.wiremit.repository

import com.wiremit.domain.CustomerResponse
import com.wiremit.domain.RecipientResponse
import com.wiremit.domain.TransferResponse
import com.wiremit.domain.TransferStatus
import java.math.BigDecimal
import java.sql.ResultSet
import java.sql.SQLException
import java.sql.Statement
import java.time.format.DateTimeFormatter
import javax.sql.DataSource

sealed interface CancelTransferResult {
    data class Cancelled(val transfer: TransferResponse) : CancelTransferResult
    data object NotFound : CancelTransferResult
    data class NotPending(val currentStatus: String) : CancelTransferResult
}

class DuplicateCustomerEmailException(val email: String) :
    RuntimeException("A customer with email $email already exists")

class TransferRepository(private val dataSource: DataSource) {

    fun customerExists(customerId: Long): Boolean {
        val sql = "SELECT 1 FROM customers WHERE id = ?"
        dataSource.connection.use { conn ->
            conn.prepareStatement(sql).use { stmt ->
                stmt.setLong(1, customerId)
                stmt.executeQuery().use { rs -> return rs.next() }
            }
        }
    }

    fun recipientBelongsToCustomer(recipientId: Long, customerId: Long): Boolean {
        val sql = "SELECT 1 FROM recipients WHERE id = ? AND customer_id = ?"
        dataSource.connection.use { conn ->
            conn.prepareStatement(sql).use { stmt ->
                stmt.setLong(1, recipientId)
                stmt.setLong(2, customerId)
                stmt.executeQuery().use { rs -> return rs.next() }
            }
        }
    }

    fun createCustomer(fullName: String, email: String, phone: String): CustomerResponse {
        val sql = "INSERT INTO customers (full_name, email, phone) VALUES (?, ?, ?)"
        val id = try {
            dataSource.connection.use { conn ->
                conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS).use { stmt ->
                    stmt.setString(1, fullName)
                    stmt.setString(2, email)
                    stmt.setString(3, phone)
                    stmt.executeUpdate()
                    stmt.generatedKeys.use { keys ->
                        if (!keys.next()) throw IllegalStateException("Failed to retrieve customer id")
                        keys.getLong(1)
                    }
                }
            }
        } catch (e: SQLException) {
            if (e.sqlState == "23505") throw DuplicateCustomerEmailException(email)
            throw e
        }
        return CustomerResponse(id = id, fullName = fullName, email = email, phone = phone)
    }

    fun createRecipient(
        customerId: Long,
        fullName: String,
        phoneOrAccount: String,
        country: String
    ): RecipientResponse {
        val sql = """
            INSERT INTO recipients (customer_id, full_name, phone_or_account, country)
            VALUES (?, ?, ?, ?)
        """.trimIndent()
        val id = dataSource.connection.use { conn ->
            conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS).use { stmt ->
                stmt.setLong(1, customerId)
                stmt.setString(2, fullName)
                stmt.setString(3, phoneOrAccount)
                stmt.setString(4, country)
                stmt.executeUpdate()
                stmt.generatedKeys.use { keys ->
                    if (!keys.next()) throw IllegalStateException("Failed to retrieve recipient id")
                    keys.getLong(1)
                }
            }
        }
        return RecipientResponse(
            id = id,
            customerId = customerId,
            fullName = fullName,
            phoneOrAccount = phoneOrAccount,
            country = country
        )
    }

    fun createTransfer(
        customerId: Long,
        recipientId: Long,
        amount: BigDecimal,
        fee: BigDecimal,
        total: BigDecimal
    ): TransferResponse {
        val insertSql = """
            INSERT INTO transfers (customer_id, recipient_id, amount, fee, total, status)
            VALUES (?, ?, ?, ?, ?, ?)
        """.trimIndent()

        val generatedId = dataSource.connection.use { conn ->
            conn.prepareStatement(insertSql, Statement.RETURN_GENERATED_KEYS).use { stmt ->
                stmt.setLong(1, customerId)
                stmt.setLong(2, recipientId)
                stmt.setBigDecimal(3, amount)
                stmt.setBigDecimal(4, fee)
                stmt.setBigDecimal(5, total)
                stmt.setString(6, TransferStatus.PENDING.name)
                stmt.executeUpdate()
                stmt.generatedKeys.use { keys ->
                    if (!keys.next()) throw IllegalStateException("Failed to retrieve generated transfer ID")
                    keys.getLong(1)
                }
            }
        }
        return findTransferById(generatedId)
            ?: throw IllegalStateException("Created transfer $generatedId could not be reloaded")
    }

    fun findTransferById(id: Long): TransferResponse? {
        val sql = """
            SELECT t.id, t.customer_id, c.full_name AS customer_name,
                   t.recipient_id, r.full_name AS recipient_name,
                   t.amount, t.fee, t.total, t.status, t.created_at
            FROM transfers t
            JOIN customers c ON c.id = t.customer_id
            JOIN recipients r ON r.id = t.recipient_id
            WHERE t.id = ?
        """.trimIndent()

        dataSource.connection.use { conn ->
            conn.prepareStatement(sql).use { stmt ->
                stmt.setLong(1, id)
                stmt.executeQuery().use { rs ->
                    return if (rs.next()) rs.toTransferResponse() else null
                }
            }
        }
    }

    fun cancelTransfer(id: Long): CancelTransferResult {
        val updateSql = """
            UPDATE transfers
            SET status = 'CANCELLED'
            WHERE id = ? AND status = 'PENDING'
        """.trimIndent()

        dataSource.connection.use { conn ->
            val updated = conn.prepareStatement(updateSql).use { stmt ->
                stmt.setLong(1, id)
                stmt.executeUpdate()
            }
            if (updated == 1) {
                val transfer = findTransferById(id)
                    ?: return CancelTransferResult.NotFound
                return CancelTransferResult.Cancelled(transfer)
            }
            val statusSql = "SELECT status FROM transfers WHERE id = ?"
            val existingStatus = conn.prepareStatement(statusSql).use { stmt ->
                stmt.setLong(1, id)
                stmt.executeQuery().use { rs ->
                    if (rs.next()) rs.getString("status") else null
                }
            } ?: return CancelTransferResult.NotFound
            return CancelTransferResult.NotPending(existingStatus)
        }
    }

    fun listCustomerTransfers(customerId: Long, status: TransferStatus?): List<TransferResponse> {
        val sql = buildString {
            append(
                """
                SELECT t.id, t.customer_id, c.full_name AS customer_name,
                       t.recipient_id, r.full_name AS recipient_name,
                       t.amount, t.fee, t.total, t.status, t.created_at
                FROM transfers t
                JOIN customers c ON c.id = t.customer_id
                JOIN recipients r ON r.id = t.recipient_id
                WHERE t.customer_id = ?
                """.trimIndent()
            )
            if (status != null) append(" AND t.status = ?")
            append(" ORDER BY t.created_at DESC, t.id DESC")
        }

        val results = mutableListOf<TransferResponse>()
        dataSource.connection.use { conn ->
            conn.prepareStatement(sql).use { stmt ->
                stmt.setLong(1, customerId)
                if (status != null) stmt.setString(2, status.name)
                stmt.executeQuery().use { rs ->
                    while (rs.next()) results.add(rs.toTransferResponse())
                }
            }
        }
        return results
    }

    fun listCustomers(): List<CustomerResponse> {
        val sql = "SELECT id, full_name, email, phone FROM customers ORDER BY id ASC"
        val results = mutableListOf<CustomerResponse>()
        dataSource.connection.use { conn ->
            conn.prepareStatement(sql).use { stmt ->
                stmt.executeQuery().use { rs ->
                    while (rs.next()) {
                        results.add(
                            CustomerResponse(
                                id = rs.getLong("id"),
                                fullName = rs.getString("full_name"),
                                email = rs.getString("email"),
                                phone = rs.getString("phone")
                            )
                        )
                    }
                }
            }
        }
        return results
    }

    fun listRecipientsForCustomer(customerId: Long): List<RecipientResponse> {
        val sql = """
            SELECT id, customer_id, full_name, phone_or_account, country
            FROM recipients
            WHERE customer_id = ?
            ORDER BY id ASC
        """.trimIndent()
        val results = mutableListOf<RecipientResponse>()
        dataSource.connection.use { conn ->
            conn.prepareStatement(sql).use { stmt ->
                stmt.setLong(1, customerId)
                stmt.executeQuery().use { rs ->
                    while (rs.next()) {
                        results.add(
                            RecipientResponse(
                                id = rs.getLong("id"),
                                customerId = rs.getLong("customer_id"),
                                fullName = rs.getString("full_name"),
                                phoneOrAccount = rs.getString("phone_or_account"),
                                country = rs.getString("country")
                            )
                        )
                    }
                }
            }
        }
        return results
    }

    private fun ResultSet.toTransferResponse(): TransferResponse {
        val timestamp = getTimestamp("created_at")
        val isoTimestamp = DateTimeFormatter.ISO_INSTANT.format(timestamp.toInstant())
        return TransferResponse(
            id = getLong("id"),
            customerId = getLong("customer_id"),
            customerName = getString("customer_name"),
            recipientId = getLong("recipient_id"),
            recipientName = getString("recipient_name"),
            amount = getBigDecimal("amount").setScale(2),
            fee = getBigDecimal("fee").setScale(2),
            total = getBigDecimal("total").setScale(2),
            status = getString("status"),
            createdAt = isoTimestamp
        )
    }
}