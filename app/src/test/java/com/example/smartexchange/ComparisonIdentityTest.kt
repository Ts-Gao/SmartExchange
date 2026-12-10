package com.example.smartexchange

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ComparisonIdentityTest {
    @Test
    fun sameDirectionAndMarketShareIdentityRegardlessOfId() {
        val first = WatchItem("first", "USD", "ARS", AssetType.CURRENCY, "blue")
        val second = WatchItem("second", "USD", "ARS", AssetType.CURRENCY, "blue")

        assertEquals(first.comparisonKey(), second.comparisonKey())
    }

    @Test
    fun differentArsMarketsRemainSeparateComparisons() {
        val blue = WatchItem("blue", "USD", "ARS", AssetType.CURRENCY, "blue")
        val official = WatchItem("official", "USD", "ARS", AssetType.CURRENCY, "official")

        assertNotEquals(blue.comparisonKey(), official.comparisonKey())
    }

    @Test
    fun reverseDirectionIsNotADuplicateAndNonArsMarketIsIgnored() {
        val forward = WatchItem("forward", "USD", "CNY", AssetType.CURRENCY, "blue")
        val reverse = WatchItem("reverse", "CNY", "USD", AssetType.CURRENCY, "blue")
        val otherUnusedMarket = WatchItem("other", "USD", "CNY", AssetType.CURRENCY, "official")

        assertNotEquals(forward.comparisonKey(), reverse.comparisonKey())
        assertEquals(forward.comparisonKey(), otherUnusedMarket.comparisonKey())
    }

    @Test
    fun deduplicationKeepsFirstOccurrenceAndListOrder() {
        val first = WatchItem("first", "USD", "ARS", AssetType.CURRENCY, "blue")
        val otherPair = WatchItem("other", "CNY", "USD", AssetType.CURRENCY)
        val duplicate = WatchItem("duplicate", "USD", "ARS", AssetType.CURRENCY, "blue")

        assertEquals(listOf(first, otherPair), deduplicateWatchItems(listOf(first, otherPair, duplicate)))
    }
}
