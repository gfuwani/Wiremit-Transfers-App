package com.wiremit.transfers

import com.wiremit.transfers.domain.FeeCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.math.BigDecimal

class FeeCalculatorTest {

    @Test
    fun calculates_expected_fees_for_all_brief_cases() {
        assertEquals(BigDecimal("2.00"), FeeCalculator.calculateFee(BigDecimal("10.00")))
        assertEquals(BigDecimal("2.00"), FeeCalculator.calculateFee(BigDecimal("50.00")))
        assertEquals(BigDecimal("2.00"), FeeCalculator.calculateFee(BigDecimal("66.67")))
        assertEquals(BigDecimal("3.00"), FeeCalculator.calculateFee(BigDecimal("100.00")))
        assertEquals(BigDecimal("30.00"), FeeCalculator.calculateFee(BigDecimal("1000.00")))
    }

    @Test
    fun rejects_amounts_outside_allowed_range() {
        assertThrows(IllegalArgumentException::class.java) {
            FeeCalculator.calculateFee(BigDecimal("9.99"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            FeeCalculator.calculateFee(BigDecimal("1000.01"))
        }
    }
}
