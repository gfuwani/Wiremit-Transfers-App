package com.wiremit

import com.wiremit.domain.FeeCalculator
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.math.BigDecimal

class FeeCalculatorTest {

    @ParameterizedTest(name = "amount={0} -> expectedFee={1}")
    @CsvSource(
        "10.00, 2.00",
        "50.00, 2.00",
        "66.67, 2.00",
        "100.00, 3.00",
        "1000.00, 30.00",
        "66.68, 2.00",
        "67.00, 2.01",
        "105.00, 3.15",
        "123.45, 3.70"
    )
    fun `calculates 3 percent fee with 2_00 USD minimum`(amountStr: String, expectedFeeStr: String) {
        val actualFee = FeeCalculator.calculateFee(BigDecimal(amountStr))
        assertEquals(BigDecimal(expectedFeeStr), actualFee)
    }

    @Test
    fun `calculates total as amount plus fee`() {
        assertEquals(BigDecimal("12.00"), FeeCalculator.calculateTotal(BigDecimal("10.00")))
        assertEquals(BigDecimal("68.67"), FeeCalculator.calculateTotal(BigDecimal("66.67")))
        assertEquals(BigDecimal("1030.00"), FeeCalculator.calculateTotal(BigDecimal("1000.00")))
    }

    @Test
    fun `rejects amounts outside 10 to 1000 USD range or with over 2 decimals`() {
        assertThrows(IllegalArgumentException::class.java) {
            FeeCalculator.calculateFee(BigDecimal("9.99"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            FeeCalculator.calculateFee(BigDecimal("1000.01"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            FeeCalculator.calculateFee(BigDecimal("-10.00"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            FeeCalculator.calculateFee(BigDecimal("50.125"))
        }
    }
}
