package com.samyak.repostore.data.repository

import com.samyak.repostore.data.api.GitHubApi
import com.samyak.repostore.data.api.RetrofitClient
import android.util.Log
import com.samyak.repostore.data.db.CachedRepoDao
import com.samyak.repostore.data.db.CachedRepoEntity
import com.samyak.repostore.data.db.RepoDao
import com.samyak.repostore.data.model.*
import com.samyak.repostore.util.GitHubUrlParser
import com.samyak.repostore.util.VersionComparator
import com.samyak.gitcore.util.IconResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.concurrent.ConcurrentHashMap

class GitHubRepository(
    private val repoDao: RepoDao,
    private val cachedRepoDao: CachedRepoDao? = null,
    private val apiProvider: () -> GitHubApi = { RetrofitClient.api },
    private val awesomeCatalog: AwesomeCatalogDataSource? = null,
    private val isSignedInProvider: () -> Boolean = { true }
) {

    companion object {
        private const val TAG = "GitHubRepository"
        private const val CATALOG_PAGE_SIZE = 30
    }

    private val api get() = apiProvider()
    private val shouldUseCatalog: Boolean get() = awesomeCatalog != null && !isSignedInProvider()

    fun isUsingCatalogMode(): Boolean = shouldUseCatalog

    // In-memory cache. These are read/written from many parallel IO coroutines
    // (e.g. filterReposWithApk fans out with async{}), so they must be thread-safe.
    // ConcurrentHashMap disallows null values, so repos that are known to have NO
    // release (HTTP 404) are tracked in a separate concurrent set instead of a null entry.
    private val releaseCache = ConcurrentHashMap<String, Pair<Long, GitHubRelease>>()
    private val releaseCacheTtlMs = 5 * 60 * 1000L // 5 minutes in-memory TTL
    private val dbReleaseCacheTtlMs = 60 * 60 * 1000L // 1 hour TTL for releases stored in Room
    private val noReleaseRepos = ConcurrentHashMap<String, Long>()

    private val totalDownloadsCache = ConcurrentHashMap<String, Long>()
    private val screenshotCache = ConcurrentHashMap<String, List<String>>()
    private val developerReposCache = ConcurrentHashMap<String, Pair<Long, List<AppItem>>>()
    private val userCache = ConcurrentHashMap<String, Pair<Long, GitHubUser>>()
    private val contributorsCache = ConcurrentHashMap<String, Pair<Long, List<GitHubUser>>>()
    private val apkReposCache = ConcurrentHashMap<String, Boolean>() // Cache for repos with APK
    
    private var lastFetchTime = 0L
    private val cacheValidityMs = 10 * 60 * 1000L // 10 minutes
    private val developerCacheValidityMs = 15 * 60 * 1000L // 15 minutes

    private suspend fun cacheAppItems(items: List<AppItem>, categoryTag: String? = null) {
        if (cachedRepoDao == null || items.isEmpty()) return
        try {
            val entities = items.map { CachedRepoEntity.fromAppItem(it, categoryTag) }
            cachedRepoDao.upsertRepos(entities)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to cache repository items", e)
        }
    }

    private suspend fun getCachedAppItemsByCategory(categoryTag: String): List<AppItem> {
        if (cachedRepoDao == null) return emptyList()
        return try {
            cachedRepoDao.getCachedReposByCategory(categoryTag).map { it.toAppItem() }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private suspend fun getAllCachedAppItems(): List<AppItem> {
        if (cachedRepoDao == null) return emptyList()
        return try {
            cachedRepoDao.getAllCachedRepos().map { it.toAppItem() }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private suspend fun cacheCatalogItems(items: List<AppItem>, categoryTag: String? = null) {
        if (items.isEmpty()) return
        val now = System.currentTimeMillis()
        items.forEach { item ->
            val key = item.repo.fullName.lowercase()
            item.latestRelease?.let { release ->
                releaseCache[key] = now to release
                apkReposCache[key] = hasInstallableAsset(release)
            }
        }
        try {
            repoDao.insertRepos(items.map { it.repo })
        } catch (e: Exception) {
            Log.e(TAG, "Failed to cache catalog repositories", e)
        }
        cacheAppItems(items, categoryTag)
    }

    private fun paginateCatalog(items: List<AppItem>, page: Int, pageSize: Int = CATALOG_PAGE_SIZE): List<AppItem> {
        val safePage = page.coerceAtLeast(1)
        val fromIndex = (safePage - 1) * pageSize
        if (fromIndex >= items.size) return emptyList()
        return items.subList(fromIndex, minOf(fromIndex + pageSize, items.size))
    }

    private suspend fun searchCachedAppItems(query: String): List<AppItem> {
        if (cachedRepoDao == null) return emptyList()
        return try {
            cachedRepoDao.searchCachedRepos(query).map { it.toAppItem() }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private val screenshotFolders = listOf(
        "screenshots", "screenshot", "images", "image", "assets",
        "art", "media", "pics", "pictures", "img"
    )

    private val imageExtensions = listOf(".png", ".jpg", ".jpeg", ".gif", ".webp")
    
    // Installable asset extensions (APK for Android)
    private val installableExtensions = listOf(".apk", ".aab")

    /**
     * Check if a release has installable APK assets
     */
    private fun hasInstallableAsset(release: GitHubRelease?): Boolean {
        if (release == null) return false
        return release.assets.any { asset ->
            installableExtensions.any { ext ->
                asset.name.lowercase().endsWith(ext)
            }
        }
    }

    /**
     * Check if repo has APK in latest release
     */
    private suspend fun repoHasApk(owner: String, repoName: String): Boolean {
        val fullName = "$owner/$repoName"
        val cacheKey = fullName.lowercase()
        
        // Check in-memory cache first
        apkReposCache[cacheKey]?.let { return it }

        // Check releaseCache next
        val cachedRelease = releaseCache[cacheKey]?.second
        if (cachedRelease != null) {
            val hasApk = hasInstallableAsset(cachedRelease)
            apkReposCache[cacheKey] = hasApk
            return hasApk
        }

        // Check Room database
        val dbCached = cachedRepoDao?.getCachedRepoByFullName(fullName)?.toAppItem()?.latestRelease
        if (dbCached != null) {
            val hasApk = hasInstallableAsset(dbCached)
            apkReposCache[cacheKey] = hasApk
            releaseCache[cacheKey] = System.currentTimeMillis() to dbCached
            return hasApk
        }
        
        return try {
            val release = try {
                api.getLatestRelease(owner, repoName)
            } catch (e: HttpException) {
                if (e.code() == 404) {
                    api.getReleases(owner, repoName, perPage = 3).firstOrNull { !it.draft }
                } else {
                    null
                }
            }
            if (release != null) {
                val hasApk = hasInstallableAsset(release)
                apkReposCache[cacheKey] = hasApk
                if (hasApk) {
                    releaseCache[cacheKey] = System.currentTimeMillis() to release
                }
                hasApk
            } else {
                apkReposCache[cacheKey] = false
                false
            }
        } catch (e: Exception) {
            apkReposCache[cacheKey] = false
            false
        }
    }

    /**
     * Filter repos to only include those with APK releases
     */
    private suspend fun filterReposWithApk(repos: List<GitHubRepo>): List<AppItem> = coroutineScope {
        if (repos.isEmpty()) return@coroutineScope emptyList()
        val results = repos.map { repo ->
            async {
                try {
                    val hasApk = repoHasApk(repo.owner.login, repo.name)
                    if (hasApk) {
                        val release = releaseCache["${repo.owner.login}/${repo.name}".lowercase()]?.second
                        val tag = determineTag(repo, release)
                        AppItem(repo, release, tag, IconResolver.resolve(repo.owner.login, repo.name, repo.defaultBranch, repo.language))
                    } else {
                        null
                    }
                } catch (e: Exception) {
                    null
                }
            }
        }.awaitAll().filterNotNull()

        if (results.isNotEmpty()) {
            results
        } else {
            // Fall back to showing the repos as AppItems so the UI is NEVER empty when GitHub returns results
            repos.map { repo ->
                val tag = determineTag(repo, null)
                AppItem(repo, null, tag, IconResolver.resolve(repo.owner.login, repo.name, repo.defaultBranch, repo.language))
            }
        }
    }

    /**
     * Search result wrapper with metadata
     */
    data class SearchResult(
        val items: List<AppItem>,
        val totalCount: Int,
        val hasNextPage: Boolean,
        val query: String,
        val filters: SearchFilters
    )

    suspend fun searchApps(query: String, page: Int = 1): Result<List<AppItem>> = withContext(Dispatchers.IO) {
        if (shouldUseCatalog) {
            return@withContext try {
                val catalog = awesomeCatalog!!
                val trimmed = query.trim()
                if (GitHubUrlParser.isRepoReference(trimmed)) {
                    val info = GitHubUrlParser.parseOwnerRepo(trimmed)
                    val catalogHit = info?.let { catalog.findOrFetchByFullName("${it.owner}/${it.name}") }
                    if (catalogHit != null) {
                        cacheCatalogItems(listOf(catalogHit))
                        return@withContext Result.success(if (page <= 1) listOf(catalogHit) else emptyList())
                    }
                    return@withContext getAppByUrl(trimmed).map { if (page <= 1) listOf(it) else emptyList() }
                }
                val matched = catalog.searchAndFilter(trimmed)
                if (page == 1 && matched.isNotEmpty()) {
                    cacheCatalogItems(matched.take(CATALOG_PAGE_SIZE))
                }
                if (shouldFallbackToGitHubSearch(trimmed, matched)) {
                    val liveResult = searchAppsFromGitHub(trimmed, page)
                    if (liveResult.isSuccess) {
                        val merged = mergeCatalogAndLiveItems(
                            if (page == 1) matched else emptyList(),
                            liveResult.getOrThrow()
                        )
                        return@withContext Result.success(merged)
                    }
                    if (matched.isNotEmpty()) {
                        return@withContext Result.success(paginateCatalog(matched, page))
                    }
                    return@withContext liveResult
                }
                Result.success(paginateCatalog(matched, page))
            } catch (e: Exception) {
                val cached = searchCachedAppItems(query)
                if (cached.isNotEmpty()) Result.success(cached) else Result.failure(e)
            }
        }

        searchAppsFromGitHub(query, page)
    }

    private suspend fun searchAppsFromGitHub(query: String, page: Int): Result<List<AppItem>> {
        return try {
            val primaryQuery = "$query in:name,description topic:android"
            val primaryResponse = api.searchRepositories(query = primaryQuery, sort = "stars", perPage = 40, page = page)

            val seenIds = LinkedHashSet<Long>()
            val mergedRepos = mutableListOf<GitHubRepo>()
            for (repo in primaryResponse.items) {
                if (seenIds.add(repo.id)) mergedRepos.add(repo)
            }

            // Broaden automatically on page 1 if topic:android returns too few results
            if (query.isNotBlank() && page == 1 && mergedRepos.size < 5) {
                val broadQuery = "$query in:name,description,readme"
                val broadResponse = api.searchRepositories(query = broadQuery, sort = "stars", perPage = 40, page = page)
                for (repo in broadResponse.items) {
                    if (seenIds.add(repo.id)) mergedRepos.add(repo)
                }
            }

            // Enrich & rank with Android/APK priority while keeping non-APK matches visible below
            val appItems = enrichAndBuildSearchItems(mergedRepos, requireApkOnly = false, query = query)
            val rankedItems = rankByRelevance(appItems, query)

            if (rankedItems.isNotEmpty()) {
                repoDao.insertRepos(mergedRepos)
                cacheAppItems(rankedItems)
            }

            Result.success(rankedItems)
        } catch (e: Exception) {
            val cached = searchCachedAppItems(query)
            if (cached.isNotEmpty()) {
                Result.success(cached)
            } else if (e is HttpException) {
                handleHttpException(e)
            } else {
                Result.failure(e)
            }
        }
    }

    private fun shouldFallbackToGitHubSearch(trimmedQuery: String, catalogMatched: List<AppItem>): Boolean {
        if (trimmedQuery.isBlank() || trimmedQuery.equals("android app", ignoreCase = true)) {
            return false
        }
        return catalogMatched.none { item ->
            item.repo.name.contains(trimmedQuery, ignoreCase = true) ||
                item.repo.fullName.contains(trimmedQuery, ignoreCase = true)
        }
    }

    private fun mergeCatalogAndLiveItems(catalogItems: List<AppItem>, liveItems: List<AppItem>): List<AppItem> {
        if (catalogItems.isEmpty()) return liveItems
        val seenIds = catalogItems.mapTo(HashSet()) { it.repo.id }
        return catalogItems + liveItems.filter { it.repo.id !in seenIds }
    }

    /**
     * Advanced search with Android-first cascading fallback:
     * 1. When [SearchFilters.androidOnly] is true, searches `topic:android` first.
     * 2. If page 1 yields < 5 results (or [SearchFilters.androidOnly] is false), executes a broader
     *    query without `topic:android` and including README matches (`in:name,description,readme`).
     * 3. If both still yield 0 results for a plain keyword query on page 1, runs a bare-term rescue query.
     * Results always prioritize Android apps and APK releases at the top while keeping other matches below.
     */
    suspend fun advancedSearchApps(
        query: String,
        filters: SearchFilters = SearchFilters.DEFAULT,
        page: Int = 1
    ): Result<SearchResult> = withContext(Dispatchers.IO) {
        if (shouldUseCatalog) {
            return@withContext try {
                val catalog = awesomeCatalog!!
                val trimmed = query.trim()
                if (GitHubUrlParser.isRepoReference(trimmed)) {
                    val info = GitHubUrlParser.parseOwnerRepo(trimmed)
                    val catalogHit = info?.let { catalog.findOrFetchByFullName("${it.owner}/${it.name}") }
                    if (catalogHit != null) {
                        cacheCatalogItems(listOf(catalogHit))
                        return@withContext Result.success(
                            SearchResult(
                                items = if (page <= 1) listOf(catalogHit) else emptyList(),
                                totalCount = 1,
                                hasNextPage = false,
                                query = query,
                                filters = filters
                            )
                        )
                    }
                    val urlApp = getAppByUrl(trimmed).getOrNull()
                    if (urlApp != null) {
                        return@withContext Result.success(
                            SearchResult(
                                items = if (page <= 1) listOf(urlApp) else emptyList(),
                                totalCount = 1,
                                hasNextPage = false,
                                query = query,
                                filters = filters
                            )
                        )
                    }
                }

                val matched = catalog.searchAndFilter(trimmed, filters)
                val paged = paginateCatalog(matched, page)
                if (page == 1 && paged.isNotEmpty()) {
                    cacheCatalogItems(paged)
                }
                if (shouldFallbackToGitHubSearch(trimmed, matched)) {
                    val liveResult = advancedSearchFromGitHub(query, filters, page)
                    if (liveResult.isSuccess) {
                        val live = liveResult.getOrThrow()
                        val merged = mergeCatalogAndLiveItems(
                            if (page == 1) paged else emptyList(),
                            live.items
                        )
                        return@withContext Result.success(
                            live.copy(
                                items = merged,
                                totalCount = maxOf(live.totalCount, merged.size),
                                query = query,
                                filters = filters
                            )
                        )
                    }
                    if (matched.isNotEmpty()) {
                        val hasNext = page.coerceAtLeast(1) * CATALOG_PAGE_SIZE < matched.size
                        return@withContext Result.success(
                            SearchResult(
                                items = paged,
                                totalCount = matched.size,
                                hasNextPage = hasNext,
                                query = query,
                                filters = filters
                            )
                        )
                    }
                    return@withContext liveResult
                }
                val hasNext = page.coerceAtLeast(1) * CATALOG_PAGE_SIZE < matched.size
                Result.success(
                    SearchResult(
                        items = paged,
                        totalCount = matched.size,
                        hasNextPage = hasNext,
                        query = query,
                        filters = filters
                    )
                )
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

        advancedSearchFromGitHub(query, filters, page)
    }

    private suspend fun advancedSearchFromGitHub(
        query: String,
        filters: SearchFilters,
        page: Int
    ): Result<SearchResult> {
        return try {
            val sortBy = when (filters.sortBy) {
                SortOption.BEST_MATCH -> if (query.isNotBlank()) null else "stars"
                else -> filters.sortBy.apiValue.ifEmpty { null }
            }
            val order = "desc"

            val seenIds = LinkedHashSet<Long>()
            val mergedRepos = mutableListOf<GitHubRepo>()
            var totalCount = 0
            var hasNextPage = false

            if (filters.androidOnly) {
                val primaryResponse = api.searchRepositories(
                    query = filters.buildQuery(query),
                    sort = sortBy,
                    order = order,
                    perPage = 40,
                    page = page
                )
                totalCount = primaryResponse.totalCount
                hasNextPage = primaryResponse.items.size >= 40
                for (repo in primaryResponse.items) {
                    if (seenIds.add(repo.id)) mergedRepos.add(repo)
                }
            }

            // Stage 2: Broader search without topic:android (with README search)
            val shouldRunBroadSearch = !filters.androidOnly ||
                (query.isNotBlank() && page == 1 && mergedRepos.size < 5)

            if (shouldRunBroadSearch) {
                val broadQuery = filters.buildBroadQuery(
                    userQuery = query,
                    includeReadme = if (filters.androidOnly) true else filters.searchInReadme
                )
                val broadResponse = api.searchRepositories(
                    query = broadQuery,
                    sort = sortBy,
                    order = order,
                    perPage = 40,
                    page = page
                )
                for (repo in broadResponse.items) {
                    if (seenIds.add(repo.id)) mergedRepos.add(repo)
                }
                if (!filters.androidOnly) {
                    totalCount = broadResponse.totalCount
                    hasNextPage = broadResponse.items.size >= 40
                } else {
                    totalCount = maxOf(totalCount, broadResponse.totalCount, mergedRepos.size)
                    hasNextPage = hasNextPage || broadResponse.items.size >= 40
                }
            }

            // Stage 3: Bare-term rescue query if qualifiers returned 0 results for plain text
            val trimmed = query.trim()
            if (mergedRepos.isEmpty() && page == 1 && trimmed.isNotBlank() && !trimmed.contains(':')) {
                val bareQuery = filters.buildBareFallbackQuery(trimmed)
                val bareResponse = api.searchRepositories(
                    query = bareQuery,
                    sort = sortBy,
                    order = order,
                    perPage = 40,
                    page = 1
                )
                for (repo in bareResponse.items) {
                    if (seenIds.add(repo.id)) mergedRepos.add(repo)
                }
                totalCount = maxOf(totalCount, bareResponse.totalCount, mergedRepos.size)
                hasNextPage = hasNextPage || bareResponse.items.size >= 40
            }

            if (mergedRepos.isNotEmpty()) {
                repoDao.insertRepos(mergedRepos)
            }

            val requireApkOnly = filters.hasReleases || filters.hasApk
            val appItems = enrichAndBuildSearchItems(
                repos = mergedRepos,
                requireApkOnly = requireApkOnly,
                query = query
            )

            // Apply Play Store-like relevance scoring (Android & APK prioritized, others below)
            val rankedItems = rankByRelevance(appItems, query)
            cacheAppItems(rankedItems)

            Result.success(
                SearchResult(
                    items = rankedItems,
                    totalCount = totalCount,
                    hasNextPage = hasNextPage,
                    query = query,
                    filters = filters
                )
            )
        } catch (e: HttpException) {
            handleHttpException(e)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Build AppItems for search results, resolving cached releases and inspecting top uncached candidates
     * concurrently so APK-ready apps rank above source-only repos without exhausting API rate limits.
     */
    private suspend fun enrichAndBuildSearchItems(
        repos: List<GitHubRepo>,
        requireApkOnly: Boolean,
        query: String
    ): List<AppItem> = coroutineScope {
        if (repos.isEmpty()) return@coroutineScope emptyList()

        if (requireApkOnly) {
            return@coroutineScope filterReposWithApk(repos)
        }

        // Probe release APK info for already-cached repos + up to top 8 name/Android candidates
        val queryLower = query.trim().lowercase()
        val candidateIds = repos
            .sortedByDescending { repo ->
                var hint = 0
                val nameLower = repo.name.lowercase()
                if (queryLower.isNotBlank() && nameLower.contains(queryLower)) hint += 50
                if (hasAndroidEcosystemSignal(repo)) hint += 25
                hint
            }
            .take(8)
            .map { it.id }
            .toSet()

        repos.map { repo ->
            async {
                val cacheKey = "${repo.owner.login}/${repo.name}".lowercase()
                val release = releaseCache[cacheKey]?.second ?: if (repo.id in candidateIds) {
                    try {
                        repoHasApk(repo.owner.login, repo.name)
                        releaseCache[cacheKey]?.second
                    } catch (_: Exception) {
                        null
                    }
                } else {
                    null
                }
                val tag = determineTag(repo, release)
                AppItem(
                    repo = repo,
                    latestRelease = release,
                    tag = tag,
                    iconUrls = IconResolver.resolve(repo.owner.login, repo.name, repo.defaultBranch, repo.language)
                )
            }
        }.awaitAll()
    }

    /**
     * Fetch a single app by its GitHub URL or "owner/repo" shorthand reference.
     */
    suspend fun getAppByUrl(url: String): Result<AppItem> = withContext(Dispatchers.IO) {
        try {
            val repoInfo = GitHubUrlParser.parseOwnerRepo(url)
                ?: return@withContext Result.failure(Exception("Invalid GitHub URL"))

            val repoResult = getRepoDetails(repoInfo.owner, repoInfo.name)
            val repo = repoResult.getOrThrow()

            val releaseResult = getLatestRelease(repo.owner.login, repo.name)
            val release = releaseResult.getOrNull()

            val tag = determineTag(repo, release)
            Result.success(AppItem(repo, release, tag, IconResolver.resolve(repo.owner.login, repo.name, repo.defaultBranch, repo.language)))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun hasAndroidEcosystemSignal(repo: GitHubRepo): Boolean {
        val topics = repo.topics.orEmpty().map { it.lowercase() }
        if (topics.any {
                it.contains("android") ||
                    it == "apk" ||
                    it.contains("jetpack-compose") ||
                    it == "kmp" ||
                    it == "kotlin-multiplatform" ||
                    it == "flutter"
            }
        ) {
            return true
        }
        val lang = repo.language?.lowercase()
        if (lang == "kotlin" || lang == "java" || lang == "dart") {
            return true
        }
        val desc = repo.description?.lowercase().orEmpty()
        return desc.contains("android") || desc.contains("apk")
    }

    /**
     * Rank search results by relevance score (Play Store-like algorithm),
     * prioritizing exact/partial name matches, installable APK releases, and Android ecosystem repos
     * while preserving non-APK / non-tagged repos below.
     */
    private fun rankByRelevance(items: List<AppItem>, query: String): List<AppItem> {
        if (query.isBlank()) return items

        val queryLower = query.lowercase().trim()
        val queryWords = queryLower.split(" ").filter { it.isNotBlank() }

        return items.sortedByDescending { item ->
            var score = 0.0
            val repo = item.repo
            val nameLower = repo.name.lowercase()
            val fullNameLower = repo.fullName.lowercase()
            val descLower = repo.description?.lowercase() ?: ""

            // Name & fullName relevance
            if (nameLower == queryLower || fullNameLower == queryLower) {
                score += 140
            } else if (nameLower.startsWith(queryLower)) {
                score += 70
            } else if (nameLower.contains(queryLower)) {
                score += 35
            } else if (queryWords.all { word -> nameLower.contains(word) }) {
                score += 25
            }

            // Description relevance
            if (descLower.contains(queryLower)) {
                score += 15
            } else if (queryWords.all { word -> descLower.contains(word) }) {
                score += 8
            }

            // Prioritize installable APK/AAB releases first, other releases next
            if (hasInstallableAsset(item.latestRelease)) {
                score += 50
            } else if (item.latestRelease != null) {
                score += 15
            }

            // Prioritize Android ecosystem repositories (topic / language / Android mention)
            if (hasAndroidEcosystemSignal(repo)) {
                score += 30
            }

            // Explicit android topic bonus
            repo.topics?.let { topics ->
                if (topics.any { it.lowercase().contains("android") }) {
                    score += 15
                }
            }

            // Star count bonus (logarithmic to prevent mega-repos from burying exact app matches)
            if (repo.stars > 0) {
                score += kotlin.math.log10(repo.stars.toDouble()) * 5
            }

            score
        }
    }

    /**
     * Get search suggestions based on partial query
     * Uses cached repos for quick suggestions
     */
    suspend fun getSearchSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        if (query.length < 2) return@withContext emptyList()
        if (shouldUseCatalog) {
            val catalogSuggestions = awesomeCatalog?.suggestNames(query).orEmpty()
            if (catalogSuggestions.isNotEmpty()) return@withContext catalogSuggestions
        }

        try {
            val cachedRepos = repoDao.searchRepos(query).first()
            cachedRepos.take(5).map { it.name }
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun getPopularAndroidApps(page: Int = 1): Result<List<AppItem>> = withContext(Dispatchers.IO) {
        if (shouldUseCatalog) {
            return@withContext try {
                val items = awesomeCatalog!!.fetchMostPopular()
                if (page == 1 && items.isNotEmpty()) {
                    cacheCatalogItems(items.take(CATALOG_PAGE_SIZE), "FEATURED")
                }
                Result.success(paginateCatalog(items, page))
            } catch (e: Exception) {
                val cached = getCachedAppItemsByCategory("FEATURED").ifEmpty { getAllCachedAppItems() }
                if (cached.isNotEmpty()) Result.success(cached) else Result.failure(e)
            }
        }

        try {
            val query = "android app topic:android stars:>100"
            val response = api.searchRepositories(query = query, sort = "stars", perPage = 40, page = page)

            lastFetchTime = System.currentTimeMillis()

            // Filter to only repos with APK releases
            val appItems = filterReposWithApk(response.items)

            if (appItems.isNotEmpty()) {
                if (page == 1) {
                    repoDao.clearAll()
                    repoDao.insertRepos(response.items)
                }
                cacheAppItems(appItems, "FEATURED")
            }

            Result.success(appItems)
        } catch (e: Exception) {
            val cached = getCachedAppItemsByCategory("FEATURED").ifEmpty { getAllCachedAppItems() }
            if (cached.isNotEmpty()) {
                Result.success(cached)
            } else if (e is HttpException) {
                handleHttpException(e)
            } else {
                Result.failure(e)
            }
        }
    }

    suspend fun getFeaturedApps(page: Int = 1): Result<List<AppItem>> = getPopularAndroidApps(page)

    suspend fun getTrendingApps(page: Int = 1): Result<List<AppItem>> = getAppsByCategory(AppCategory.TRENDING, page)

    suspend fun getRecentlyUpdatedApps(page: Int = 1): Result<List<AppItem>> = withContext(Dispatchers.IO) {
        if (shouldUseCatalog) {
            return@withContext try {
                val items = awesomeCatalog!!.fetchNewReleases()
                if (page == 1 && items.isNotEmpty()) {
                    cacheCatalogItems(items.take(CATALOG_PAGE_SIZE), "RECENTLY_UPDATED")
                }
                Result.success(paginateCatalog(items, page))
            } catch (e: Exception) {
                val cached = getCachedAppItemsByCategory("RECENTLY_UPDATED").ifEmpty { getAllCachedAppItems() }
                if (cached.isNotEmpty()) Result.success(cached) else Result.failure(e)
            }
        }

        try {
            val query = "android app topic:android"
            val response = api.searchRepositories(query = query, sort = "updated", perPage = 30, page = page)
            val appItems = filterReposWithApk(response.items)
            if (appItems.isNotEmpty()) {
                cacheAppItems(appItems, "RECENTLY_UPDATED")
            }
            Result.success(appItems)
        } catch (e: Exception) {
            val cached = getCachedAppItemsByCategory("RECENTLY_UPDATED").ifEmpty { getAllCachedAppItems() }
            if (cached.isNotEmpty()) {
                Result.success(cached)
            } else if (e is HttpException) {
                handleHttpException(e)
            } else {
                Result.failure(e)
            }
        }
    }

    suspend fun getAppsByCategory(category: AppCategory, page: Int = 1): Result<List<AppItem>> {
        return withContext(Dispatchers.IO) {
            if (shouldUseCatalog) {
                return@withContext try {
                    val items = awesomeCatalog!!.fetchCategory(category)
                    val cacheTag = if (category == AppCategory.TRENDING) "TRENDING" else category.name
                    if (page == 1 && items.isNotEmpty()) {
                        cacheCatalogItems(items.take(CATALOG_PAGE_SIZE), cacheTag)
                    }
                    Result.success(paginateCatalog(items, page))
                } catch (e: Exception) {
                    val cacheTag = if (category == AppCategory.TRENDING) "TRENDING" else category.name
                    val cached = if (category == AppCategory.TRENDING) {
                        getCachedAppItemsByCategory("TRENDING").ifEmpty { getAllCachedAppItems() }
                    } else {
                        getCachedAppItemsByCategory(cacheTag)
                    }
                    if (cached.isNotEmpty()) Result.success(cached) else Result.failure(e)
                }
            }

            try {
                val allRepos = mutableListOf<GitHubRepo>()
                val seenIds = mutableSetOf<Long>()

                if (category == AppCategory.TRENDING) {
                    // For trending: use time-based filter for recently active popular Android apps
                    val thirtyDaysAgo = java.time.LocalDate.now().minusDays(30)
                    val dateFilter = "pushed:>${thirtyDaysAgo}"
                    
                    // Multiple queries to catch diverse trending Android apps
                    val queries = listOf(
                        "repo:libre-tube/libretube",
                        "topic:android $dateFilter stars:>500",
                        "topic:android-app $dateFilter stars:>100",
                        "android app $dateFilter stars:>200 language:Kotlin",
                        "android app $dateFilter stars:>200 language:Java"
                    )
                    
                    for (query in queries) {
                        try {
                            val response = api.searchRepositories(
                                query = query, 
                                sort = "stars", 
                                perPage = 30, 
                                page = page
                            )
                            for (repo in response.items) {
                                if (seenIds.add(repo.id)) {
                                    allRepos.add(repo)
                                }
                            }
                        } catch (e: Exception) {
                            // Continue with next query if one fails
                        }
                        if (allRepos.size >= 30) break
                    }

                    if (allRepos.isEmpty()) {
                        val cached = getCachedAppItemsByCategory("TRENDING").ifEmpty { getAllCachedAppItems() }
                        if (cached.isNotEmpty()) {
                            return@withContext Result.success(cached)
                        }
                        return@withContext Result.success(emptyList())
                    }

                    // Filter to only repos with APK releases
                    val appItems = filterReposWithApk(allRepos)

                    if (appItems.isNotEmpty()) {
                        repoDao.insertRepos(allRepos)
                        cacheAppItems(appItems, "TRENDING")
                    }

                    Result.success(appItems.sortedByDescending { it.repo.stars })
                } else {
                    var lastException: Exception? = null
                    // For other categories: try each query and merge results
                    for (query in category.queries) {
                        try {
                            val searchQuery = if (query.contains("stars:")) query else "$query stars:>20"
                            val response = api.searchRepositories(searchQuery, sort = "stars", perPage = 30, page = page)
                            for (repo in response.items) {
                                if (seenIds.add(repo.id)) {
                                    allRepos.add(repo)
                                }
                            }
                        } catch (e: Exception) {
                            lastException = e
                        }
                        if (allRepos.size >= 30) break
                    }

                    if (allRepos.isEmpty()) {
                        val cached = getCachedAppItemsByCategory(category.name)
                        if (cached.isNotEmpty()) {
                            return@withContext Result.success(cached)
                        }
                        if (lastException != null) {
                            return@withContext if (lastException is HttpException) {
                                handleHttpException(lastException)
                            } else {
                                Result.failure(lastException)
                            }
                        }
                        return@withContext Result.success(emptyList())
                    }

                    // Filter to only repos with APK releases
                    val appItems = filterReposWithApk(allRepos)

                    if (appItems.isNotEmpty()) {
                        repoDao.insertRepos(allRepos)
                        cacheAppItems(appItems, category.name)
                    }
                    
                    Result.success(appItems.sortedByDescending { it.repo.stars })
                }
            } catch (e: Exception) {
                val cached = if (category == AppCategory.TRENDING) {
                    getCachedAppItemsByCategory("TRENDING").ifEmpty { getAllCachedAppItems() }
                } else {
                    getCachedAppItemsByCategory(category.name)
                }
                if (cached.isNotEmpty()) {
                    Result.success(cached)
                } else if (e is HttpException) {
                    handleHttpException(e)
                } else {
                    Result.failure(e)
                }
            }
        }
    }

    suspend fun getRepoDetails(
        owner: String,
        repoName: String,
        forceRefresh: Boolean = false
    ): Result<GitHubRepo> = withContext(Dispatchers.IO) {
        try {
            if (!forceRefresh) {
            val cached = repoDao.getRepoByFullName("$owner/$repoName")
            if (cached != null) {
                // Return cached, but also try to update in background
                return@withContext Result.success(cached)
            }
            if (shouldUseCatalog) {
                val catalogHit = awesomeCatalog?.findCachedByFullName("$owner/$repoName")
                if (catalogHit != null) {
                    cacheCatalogItems(listOf(catalogHit))
                    return@withContext Result.success(catalogHit.repo)
                }
            }
            }

            val cacheControl = if (forceRefresh) "no-cache" else null
            val repo = api.getRepository(owner, repoName, cacheControl = cacheControl)
            repoDao.insertRepo(repo)
            Result.success(repo)
        } catch (e: HttpException) {
            val cached = repoDao.getRepoByFullName("$owner/$repoName")
            if (cached != null) {
                Result.success(cached)
            } else {
                handleHttpException(e)
            }
        } catch (e: Exception) {
            val cached = repoDao.getRepoByFullName("$owner/$repoName")
            if (cached != null) {
                Result.success(cached)
            } else {
                Result.failure(e)
            }
        }
    }

    suspend fun getRepositoryDetails(
        owner: String,
        repoName: String,
        forceRefresh: Boolean = false
    ): Result<GitHubRepo> = getRepoDetails(owner, repoName, forceRefresh)

    suspend fun getReleases(owner: String, repoName: String): Result<List<GitHubRelease>> = withContext(Dispatchers.IO) {
        try {
            val releases = api.getReleases(owner, repoName, perPage = 5)
            Result.success(releases)
        } catch (e: HttpException) {
            handleHttpException(e)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Total number of APK/asset downloads across ALL releases (all versions) of a repo.
     * Walks every page of the releases API and sums each release asset's download count.
     */
    suspend fun getTotalDownloads(owner: String, repoName: String): Result<Long> = withContext(Dispatchers.IO) {
        try {
            val cacheKey = "$owner/$repoName"
            totalDownloadsCache[cacheKey]?.let {
                return@withContext Result.success(it)
            }

            var total = 0L
            var page = 1
            val perPage = 100
            // Safety cap: 20 pages = up to 2000 releases, plenty for any real repo.
            while (page <= 20) {
                val releases = api.getReleases(owner, repoName, perPage = perPage, page = page)
                if (releases.isEmpty()) break
                total += releases.sumOf { release ->
                    release.assets.sumOf { it.downloadCount.coerceAtLeast(0).toLong() }
                }
                if (releases.size < perPage) break
                page++
            }

            totalDownloadsCache[cacheKey] = total
            Result.success(total)
        } catch (e: HttpException) {
            handleHttpException(e)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getCachedRelease(owner: String, repoName: String): GitHubRelease? = withContext(Dispatchers.IO) {
        val cacheKey = "$owner/$repoName".lowercase()
        releaseCache[cacheKey]?.second
            ?: cachedRepoDao?.getCachedRepoByFullName("$owner/$repoName")?.toAppItem()?.latestRelease
    }

    suspend fun getLatestRelease(
        owner: String,
        repoName: String,
        forceRefresh: Boolean = false
    ): Result<GitHubRelease> = withContext(Dispatchers.IO) {
        val fullName = "$owner/$repoName"
        val cacheKey = fullName.lowercase()
        try {
            // When not forcing refresh, prioritize memory and local Room database
            if (!forceRefresh) {
                val cached = releaseCache[cacheKey]
                if (cached != null && (System.currentTimeMillis() - cached.first) < releaseCacheTtlMs) {
                    return@withContext Result.success(cached.second)
                }
                // Older copies are only used as a fallback when the network request fails.
                val stored = cachedRepoDao?.getCachedRepoByFullName(fullName)
                val dbCached = stored?.toAppItem()?.latestRelease
                val isDbCacheFresh = stored != null &&
                    (System.currentTimeMillis() - stored.lastUpdatedEpochMs) < dbReleaseCacheTtlMs
                if (dbCached != null && isDbCacheFresh) {
                    releaseCache[cacheKey] = System.currentTimeMillis() to dbCached
                    return@withContext Result.success(dbCached)
                }
                // The catalog can be behind an expired Room copy, so ask GitHub when there is one.
                if (dbCached == null && shouldUseCatalog) {
                    val catalogRelease = awesomeCatalog?.findCachedByFullName(cacheKey)?.latestRelease
                    if (catalogRelease != null) {
                        releaseCache[cacheKey] = System.currentTimeMillis() to catalogRelease
                        return@withContext Result.success(catalogRelease)
                    }
                }
                // Remembered as having no release -- avoid re-hitting the network within TTL.
                val noReleaseTime = noReleaseRepos[cacheKey]
                if (noReleaseTime != null && (System.currentTimeMillis() - noReleaseTime) < releaseCacheTtlMs) {
                    return@withContext Result.failure(NoSuchElementException("No release found for $cacheKey"))
                }
            }

            val cacheControl = if (forceRefresh) "no-cache" else null
            val rawRelease = try {
                api.getLatestRelease(owner, repoName, cacheControl = cacheControl)
            } catch (e: HttpException) {
                if (e.code() == 404) {
                    // Fall back to getReleases: handles repos with only pre-releases
                    val releases = api.getReleases(owner, repoName, cacheControl = cacheControl, perPage = 5)
                    releases.firstOrNull { !it.draft } ?: throw e
                } else {
                    throw e
                }
            }

            val release = attachCatalogSecurity(cacheKey, rawRelease)

            releaseCache[cacheKey] = System.currentTimeMillis() to release
            noReleaseRepos.remove(cacheKey)

            // Update cachedRepoDao if present so Room stays synchronized
            cachedRepoDao?.getCachedRepoByFullName(fullName)?.let { existing ->
                val updated = existing.copy(
                    latestReleaseTag = release.tagName,
                    latestReleaseName = release.name,
                    latestReleaseBody = release.body,
                    latestReleasePublishedAt = release.publishedAt,
                    apkAssetSummaryJson = com.google.gson.Gson().toJson(release.assets),
                    lastUpdatedEpochMs = System.currentTimeMillis()
                )
                cachedRepoDao.upsertRepo(updated)
            }

            Result.success(release)
        } catch (e: Exception) {
            // If network request failed (e.g. 403 rate limit, offline, timeout),
            // gracefully fall back to cached release from memory, Room, or awesome-repostore catalog
            // picking whichever known release has the newest version tag.
            val memCached = releaseCache[cacheKey]?.second
            val dbCached = cachedRepoDao?.getCachedRepoByFullName(fullName)?.toAppItem()?.latestRelease
            val catalogRelease = if (shouldUseCatalog) {
                runCatching { awesomeCatalog?.findOrFetchByFullName(cacheKey)?.latestRelease }.getOrNull()
            } else {
                null
            }

            var bestFallback = memCached
            for (candidate in listOfNotNull(dbCached, catalogRelease)) {
                if (bestFallback == null || VersionComparator.isNewerVersion(bestFallback.tagName, candidate.tagName)) {
                    bestFallback = candidate
                }
            }
            if (bestFallback != null) {
                releaseCache[cacheKey] = System.currentTimeMillis() to bestFallback
                return@withContext Result.success(bestFallback)
            }

            if (e is HttpException) {
                if (e.code() == 404) {
                    noReleaseRepos[cacheKey] = System.currentTimeMillis()
                }
                handleHttpException(e)
            } else {
                Result.failure(e)
            }
        }
    }

    private fun attachCatalogSecurity(cacheKey: String, release: GitHubRelease): GitHubRelease {
        val catalogRelease = awesomeCatalog?.findCachedByFullName(cacheKey)?.latestRelease ?: return release
        if (!catalogRelease.tagName.equals(release.tagName, ignoreCase = true)) return release
        val catalogAsset = catalogRelease.assets.firstOrNull { it.apkSecurity != null } ?: return release
        val catalogSecurity = catalogAsset.apkSecurity ?: return release

        val updatedAssets = release.assets.map { asset ->
            val matches = asset.name.equals(catalogAsset.name, ignoreCase = true) || release.assets.size == 1
            if (matches && asset.apkSecurity == null) {
                val digest = asset.digest ?: catalogAsset.digest
                asset.copy(digest = digest, apkSecurity = catalogSecurity)
            } else {
                asset
            }
        }
        return release.copy(assets = updatedAssets)
    }

    suspend fun getReadme(owner: String, repoName: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val response = api.getReadme(owner, repoName)
            val decoded = if (response.encoding.equals("base64", ignoreCase = true)) {
                val cleaned = response.content.replace(Regex("\\s"), "")
                String(android.util.Base64.decode(cleaned, android.util.Base64.DEFAULT), Charsets.UTF_8)
            } else {
                response.content
            }
            Result.success(decoded)
        } catch (e: HttpException) {
            handleHttpException(e)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getDeveloperRepos(username: String, page: Int = 1): Result<List<AppItem>> = withContext(Dispatchers.IO) {
        try {
            // Check cache
            val currentTime = System.currentTimeMillis()
            val cacheKey = "$username-$page"
            developerReposCache[cacheKey]?.let { (timestamp, apps) ->
                if (currentTime - timestamp < developerCacheValidityMs) {
                    return@withContext Result.success(apps)
                }
            }

            val repos = api.getUserRepos(username, sort = "updated", perPage = 20, page = page)

            val appItems = repos.map { repo ->
                val tag = determineTag(repo, null)
                AppItem(repo, null, tag, IconResolver.resolve(repo.owner.login, repo.name, repo.defaultBranch, repo.language))
            }

            // Cache the result
            developerReposCache[cacheKey] = currentTime to appItems

            repoDao.insertRepos(repos)
            Result.success(appItems)
        } catch (e: HttpException) {
            handleHttpException(e)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getUser(username: String): Result<GitHubUser> = withContext(Dispatchers.IO) {
        try {
            val currentTime = System.currentTimeMillis()
            userCache[username]?.let { (timestamp, user) ->
                if (currentTime - timestamp < developerCacheValidityMs) {
                    return@withContext Result.success(user)
                }
            }

            val user = api.getUser(username)
            userCache[username] = currentTime to user
            Result.success(user)
        } catch (e: HttpException) {
            val cached = userCache[username]?.second
            if (cached != null) {
                Result.success(cached)
            } else {
                handleHttpException(e)
            }
        } catch (e: Exception) {
            val cached = userCache[username]?.second
            if (cached != null) {
                Result.success(cached)
            } else {
                Result.failure(e)
            }
        }
    }

    suspend fun getContributors(owner: String, repo: String): Result<List<GitHubUser>> = withContext(Dispatchers.IO) {
        val cacheKey = "$owner/$repo"
        try {
            val currentTime = System.currentTimeMillis()
            contributorsCache[cacheKey]?.let { (timestamp, contributors) ->
                if (currentTime - timestamp < developerCacheValidityMs) {
                    return@withContext Result.success(contributors)
                }
            }

            val contributors = api.getContributors(owner, repo)
            contributorsCache[cacheKey] = currentTime to contributors
            Result.success(contributors)
        } catch (e: HttpException) {
            val cached = contributorsCache[cacheKey]?.second
            if (cached != null) {
                Result.success(cached)
            } else {
                handleHttpException(e)
            }
        } catch (e: Exception) {
            val cached = contributorsCache[cacheKey]?.second
            if (cached != null) {
                Result.success(cached)
            } else {
                Result.failure(e)
            }
        }
    }

    /**
     * Fetch screenshots - simplified to reduce API calls
     */
    suspend fun getScreenshots(owner: String, repoName: String, defaultBranch: String?): Result<List<String>> = withContext(Dispatchers.IO) {
        val cacheKey = "$owner/$repoName"

        screenshotCache[cacheKey]?.let {
            return@withContext Result.success(it)
        }

        try {
            val screenshots = mutableListOf<String>()
            val branch = defaultBranch ?: "main"

            // Only check README for images to minimize API calls
            val readmeImages = getImagesFromReadme(owner, repoName, branch)
            screenshots.addAll(readmeImages)

            // Only if no images found in README, try one folder
            if (screenshots.isEmpty()) {
                try {
                    val rootContents = api.getRootContents(owner, repoName, ref = branch)
                    val screenshotFolder = rootContents.find { content ->
                        content.type == "dir" && screenshotFolders.any { folder ->
                            content.name.equals(folder, ignoreCase = true)
                        }
                    }

                    screenshotFolder?.let { folder ->
                        val images = getImagesFromFolder(owner, repoName, folder.path, branch)
                        screenshots.addAll(images)
                    }
                } catch (e: Exception) {
                    // Ignore - just use README images
                }
            }

            val uniqueScreenshots = screenshots.distinct().take(8)
            screenshotCache[cacheKey] = uniqueScreenshots

            Result.success(uniqueScreenshots)
        } catch (e: Exception) {
            screenshotCache[cacheKey] = emptyList()
            Result.success(emptyList())
        }
    }

    private suspend fun getImagesFromFolder(owner: String, repoName: String, path: String, branch: String): List<String> {
        return try {
            val contents = api.getContents(owner, repoName, path = path, ref = branch)
            contents.filter { content ->
                content.type == "file" && imageExtensions.any { ext ->
                    content.name.lowercase().endsWith(ext)
                }
            }.mapNotNull { it.downloadUrl }.take(4)
        } catch (e: Exception) {
            emptyList()
        }
    }

    private suspend fun getImagesFromReadme(owner: String, repoName: String, branch: String): List<String> {
        return try {
            val readmeResult = getReadme(owner, repoName)
            val readme = readmeResult.getOrNull() ?: return emptyList()

            val imageRegex = Regex("""!\[.*?\]\((.*?)\)""")
            val htmlImgRegex = Regex("""<img[^>]+src=["']([^"']+)["']""", RegexOption.IGNORE_CASE)

            val markdownImages = imageRegex.findAll(readme).map { it.groupValues[1] }.toList()
            val htmlImages = htmlImgRegex.findAll(readme).map { it.groupValues[1] }.toList()

            (markdownImages + htmlImages)
                .filter { url ->
                    imageExtensions.any { ext -> url.lowercase().contains(ext) }
                }
                .map { url ->
                    if (url.startsWith("http")) {
                        url
                    } else {
                        "https://raw.githubusercontent.com/$owner/$repoName/$branch/${url.trimStart('/')}"
                    }
                }
                .take(5)
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun getCachedRepos(): Flow<List<GitHubRepo>> = repoDao.getAllRepos()

    fun searchCachedRepos(query: String): Flow<List<GitHubRepo>> = repoDao.searchRepos(query)

    private fun <T> handleHttpException(e: HttpException): Result<T> {
        val message = when (e.code()) {
            401 -> "GitHub session expired or unauthorized. Please sign in again."
            429 -> "Rate limit exceeded. Please wait a few minutes or add a GitHub token in settings."
            403 -> "API rate limit reached. Add a GitHub token to increase limit (60 → 5000 requests/hour)."
            404 -> "Not found"
            500, 502, 503 -> "GitHub server error. Please try again."
            else -> "Network error: ${e.message()}"
        }
        return Result.failure(Exception(message))
    }

    private fun determineTag(repo: GitHubRepo, release: GitHubRelease?): AppTag? {
        if (repo.archived) return AppTag.ARCHIVED

        val now = Instant.now()
        val createdAt = try {
            Instant.parse(repo.createdAt)
        } catch (e: Exception) {
            null
        }

        if (createdAt != null && ChronoUnit.DAYS.between(createdAt, now) <= 30) {
            return AppTag.NEW
        }

        if (release != null) {
            val publishedAt = try {
                Instant.parse(release.publishedAt)
            } catch (e: Exception) {
                null
            }
            if (publishedAt != null && ChronoUnit.DAYS.between(publishedAt, now) <= 7) {
                return AppTag.UPDATED
            }
        }

        return null
    }

    fun clearCache() {
        releaseCache.clear()
        noReleaseRepos.clear()
        screenshotCache.clear()
        developerReposCache.clear()
        apkReposCache.clear()
        awesomeCatalog?.clearCache()
        lastFetchTime = 0L
    }
}
