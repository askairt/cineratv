package io.github.askairt.cineratv.ui.screens

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.askairt.cineratv.model.AddonDirectoryItem
import io.github.askairt.cineratv.ui.theme.CineraTheme
import io.github.askairt.cineratv.ui.viewmodel.AddonsUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w1000dp-h800dp")
class OnlineAddonCatalogUiTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun `controls expose search, load, category and type actions`() {
    var loaded = 0
    var query = ""
    var category = ""
    var type = ""

    composeRule.setContent {
      CineraTheme(darkTheme = true) {
        OnlineCatalogControls(
          uiState = AddonsUiState(
            onlineCatalogQuery = "",
            onlineCatalogCategory = "All",
            onlineCatalogType = "All"
          ),
          categories = listOf("All", "Catalogs", "Streams", "Subtitles"),
          types = listOf("All", "movie", "series"),
          totalCount = 651,
          matchedCount = 651,
          onLoad = { loaded++ },
          onQueryChange = { query = it },
          onCategorySelected = { category = it },
          onTypeSelected = { type = it }
        )
      }
    }
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("online_catalog_search").assertExists()
    composeRule.onNodeWithText("651 add-ons available").assertExists()

    composeRule.onNodeWithTag("online_catalog_load").performClick()
    composeRule.waitForIdle()
    assertEquals(1, loaded)

    composeRule.onNodeWithTag("online_catalog_category_streams").performClick()
    composeRule.waitForIdle()
    assertEquals("Streams", category)

    composeRule.onNodeWithTag("online_catalog_type_series").performClick()
    composeRule.waitForIdle()
    assertEquals("series", type)

    assertEquals("", query)
  }

  @Test
  fun `controls show the filtered count and refresh label once loaded`() {
    composeRule.setContent {
      CineraTheme(darkTheme = true) {
        OnlineCatalogControls(
          uiState = AddonsUiState(
            onlineCatalogQuery = "dune",
            onlineCatalogCategory = "Streams",
            onlineCatalogType = "movie",
            onlineCatalogItems = listOf(
              AddonDirectoryItem(
                name = "Dune Streams",
                manifestUrl = "https://dune.example/manifest.json",
                category = "Streams",
                types = listOf("movie")
              )
            )
          ),
          categories = listOf("All", "Streams"),
          types = listOf("All", "movie", "series"),
          totalCount = 651,
          matchedCount = 2,
          onLoad = {},
          onQueryChange = {},
          onCategorySelected = {},
          onTypeSelected = {}
        )
      }
    }
    composeRule.waitForIdle()

    composeRule.onNodeWithText("2 of 651 add-ons match").assertExists()
    composeRule.onNodeWithText("Refresh Catalog").assertExists()
  }

  @Test
  fun `directory row installs the item's manifest and flips to installed`() {
    var installedUrl: String? = null
    val item = AddonDirectoryItem(
      name = "Itau Cultural Play",
      manifestUrl = "https://stremio-icplay.fly.dev/manifest.json",
      description = "Stream de filmes e series do Itau Cultural Play",
      category = "Streams",
      types = listOf("movie", "series")
    )

    composeRule.setContent {
      CineraTheme(darkTheme = true) {
        AddonDirectoryRow(item = item, isInstalled = false, onInstall = { installedUrl = item.manifestUrl })
      }
    }
    composeRule.waitForIdle()

    composeRule.onNodeWithText("Itau Cultural Play").assertExists()
    composeRule.onNodeWithText("STREAMS").assertExists()
    composeRule.onNodeWithTag("directory_install_itau_cultural_play").performClick()
    composeRule.waitForIdle()
    assertEquals(item.manifestUrl, installedUrl)
  }

  @Test
  fun `directory row shows installed state and re-installs on tap`() {
    var installs = 0
    composeRule.setContent {
      CineraTheme(darkTheme = true) {
        AddonDirectoryRow(
          item = AddonDirectoryItem(
            name = "Example Subs",
            manifestUrl = "https://example.com/manifest.json",
            category = "Subtitles"
          ),
          isInstalled = true,
          onInstall = { installs++ }
        )
      }
    }
    composeRule.waitForIdle()

    composeRule.onNodeWithText("Installed").assertExists()
    composeRule.onNodeWithTag("directory_install_example_subs").performClick()
    composeRule.waitForIdle()
    // Installed rows keep their button wired for refresh/install, same as the curated list.
    assertEquals(1, installs)
  }
}
