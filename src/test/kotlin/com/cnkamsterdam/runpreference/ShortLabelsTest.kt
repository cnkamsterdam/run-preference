package com.cnkamsterdam.runpreference

import org.junit.Assert.assertEquals
import org.junit.Test

class ShortLabelsTest {

    @Test
    fun `uses the initials of camel case words`() {
        assertEquals(listOf("OS", "PS"), shortLabels(listOf("OrderService", "PaymentService")))
    }

    @Test
    fun `uses the initials of separated words`() {
        assertEquals(listOf("OS", "PG"), shortLabels(listOf("order-service", "payment gateway")))
    }

    @Test
    fun `keeps numbers apart from words`() {
        assertEquals(listOf("A1", "A2"), shortLabels(listOf("App 1", "App2")))
    }

    @Test
    fun `uses the first letters of a single word`() {
        assertEquals(listOf("We", "Ap"), shortLabels(listOf("web", "Application")))
    }

    @Test
    fun `is limited to three initials`() {
        assertEquals(listOf("MVL"), shortLabels(listOf("MyVeryLongConfigurationName")))
    }

    @Test
    fun `falls back to full names when initials collide`() {
        assertEquals(
            listOf("OrderService", "OfferService", "PS"),
            shortLabels(listOf("OrderService", "OfferService", "PaymentService")),
        )
    }

    @Test
    fun `falls back to the full name when there are no letters or digits`() {
        assertEquals(listOf("***"), shortLabels(listOf("***")))
    }
}
