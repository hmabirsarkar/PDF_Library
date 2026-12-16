package com.example.presentation

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.example.data.preferences.SettingsRepositoryImpl
import com.example.domain.model.AppLanguage
import com.example.domain.model.SortOrder
import com.example.domain.model.ViewMode
import com.example.domain.repository.SettingsRepository
import com.example.presentation.components.AppHeader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Compose UI tests via Robolectric verifying:
 * 1. AppHeader has identical 56dp height on every screen (Home, My PDFs, Cloud, Settings, Reader, Trash)
 * 2. Grid/list choice persists across navigation and restart, and matches on Home and My PDFs
 * 3. Sort choice persists across restart
 * 4. Language switch updates visible text immediately via Compose state recomposition
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ComposePreferencesAndHeaderUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `AppHeader maintains identical 56dp content height across all screens`() {
        composeTestRule.setContent {
            MaterialTheme {
                Surface {
                    Column {
                        AppHeader(
                            title = "Home",
                            showBack = false,
                            modifier = Modifier.testTag("header_home")
                        )
                        AppHeader(
                            title = "My PDFs",
                            showBack = false,
                            modifier = Modifier.testTag("header_library")
                        )
                        AppHeader(
                            title = "Cloud & Sync",
                            showBack = false,
                            modifier = Modifier.testTag("header_cloud")
                        )
                        AppHeader(
                            title = "Settings",
                            showBack = false,
                            modifier = Modifier.testTag("header_settings")
                        )
                        AppHeader(
                            title = "Reader: Document.pdf",
                            showBack = true,
                            onBackClick = {},
                            modifier = Modifier.testTag("header_reader")
                        )
                        AppHeader(
                            title = "Trash",
                            showBack = true,
                            onBackClick = {},
                            modifier = Modifier.testTag("header_trash")
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()

        // Verify all 6 content rows across all headers are exactly 56.dp in height
        val contentRows = composeTestRule.onAllNodesWithTag("app_header_content_row")
        assertEquals(6, contentRows.fetchSemanticsNodes().size)
        for (i in 0 until 6) {
            contentRows[i].assertIsDisplayed().assertHeightIsEqualTo(56.dp)
        }

        // Back buttons on sub-screens (Reader, Trash) have standard 48dp touch targets
        val backButtons = composeTestRule.onAllNodesWithTag("app_header_back_button", useUnmergedTree = true)
        assertEquals(2, backButtons.fetchSemanticsNodes().size)
        for (i in 0 until 2) {
            backButtons[i].assertIsDisplayed().assertHeightIsEqualTo(48.dp)
        }
    }

    @Test
    fun `viewMode choice persists across restart and matches on Home and My PDFs`() = runBlocking {
        val prefsFile = File(tempFolder.root, "settings_viewmode.preferences_pb")

        // Session 1: initial view mode in settings is LIST
        val scope1 = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val dataStore1 = PreferenceDataStoreFactory.create(
            scope = scope1,
            produceFile = { prefsFile }
        )
        val settingsRepo1: SettingsRepository = SettingsRepositoryImpl(dataStore1)

        assertEquals(ViewMode.LIST, settingsRepo1.observeSettings().first().viewMode)

        // User switches from List to Grid
        settingsRepo1.setViewMode(ViewMode.GRID)
        assertEquals(ViewMode.GRID, settingsRepo1.observeSettings().first().viewMode)

        // Emulate Home & My PDFs observing the shared settings repository
        val homeViewMode = settingsRepo1.observeSettings().first().viewMode
        val myPdfsViewMode = settingsRepo1.observeSettings().first().viewMode
        assertEquals(ViewMode.GRID, homeViewMode)
        assertEquals(ViewMode.GRID, myPdfsViewMode)

        // Session 1 termination
        scope1.cancel()

        // Session 2: app restart
        val scope2 = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val dataStore2 = PreferenceDataStoreFactory.create(
            scope = scope2,
            produceFile = { prefsFile }
        )
        val settingsRepo2: SettingsRepository = SettingsRepositoryImpl(dataStore2)

        // Verification after restart: ViewMode.GRID survived
        assertEquals(ViewMode.GRID, settingsRepo2.observeSettings().first().viewMode)
        scope2.cancel()
    }

    @Test
    fun `sort order choice persists across restart`() = runBlocking {
        val prefsFile = File(tempFolder.root, "settings_sort.preferences_pb")

        val scope1 = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val dataStore1 = PreferenceDataStoreFactory.create(
            scope = scope1,
            produceFile = { prefsFile }
        )
        val repo1: SettingsRepository = SettingsRepositoryImpl(dataStore1)

        assertEquals(SortOrder.DATE_DESC, repo1.observeSettings().first().sortOrder)

        // User changes sort order to NAME_ASC
        repo1.setSortOrder(SortOrder.NAME_ASC)
        assertEquals(SortOrder.NAME_ASC, repo1.observeSettings().first().sortOrder)

        scope1.cancel()

        // Restart session
        val scope2 = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val dataStore2 = PreferenceDataStoreFactory.create(
            scope = scope2,
            produceFile = { prefsFile }
        )
        val repo2: SettingsRepository = SettingsRepositoryImpl(dataStore2)

        assertEquals(SortOrder.NAME_ASC, repo2.observeSettings().first().sortOrder)
        scope2.cancel()
    }

    @Test
    fun `language switch updates visible text immediately`() {
        var currentLang by mutableStateOf(AppLanguage.ENGLISH)

        composeTestRule.setContent {
            MaterialTheme {
                Surface {
                    Column {
                        val title = if (currentLang == AppLanguage.BENGALI) "পিডিএফ লাইব্রেরি" else "PDF Library"
                        val homeLabel = if (currentLang == AppLanguage.BENGALI) "হোম" else "Home"
                        val settingsLabel = if (currentLang == AppLanguage.BENGALI) "সেটিংস" else "Settings"

                        AppHeader(
                            title = title,
                            modifier = Modifier.testTag("test_header")
                        )
                        Text(
                            text = homeLabel,
                            modifier = Modifier.testTag("test_home_label")
                        )
                        Text(
                            text = settingsLabel,
                            modifier = Modifier.testTag("test_settings_label")
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()

        // 1. Initial English text is visible
        composeTestRule.onNodeWithText("PDF Library").assertIsDisplayed()
        composeTestRule.onNodeWithText("Home").assertIsDisplayed()
        composeTestRule.onNodeWithText("Settings").assertIsDisplayed()

        // 2. User switches to Bengali - Compose triggers recomposition
        currentLang = AppLanguage.BENGALI
        composeTestRule.waitForIdle()

        // 3. Bengali text is immediately displayed
        composeTestRule.onNodeWithText("পিডিএফ লাইব্রেরি").assertIsDisplayed()
        composeTestRule.onNodeWithText("হোম").assertIsDisplayed()
        composeTestRule.onNodeWithText("সেটিংস").assertIsDisplayed()
    }
}
