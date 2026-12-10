package com.example.myacceptor

import org.junit.Assert.*
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun testAmountExtractionStandard() {
        assertEquals(150f, AutoClickHelper.extractAmountFromText("₹150") ?: 0f, 0.01f)
        assertEquals(150f, AutoClickHelper.extractAmountFromText("₹ 150") ?: 0f, 0.01f)
        assertEquals(150.50f, AutoClickHelper.extractAmountFromText("₹150.50") ?: 0f, 0.01f)
        assertEquals(1250f, AutoClickHelper.extractAmountFromText("₹ 1,250") ?: 0f, 0.01f)
        assertEquals(1250.75f, AutoClickHelper.extractAmountFromText("₹1,250.75") ?: 0f, 0.01f)
    }

    @Test
    fun testAmountExtractionRsAndINR() {
        assertEquals(200f, AutoClickHelper.extractAmountFromText("Rs. 200") ?: 0f, 0.01f)
        assertEquals(85f, AutoClickHelper.extractAmountFromText("Rs 85") ?: 0f, 0.01f)
        assertEquals(99f, AutoClickHelper.extractAmountFromText("Rs.99") ?: 0f, 0.01f)
        assertEquals(450f, AutoClickHelper.extractAmountFromText("INR 450") ?: 0f, 0.01f)
        assertEquals(300f, AutoClickHelper.extractAmountFromText("300 Rs") ?: 0f, 0.01f)
        assertEquals(500f, AutoClickHelper.extractAmountFromText("500 ₹") ?: 0f, 0.01f)
    }

    @Test
    fun testAmountExtractionComplexText() {
        val sampleTrip = "Drop 4.5 km away\nFare: ₹ 275.50\nEstimated time: 15 mins"
        assertEquals(275.50f, AutoClickHelper.extractAmountFromText(sampleTrip) ?: 0f, 0.01f)

        // Non-fare numbers (e.g. distance or time) should NOT be parsed as fare
        assertNull(AutoClickHelper.extractAmountFromText("Distance 3.2 km"))
        assertNull(AutoClickHelper.extractAmountFromText("Order #99238"))
    }

    @Test
    fun testKeywordMatching() {
        val keywords = listOf("Accept", "Roll", "Book")

        assertEquals("Accept", AutoClickHelper.matchesKeywords("Accept Order", null, keywords))
        assertEquals("Accept", AutoClickHelper.matchesKeywords(null, "Accept Ride", keywords))
        assertEquals("Roll", AutoClickHelper.matchesKeywords("ROLL", null, keywords))
        assertEquals("Book", AutoClickHelper.matchesKeywords("Quick Book Now", null, keywords))
        assertNull(AutoClickHelper.matchesKeywords("Reject Order", null, keywords))
    }

    @Test
    fun testKeywordMatchingIsWholeWord() {
        val keywords = listOf("Accept", "Book", "Take")

        // Partial-word hits must not trigger a click
        assertNull(AutoClickHelper.matchesKeywords("Booking ID #4471", null, keywords))
        assertNull(AutoClickHelper.matchesKeywords("Ride Accepted", null, keywords))
        assertNull(AutoClickHelper.matchesKeywords("Mistake? Contact support", null, keywords))

        // Punctuation around the keyword is still a match
        assertEquals("Accept", AutoClickHelper.matchesKeywords("Accept!", null, keywords))
        assertEquals("Take", AutoClickHelper.matchesKeywords("(Take)", null, keywords))
        assertEquals("Accept", AutoClickHelper.matchesKeywords("Accept Ride", null, keywords))
    }

    @Test
    fun testSwipeActionDetection() {
        assertTrue(AutoClickHelper.isSwipeAction("Swipe to Accept", null))
        assertTrue(AutoClickHelper.isSwipeAction("Slide to accept order", null))
        assertTrue(AutoClickHelper.isSwipeAction(null, "SWIPE RIGHT"))
        assertFalse(AutoClickHelper.isSwipeAction("Click to Accept", null))
        assertFalse(AutoClickHelper.isSwipeAction("Roll", null))
    }
}
