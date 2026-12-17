package com.samyak.repostore.data.repository

import com.samyak.repostore.data.api.GitHubApi
import com.samyak.repostore.data.db.RepoDao
import com.samyak.repostore.data.model.AppCategory
import com.samyak.repostore.data.model.GitHubRepo
import com.samyak.repostore.data.model.GitHubSearchResponse
import com.samyak.repostore.data.model.SearchFilters
import com.samyak.repostore.data.model.SortOption
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AwesomeCatalogRepositoryTest {

    private lateinit var server: MockWebServer
    private lateinit var repoDao: RepoDao
    private lateinit var gitHubApi: GitHubApi

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        repoDao = mockk(relaxed = true)
        gitHubApi = mockk(relaxed = true)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun sampleCatalogJson(category: String, itemsJson: String): String = """
        {
          "category": "$category",
          "platform": "android",
          "lastUpdated": "2026-12-17T08:00:00Z",
          "totalCount": 1,
          "repositories": [$itemsJson]
        }
    """.trimIndent()

    private fun catalogRepoJson(
        id: Long,
        name: String,
        owner: String,
        stars: Int,
        language: String = "Kotlin",
        iconUrl: String? = "https://raw.githubusercontent.com/$owner/$name/main/icon.png",
        apkUrl: String = "https://github.com/$owner/$name/releases/download/v1.0.0/$name.apk"
    ): String {
        val iconField = if (iconUrl != null) "\"$iconUrl\"" else "null"
        return """
            {
              "id": $id,
              "name": "$name",
              "fullName": "$owner/$name",
              "owner": {
                "login": "$owner",
                "avatarUrl": "https://avatars.githubusercontent.com/u/1?v=4"
              },
              "description": "Open source Android app $name",
              "defaultBranch": "main",
              "htmlUrl": "https://github.com/$owner/$name",
              "stargazersCount": $stars,
              "forksCount": 42,
              "language": "$language",
              "topics": ["android", "foss"],
              "updatedAt": "2026-12-16T00:00:00Z",
              "createdAt": "2024-01-01T00:00:00Z",
              "downloadCount": 1500,
              "archived": false,
              "hasInstallersAndroid": true,
              "androidApk": {
                "tag": "v1.0.0",
                "fileName": "$name.apk",
                "apkUrl": "$apkUrl",
                "size": 10485760,
                "publishedAt": "2026-12-15T00:00:00Z"
              },
              "latestReleaseDate": "2026-12-15T00:00:00Z",
              "iconUrl": $iconField
            }
        """.trimIndent()
    }

    @Test
    fun `default logged-out mode fetches most-popular catalog without calling GitHubApi`() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                sampleCatalogJson(
                    category = "most-popular",
                    itemsJson = catalogRepoJson(101L, "CoolApp", "dev1", 8500)
                )
            )
        )

        val catalog = AwesomeCatalogDataSource(baseUrl = server.url("/catalog/").toString())
        val repo = GitHubRepository(
            repoDao = repoDao,
            apiProvider = { gitHubApi },
            awesomeCatalog = catalog,
            isSignedInProvider = { false }
        )

        assertTrue(repo.isUsingCatalogMode())
        val result = repo.getPopularAndroidApps(1)

        assertTrue(result.isSuccess)
        val apps = result.getOrThrow()
        assertEquals(1, apps.size)
        assertEquals("CoolApp", apps[0].repo.name)
        assertEquals(8500, apps[0].repo.stars)
        assertEquals(
            "https://raw.githubusercontent.com/dev1/CoolApp/main/icon.png",
            apps[0].iconUrls.first()
        )
        assertNotNull(apps[0].latestRelease)
        assertEquals("CoolApp.apk", apps[0].latestRelease?.assets?.first()?.name)

        val req = server.takeRequest()
        assertEquals("/catalog/most-popular.json", req.path)
        coVerify(exactly = 0) { gitHubApi.searchRepositories(any(), any(), any(), any(), any()) }

        // Subsequent getLatestRelease resolves from seeded cache without hitting GitHubApi
        val releaseResult = repo.getLatestRelease("dev1", "CoolApp")
        assertTrue(releaseResult.isSuccess)
        assertEquals("v1.0.0", releaseResult.getOrThrow().tagName)
        coVerify(exactly = 0) { gitHubApi.getLatestRelease(any(), any(), any()) }
    }

    @Test
    fun `default logged-out mode maps trending and category slugs including unit-converter`() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                sampleCatalogJson("trending", catalogRepoJson(1L, "TrendApp", "a", 500))
            )
        )
        server.enqueue(
            MockResponse().setBody(
                sampleCatalogJson("unit-converter", catalogRepoJson(2L, "UnitApp", "b", 200))
            )
        )

        val catalog = AwesomeCatalogDataSource(baseUrl = server.url("/catalog/").toString())
        val repo = GitHubRepository(
            repoDao = repoDao,
            apiProvider = { gitHubApi },
            awesomeCatalog = catalog,
            isSignedInProvider = { false }
        )

        val trending = repo.getAppsByCategory(AppCategory.TRENDING, 1).getOrThrow()
        assertEquals("TrendApp", trending.single().repo.name)
        assertEquals("/catalog/trending.json", server.takeRequest().path)

        val converters = repo.getAppsByCategory(AppCategory.UNIT_CONVERTOR, 1).getOrThrow()
        assertEquals("UnitApp", converters.single().repo.name)
        assertEquals("/catalog/categories/unit-converter.json", server.takeRequest().path)
    }

    @Test
    fun `default logged-out search filters all_json locally with filters and sorting`() = runBlocking {
        val items = listOf(
            catalogRepoJson(1L, "AlphaBrowser", "dev", 200, language = "Kotlin"),
            catalogRepoJson(2L, "ZetaBrowser", "dev", 5000, language = "Java"),
            catalogRepoJson(3L, "RustBrowser", "dev", 9000, language = "Rust")
        ).joinToString(",")
        server.enqueue(MockResponse().setBody(sampleCatalogJson("all", items)))

        val catalog = AwesomeCatalogDataSource(baseUrl = server.url("/catalog/").toString())
        val repo = GitHubRepository(
            repoDao = repoDao,
            apiProvider = { gitHubApi },
            awesomeCatalog = catalog,
            isSignedInProvider = { false }
        )

        val searchResult = repo.advancedSearchApps(
            query = "Browser",
            filters = SearchFilters(
                language = "Java",
                minStars = 1000,
                sortBy = SortOption.STARS
            ),
            page = 1
        ).getOrThrow()

        assertEquals(1, searchResult.totalCount)
        assertEquals("ZetaBrowser", searchResult.items.single().repo.name)
        assertEquals("/catalog/categories/all.json", server.takeRequest().path)
        coVerify(exactly = 0) { gitHubApi.searchRepositories(any(), any(), any(), any(), any()) }
    }

    @Test
    fun `signed-in user mode switches dynamically to live GitHubApi`() = runBlocking {
        var signedIn = false
        server.enqueue(
            MockResponse().setBody(
                sampleCatalogJson("trending", catalogRepoJson(1L, "CatalogApp", "dev", 100))
            )
        )
        coEvery {
            gitHubApi.searchRepositories(any(), any(), any(), any(), any())
        } returns GitHubSearchResponse(totalCount = 0, incompleteResults = false, items = emptyList())

        val catalog = AwesomeCatalogDataSource(baseUrl = server.url("/catalog/").toString())
        val repo = GitHubRepository(
            repoDao = repoDao,
            apiProvider = { gitHubApi },
            awesomeCatalog = catalog,
            isSignedInProvider = { signedIn }
        )

        // Signed out -> catalog
        assertTrue(repo.isUsingCatalogMode())
        assertEquals("CatalogApp", repo.getAppsByCategory(AppCategory.TRENDING, 1).getOrThrow().single().repo.name)
        assertEquals(1, server.requestCount)

        // Signed in -> live GitHubApi
        signedIn = true
        assertFalse(repo.isUsingCatalogMode())
        repo.getPopularAndroidApps(1)
        assertEquals(1, server.requestCount) // no additional catalog request
        coVerify(exactly = 1) { gitHubApi.searchRepositories(any(), any(), any(), any(), any()) }
    }

    @Test
    fun `default logged-out search falls back to live GitHubApi when app is missing from catalog`() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                sampleCatalogJson(
                    "all",
                    catalogRepoJson(1L, "CatalogOnlyApp", "Kotlin", 500)
                )
            )
        )
        val nonCatalogRepo = GitHubRepo(
            id = 99L,
            name = "OtherApp",
            fullName = "someone/OtherApp",
            description = "Other Android app not indexed in awesome-repostore",
            htmlUrl = "https://github.com/someone/OtherApp",
            stars = 420,
            forks = 20,
            language = "Kotlin",
            topics = listOf("android"),
            updatedAt = "2026-01-02T00:00:00Z",
            createdAt = "2026-01-01T00:00:00Z",
            archived = false,
            owner = GitHubRepo.Owner(
                login = "someone",
                avatarUrl = "https://avatars.githubusercontent.com/u/9",
                htmlUrl = "https://github.com/someone"
            ),
            defaultBranch = "main"
        )
        coEvery {
            gitHubApi.searchRepositories(any(), any(), any(), any(), any())
        } returns GitHubSearchResponse(
            totalCount = 1,
            incompleteResults = false,
            items = listOf(nonCatalogRepo)
        )
        coEvery { gitHubApi.getLatestRelease(any(), any()) } throws retrofit2.HttpException(
            retrofit2.Response.error<Any>(404, okhttp3.ResponseBody.create(null, ""))
        )
        coEvery { gitHubApi.getReleases(any(), any(), any()) } returns emptyList()

        val catalog = AwesomeCatalogDataSource(baseUrl = server.url("/catalog/").toString())
        val repo = GitHubRepository(
            repoDao = repoDao,
            apiProvider = { gitHubApi },
            awesomeCatalog = catalog,
            isSignedInProvider = { false }
        )

        val searchResult = repo.advancedSearchApps(
            query = "OtherApp",
            filters = SearchFilters.DEFAULT,
            page = 1
        ).getOrThrow()

        assertEquals(1, searchResult.items.size)
        assertEquals("OtherApp", searchResult.items.single().repo.name)
        coVerify(atLeast = 1) { gitHubApi.searchRepositories(any(), any(), any(), any(), any()) }
    }
}
