package com.samyak.repostore.ui.activity

import android.content.Context
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.test.core.app.ApplicationProvider
import com.samyak.repostore.R
import com.samyak.repostore.data.auth.GitHubAuth
import com.samyak.repostore.data.auth.PendingDeviceFlow
import com.samyak.repostore.data.auth.SecureTokenStorage
import com.samyak.repostore.data.auth.SessionResetReason
import com.samyak.repostore.ui.screens.GitHubSignInRoute
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GitHubSignInActivityRobolectricTest {

    private lateinit var context: Context
    private lateinit var server: MockWebServer

    private val testCryptoBackend = object : SecureTokenStorage.CryptoBackend {
        override fun encrypt(plainText: String): Pair<ByteArray, ByteArray> =
            plainText.toByteArray(Charsets.UTF_8) to byteArrayOf(1, 2, 3, 4)

        override fun decrypt(encryptedBytes: ByteArray, iv: ByteArray): String =
            String(encryptedBytes, Charsets.UTF_8)

        override fun resetKey() {}
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        SecureTokenStorage.setCryptoBackendForTesting(testCryptoBackend)
        SecureTokenStorage.clearAll(context)

        server = MockWebServer()
        server.start()
        val fastClient = OkHttpClient.Builder()
            .connectTimeout(2, TimeUnit.SECONDS)
            .readTimeout(2, TimeUnit.SECONDS)
            .build()
        GitHubAuth.configureForTesting(
            okHttpClient = fastClient,
            testClientId = "test_client_id",
            deviceCodeEndpoint = server.url("/login/device/code").toString(),
            accessTokenEndpoint = server.url("/login/oauth/access_token").toString(),
            userApiEndpoint = server.url("/user").toString(),
            pollFloorMs = 5_000L,
            slowDownStepMs = 5_000L
        )
    }

    @After
    fun tearDown() {
        SecureTokenStorage.clearAll(context)
        SecureTokenStorage.setCryptoBackendForTesting(null)
        GitHubAuth.resetForTesting()
        server.shutdown()
    }

    @Test
    fun `GitHubSignInRoute resumes pending device flow across recreation without generating new code`() {
        server.enqueue(MockResponse().setBody("""{"error":"authorization_pending"}"""))

        val pending = PendingDeviceFlow(
            deviceCode = "dc_existing_session",
            userCode = "KEEP-1234",
            verificationUri = "https://github.com/login/device",
            intervalSeconds = 5,
            expiresAtEpochMs = System.currentTimeMillis() + 600_000L
        )
        GitHubAuth.savePendingDeviceFlow(context, pending)
        SecureTokenStorage.setSessionResetReason(context, SessionResetReason.CORRUPTED_OR_RESTORED)

        val controller1 = Robolectric.buildActivity(ComponentActivity::class.java)
            .create()
            .start()
            .resume()
        controller1.get().apply {
            setTheme(R.style.Theme_RepoStore)
            setContent {
                GitHubSignInRoute(onBackClick = {})
            }
        }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
        controller1.pause().stop().destroy()

        // Simulate Android killing/recreating the host Activity during browser handoff
        val controller2 = Robolectric.buildActivity(ComponentActivity::class.java)
            .create()
            .start()
            .resume()
        controller2.get().apply {
            setTheme(R.style.Theme_RepoStore)
            setContent {
                GitHubSignInRoute(onBackClick = {})
            }
        }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))

        assertNotNull(GitHubAuth.getPendingDeviceFlow(context))
        assertEquals("KEEP-1234", GitHubAuth.getPendingDeviceFlow(context)?.userCode)
        assertEquals(
            "Should NOT issue a new /login/device/code request when pending flow is still valid",
            0,
            server.requestCount
        )

        controller2.pause().stop().destroy()
    }

    @Test
    fun `GitHubSignInRoute keeps existing signed in user without triggering device flow`() {
        assertEquals(true, GitHubAuth.saveToken(context, "gho_active_token"))
        GitHubAuth.saveUser(
            context,
            GitHubAuth.GitHubUser(
                login = "existingDev",
                avatarUrl = null,
                name = "Existing Dev"
            )
        )

        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        controller.get().apply {
            setTheme(R.style.Theme_RepoStore)
            setContent {
                GitHubSignInRoute(onBackClick = {})
            }
        }
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(true, GitHubAuth.isSignedIn(context))
        assertEquals("existingDev", GitHubAuth.getUser(context)?.login)
        assertEquals(0, server.requestCount)

        controller.pause().stop().destroy()
    }
}
