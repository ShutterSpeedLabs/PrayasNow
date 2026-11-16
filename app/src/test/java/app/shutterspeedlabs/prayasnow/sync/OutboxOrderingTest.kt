package app.shutterspeedlabs.prayasnow.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OutboxOrderingTest {

    @Test
    fun `the first write uses the wall clock`() {
        assertEquals(1_000L, nextOutboxTimestamp(nowMs = 1_000L, latestCreatedAtMs = null))
    }

    @Test
    fun `a write in the same millisecond follows the newest entry`() {
        assertEquals(1_001L, nextOutboxTimestamp(nowMs = 1_000L, latestCreatedAtMs = 1_000L))
    }

    @Test
    fun `the wall clock wins when it is already ahead`() {
        assertEquals(5_000L, nextOutboxTimestamp(nowMs = 5_000L, latestCreatedAtMs = 1_000L))
    }

    @Test
    fun `a clock that jumps backwards still yields increasing timestamps`() {
        assertEquals(1_001L, nextOutboxTimestamp(nowMs = 900L, latestCreatedAtMs = 1_000L))
    }

    @Test
    fun `a submit followed by a reset in one tick keeps the reset last`() {
        var latest: Long? = null
        val stamps = (1..3).map {
            nextOutboxTimestamp(nowMs = 42_000L, latestCreatedAtMs = latest)
                .also { stamp -> latest = stamp }
        }

        assertEquals(3, stamps.distinct().size)
        assertTrue(stamps.zipWithNext().all { (previous, next) -> next > previous })
    }
}
