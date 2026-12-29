package com.samyak.repostore.data.repository

import com.samyak.repostore.data.api.GitHubApi
import com.samyak.repostore.data.db.CachedRepoDao
import com.samyak.repostore.data.db.CachedRepoEntity
import com.samyak.repostore.data.model.AppItem
import com.samyak.repostore.data.model.GitHubRelease
import com.samyak.repostore.data.model.ReleaseAsset
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.TimeUnit

class LatestReleaseCacheTest {

    private val api = mockk<GitHubApi>()
    private val cachedRepoDao = mockk<CachedRepoDao>(relaxed = true)
    private val repository = GitHubRepository(
        repoDao = mockk(relaxed = true),
        cachedRepoDao = cachedRepoDao,
        apiProvider = { api }
    )

    @Test
    fun `a recently stored release is returned without calling GitHub`() = runBlocking {
        storeRelease("v1.0.0", ageMs = TimeUnit.MINUTES.toMillis(5))

        assertEquals("v1.0.0", repository.getLatestRelease("dev", "App").getOrThrow().tagName)
        coVerify(exactly = 0) { api.getLatestRelease(any(), any(), any()) }
    }

    @Test
    fun `an old stored release is fetched again and stored with a new time`() = runBlocking {
        storeRelease("v1.0.0", ageMs = TimeUnit.DAYS.toMillis(2))
        coEvery { api.getLatestRelease("dev", "App", any()) } returns release("v1.1.0")
        val stored = slot<CachedRepoEntity>()
        coEvery { cachedRepoDao.upsertRepo(capture(stored)) } returns Unit
        val startedAt = System.currentTimeMillis()

        assertEquals("v1.1.0", repository.getLatestRelease("dev", "App").getOrThrow().tagName)
        assertEquals("v1.1.0", stored.captured.latestReleaseTag)
        assertTrue(stored.captured.lastUpdatedEpochMs >= startedAt)
    }

    @Test
    fun `an old stored release is still returned when GitHub cannot be reached`() = runBlocking {
        storeRelease("v1.0.0", ageMs = TimeUnit.DAYS.toMillis(2))
        coEvery { api.getLatestRelease("dev", "App", any()) } throws IOException("offline")

        assertEquals("v1.0.0", repository.getLatestRelease("dev", "App").getOrThrow().tagName)
    }

    @Test
    fun `an old stored release is not replaced by an older catalog release`() = runBlocking {
        val catalogItem = mockk<AppItem> { every { latestRelease } returns release("v0.9.0") }
        val catalog = mockk<AwesomeCatalogDataSource>(relaxed = true) {
            every { findCachedByFullName("dev/app") } returns catalogItem
        }
        val signedOutRepository = GitHubRepository(
            repoDao = mockk(relaxed = true),
            cachedRepoDao = cachedRepoDao,
            apiProvider = { api },
            awesomeCatalog = catalog,
            isSignedInProvider = { false }
        )
        storeRelease("v1.0.0", ageMs = TimeUnit.DAYS.toMillis(2))
        coEvery { api.getLatestRelease("dev", "App", any()) } returns release("v1.1.0")

        assertEquals("v1.1.0", signedOutRepository.getLatestRelease("dev", "App").getOrThrow().tagName)
    }

    @Test
    fun `a fetched release is stored with every asset`() = runBlocking {
        storeRelease("v1.0.0", ageMs = TimeUnit.DAYS.toMillis(2))
        coEvery { api.getLatestRelease("dev", "App", any()) } returns release("v1.1.0", "App.apk", "App.xapk")
        val stored = slot<CachedRepoEntity>()
        coEvery { cachedRepoDao.upsertRepo(capture(stored)) } returns Unit

        repository.getLatestRelease("dev", "App")

        val assets = stored.captured.toAppItem().latestRelease?.assets.orEmpty()
        assertEquals(listOf("App.apk", "App.xapk"), assets.map { it.name })
    }

    private fun storeRelease(tag: String, ageMs: Long) {
        coEvery { cachedRepoDao.getCachedRepoByFullName("dev/App") } returns CachedRepoEntity(
            id = 1L,
            name = "App",
            fullName = "dev/App",
            description = null,
            htmlUrl = "https://github.com/dev/App",
            stars = 10,
            forks = 1,
            language = "Kotlin",
            updatedAt = "2026-12-01T00:00:00Z",
            createdAt = "2026-01-01T00:00:00Z",
            archived = false,
            defaultBranch = "main",
            ownerLogin = "dev",
            ownerAvatarUrl = "",
            ownerHtmlUrl = "https://github.com/dev",
            topics = null,
            latestReleaseTag = tag,
            latestReleaseName = tag,
            latestReleaseBody = null,
            latestReleasePublishedAt = "2026-12-01T00:00:00Z",
            apkAssetSummaryJson = null,
            iconUrlsJson = null,
            categoryTag = null,
            lastUpdatedEpochMs = System.currentTimeMillis() - ageMs
        )
    }

    private fun release(tag: String, vararg assetNames: String) = GitHubRelease(
        id = 2L,
        tagName = tag,
        name = tag,
        body = null,
        htmlUrl = "https://github.com/dev/App/releases/tag/$tag",
        publishedAt = "2026-12-28T00:00:00Z",
        prerelease = false,
        draft = false,
        assets = assetNames.mapIndexed { index, name ->
            ReleaseAsset(
                id = index.toLong(),
                name = name,
                size = 1L,
                downloadCount = 0,
                downloadUrl = "https://github.com/dev/App/releases/download/$tag/$name",
                contentType = "application/octet-stream"
            )
        }
    )
}
