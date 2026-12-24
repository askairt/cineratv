package io.github.askairt.cineratv.data.provider

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.askairt.cineratv.model.ProviderOutcome
import io.github.askairt.cineratv.model.ProviderReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProviderHealthStoreTest {

  private val context: Context
    get() = ApplicationProvider.getApplicationContext()

  @Before
  fun setUp() {
    context.getSharedPreferences("cinera_provider_health", Context.MODE_PRIVATE)
      .edit().clear().commit()
    ProviderHealthStore.clear()
    ProviderHealthStore.attach(context)
  }

  @Test
  fun `records success averages and last matched title`() {
    ProviderHealthStore.record(
      ProviderReport(
        providerName = "Dubbindo",
        outcome = ProviderOutcome.NO_LINKS,
        message = "Opened page but no link",
        matchedTitle = "Home Alone",
        matchedYear = 1990,
        resultCount = 0,
        durationMs = 100L
      ),
      nowMs = 1_000L
    )
    ProviderHealthStore.record(
      ProviderReport(
        providerName = "Dubbindo",
        outcome = ProviderOutcome.SUCCESS,
        message = "Returned 2 links",
        matchedTitle = "Home Alone (1990)",
        matchedYear = 1990,
        resultCount = 2,
        durationMs = 300L
      ),
      nowMs = 2_000L
    )

    val health = ProviderHealthStore.health.value["Dubbindo"]
    assertNotNull(health)
    health!!
    assertEquals(2, health.queryCount)
    assertEquals(1, health.successCount)
    assertEquals(200L, health.averageDurationMs)
    assertEquals(ProviderOutcome.SUCCESS, health.lastOutcome)
    assertEquals("Home Alone (1990)", health.lastMatchedTitle)
    assertEquals(2_000L, health.lastQueryAtMs)
    assertEquals(2_000L, health.lastSuccessAtMs)
  }

  @Test
  fun `health survives a process restart`() {
    ProviderHealthStore.record(
      ProviderReport(
        providerName = "StreamPlay",
        outcome = ProviderOutcome.NO_SEARCH_RESULTS,
        message = "Search returned no results",
        durationMs = 50L
      ),
      nowMs = 5_000L
    )

    ProviderHealthStore.clearInMemoryOnlyForTest()
    ProviderHealthStore.attach(context)

    val health = ProviderHealthStore.health.value["StreamPlay"]
    assertNotNull(health)
    assertEquals(ProviderOutcome.NO_SEARCH_RESULTS, health!!.lastOutcome)
    assertEquals("Search returned no results", health.lastMessage)
  }
}
