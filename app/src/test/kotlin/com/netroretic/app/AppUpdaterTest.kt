package com.netroretic.app

import com.netroretic.app.data.update.GitHubUpdateManager
import com.netroretic.app.data.update.SemVerComparator
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AppUpdaterTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun semVerComparison_handlesTagsAndPatchVersions() {
        assertTrue(SemVerComparator.isNewer("v1.1.0", "1.0.0"))
        assertTrue(SemVerComparator.isNewer("1.2.0", "1.1.9"))
        assertTrue(SemVerComparator.isNewer("2.0", "1.9.9"))
        assertFalse(SemVerComparator.isNewer("v1.1.0", "1.1.0"))
        assertFalse(SemVerComparator.isNewer("1.0.9", "1.1.0"))
    }

    @Test
    fun checkForUpdate_returnsReleaseWhenNewerExists() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "tag_name": "v1.2.0",
                  "name": "Netro Retic v1.2.0",
                  "body": "- Added schedule standby hint\n- Auto-update support",
                  "html_url": "https://github.com/baref00t-au/netro-retic-android/releases/tag/v1.2.0",
                  "draft": false,
                  "prerelease": false,
                  "assets": [
                    {
                      "name": "netro-retic-v1.2.0.apk",
                      "browser_download_url": "https://github.com/baref00t-au/netro-retic-android/releases/download/v1.2.0/netro-retic-v1.2.0.apk",
                      "size": 12582912
                    }
                  ]
                }
                """.trimIndent()
            )
        )

        val updater = GitHubUpdateManager(latestReleaseUrl = server.url("/releases/latest").toString())
        val release = updater.checkForUpdate(currentVersion = "1.1.0")
        assertNotNull(release)
        assertEquals("1.2.0", release!!.versionName)
        assertEquals("netro-retic-v1.2.0.apk", release.apkFileName)
        assertTrue(release.apkDownloadUrl!!.endsWith(".apk"))
    }

    @Test
    fun checkForUpdate_returnsNullWhenUpToDateOr404() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "tag_name": "v1.1.0",
                  "name": "Netro Retic v1.1.0",
                  "assets": []
                }
                """.trimIndent()
            )
        )
        val updater = GitHubUpdateManager(latestReleaseUrl = server.url("/releases/latest").toString())
        assertNull(updater.checkForUpdate(currentVersion = "1.1.0"))

        server.enqueue(MockResponse().setResponseCode(404))
        assertNull(updater.checkForUpdate(currentVersion = "1.1.0"))
    }
}
