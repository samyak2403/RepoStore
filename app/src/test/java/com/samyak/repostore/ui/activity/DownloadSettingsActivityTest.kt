package com.samyak.repostore.ui.activity

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.samyak.repostore.RepoStoreApp
import com.samyak.repostore.ui.screens.normalizeProxyUrlInput
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DownloadSettingsActivityTest {

    @Test
    fun `normalizeProxyUrlInput adds https scheme and trailing slash`() {
        assertNull(normalizeProxyUrlInput(""))
        assertNull(normalizeProxyUrlInput("   "))
        assertEquals("https://gh-proxy.com/", normalizeProxyUrlInput("gh-proxy.com"))
        assertEquals("https://ghproxy.net/", normalizeProxyUrlInput("https://ghproxy.net"))
        assertEquals("http://localhost:8080/", normalizeProxyUrlInput("http://localhost:8080/"))
    }

    @Test
    fun `DownloadSettingsStore persists mirror proxy, multi-part, and thread count`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>() as RepoStoreApp
        val store = app.container.downloadSettingsStore

        store.setMirrorProxyEnabled(true)
        store.setMirrorProxyUrl("https://gh-proxy.com/")
        store.setMultiPartEnabled(true)
        store.setThreadCount(8)

        val settings = store.getSettings()
        assertTrue(settings.mirrorProxyEnabled)
        assertEquals("https://gh-proxy.com/", settings.mirrorProxyUrl)
        assertTrue(settings.multiPartEnabled)
        assertEquals(8, settings.threadCount)
    }
}
