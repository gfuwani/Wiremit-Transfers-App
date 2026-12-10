package com.wiremit.transfers.domain

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Mirrors Wiremit's backend fee calculation for instant client-side preview.
 * Fee policy: 3% of the amount, minimum USD 2.00, allowed amount USD 10.00 - 1,000.00.
 */
object FeeCalculator {
    val MIN_AMOUNT: BigDecimal = BigDecimal("10.00")
    val MAX_AMOUNT: BigDecimal = BigDecimal("1000.00")
    private val FEE_RATE: BigDecimal = BigDecimal("0.03")
    private val MIN_FEE: BigDecimal = BigDecimal("2.00")

    fun calculateFee(amount: BigDecimal): BigDecimal {
        validateAmount(amount)
        val normalized = amount.setScale(2, RoundingMode.HALF_UP)
        val percentageFee = normalized.multiply(FEE_RATE).setScale(2, RoundingMode.HALF_UP)
        return if (percentageFee < MIN_FEE) MIN_FEE else percentageFee
    }

    fun calculateTotal(amount: BigDecimal): BigDecimal {
        val normalized = amount.setScale(2, RoundingMode.HALF_UP)
        return normalized.add(calculateFee(normalized)).setScale(2, RoundingMode.HALF_UP)
    }

    fun validateAmount(amount: BigDecimal) {
        if (amount.stripTrailingZeros().scale() > 2) {
            throw IllegalArgumentException("Amount cannot have more than 2 decimal places")
        }
        if (amount < MIN_AMOUNT || amount > MAX_AMOUNT) {
            throw IllegalArgumentException("Amount must be between $10.00 and $1,000.00")
        }
    }
}
