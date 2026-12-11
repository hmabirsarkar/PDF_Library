package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.engine.AppUpdateManager
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppUpdateManagerTest {

    private fun createManager(): AppUpdateManager {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return AppUpdateManager(context = context, okHttpClient = OkHttpClient())
    }

    @Test
    fun `isNewerVersion detects semantic and run-based version increments`() {
        val manager = createManager()

        assertTrue(manager.isNewerVersion("v1.0.1", "1.0.0"))
        assertTrue(manager.isNewerVersion("v1.0.10", "1.0.9"))
        assertTrue(manager.isNewerVersion("v1.1.0", "1.0.99"))
        assertTrue(manager.isNewerVersion("v2.0.0", "1.9.9"))
    }

    @Test
    fun `isNewerVersion returns false for same or older versions`() {
        val manager = createManager()

        assertFalse(manager.isNewerVersion("v1.0.5", "1.0.5", remoteVersionCode = 6L, currentVersionCode = 6L))
        assertFalse(manager.isNewerVersion("v1.0.4", "1.0.5", remoteVersionCode = 5L, currentVersionCode = 6L))
        assertFalse(manager.isNewerVersion("1.0.0", "1.0.1"))
    }

    @Test
    fun `isNewerVersion handles legacy build suffixes and versionCode tiebreaker`() {
        val manager = createManager()

        assertTrue(manager.isNewerVersion("v1.0.0-b5", "1.0.0"))
        assertFalse(manager.isNewerVersion("v1.0.0-b5", "1.0.0-b5"))
        assertTrue(manager.isNewerVersion("v1.0.2", "1.0.2", remoteVersionCode = 8L, currentVersionCode = 7L))
        assertFalse(manager.isNewerVersion("v1.0.2", "1.0.2", remoteVersionCode = 7L, currentVersionCode = 8L))
    }

    @Test
    fun `cached pending update is invalidated once installed version matches`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("app_update_cache", Context.MODE_PRIVATE)
        prefs.edit().putString(
            "pending_update_json",
            """
            {
              "versionName": "${BuildConfig.VERSION_NAME}",
              "versionCode": ${BuildConfig.VERSION_CODE},
              "releaseTitle": "Current",
              "releaseNotes": "",
              "apkDownloadUrl": "https://example.com/app.apk",
              "apkSize": 1024,
              "htmlUrl": "https://example.com/releases"
            }
            """.trimIndent()
        ).commit()

        val manager = createManager()
        assertNull(manager.getCachedPendingUpdate())
    }

    @Test
    fun `cached pending update is preserved when cached version is newer`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("app_update_cache", Context.MODE_PRIVATE)
        prefs.edit().putString(
            "pending_update_json",
            """
            {
              "versionName": "99.0.0",
              "versionCode": 999,
              "releaseTitle": "PDF Library v99.0.0",
              "releaseNotes": "New features",
              "apkDownloadUrl": "https://example.com/app-v99.apk",
              "apkSize": 2048,
              "htmlUrl": "https://example.com/releases"
            }
            """.trimIndent()
        ).commit()

        val manager = createManager()
        val cached = manager.getCachedPendingUpdate()
        assertEquals("99.0.0", cached?.versionName)
        assertEquals(999L, cached?.versionCode)

        manager.clearPendingUpdate()
        assertNull(manager.getCachedPendingUpdate())
    }
}
