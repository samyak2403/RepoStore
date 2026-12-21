package com.samyak.repostore.data.repository

import com.google.gson.Gson
import com.samyak.gitcore.util.IconResolver
import com.samyak.repostore.data.model.AppCategory
import com.samyak.repostore.data.model.ApkSecurityInfo
import com.samyak.repostore.data.model.AppItem
import com.samyak.repostore.data.model.AppTag
import com.samyak.repostore.data.model.GitHubRelease
import com.samyak.repostore.data.model.GitHubRepo
import com.samyak.repostore.data.model.ReleaseAsset
import com.samyak.repostore.data.model.SearchFilters
import com.samyak.repostore.data.model.SortOption
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Fetches pre-indexed Android app catalogs from samyak2403/awesome-repostore raw JSON feeds.
 * Used as the default discovery backend when the user is not signed in to GitHub,
 * avoiding the unauthenticated 60 req/hr GitHub REST API rate limit.
 */
class AwesomeCatalogDataSource(
    baseUrl: String = DEFAULT_BASE_URL,
    private val client: OkHttpClient = defaultHttpClient(),
    private val gson: Gson = Gson()
) {
    private val normalizedBaseUrl = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
    private val feedCache = ConcurrentHashMap<String, Pair<Long, List<AppItem>>>()
    private val itemByFullName = ConcurrentHashMap<String, AppItem>()

    fun fetchMostPopular(): List<AppItem> = fetchFeed("most-popular.json")

    fun fetchTrending(): List<AppItem> = fetchFeed("trending.json")

    fun fetchNewReleases(): List<AppItem> = fetchFeed("new-releases.json")

    fun fetchAllApps(): List<AppItem> = fetchFeed("categories/all.json")

    fun fetchCategory(category: AppCategory): List<AppItem> {
        if (category == AppCategory.TRENDING) return fetchTrending()
        return fetchFeed("categories/${categorySlug(category)}.json")
    }

    fun findCachedByFullName(fullName: String): AppItem? {
        return itemByFullName[fullName.lowercase()]
    }

    fun findOrFetchByFullName(fullName: String): AppItem? {
        val key = fullName.lowercase()
        itemByFullName[key]?.let { return it }
        fetchAllApps()
        return itemByFullName[key]
    }

    fun searchAndFilter(
        query: String,
        filters: SearchFilters = SearchFilters.DEFAULT
    ): List<AppItem> {
        val all = fetchAllApps()
        val trimmedQuery = query.trim()
        val queryLower = trimmedQuery.lowercase()
        val words = queryLower.split(Regex("\\s+")).filter { it.isNotBlank() }

        val minStars = filters.minStars ?: 0
        val cutoffInstant = filters.updatedWithin?.toCutoffInstant()
        val requireApk = filters.hasReleases || filters.hasApk
        val languageFilter = filters.language?.takeIf { it.isNotBlank() }

        val matched = all.filter { item ->
            val repo = item.repo
            if (!filters.includeArchived && repo.archived) return@filter false
            if (minStars > 0 && repo.stars < minStars) return@filter false
            if (languageFilter != null && !repo.language.equals(languageFilter, ignoreCase = true)) {
                return@filter false
            }
            if (requireApk && item.latestRelease?.assets.isNullOrEmpty()) return@filter false
            if (cutoffInstant != null) {
                val updated = parseInstant(repo.updatedAt) ?: return@filter false
                if (updated.isBefore(cutoffInstant)) return@filter false
            }

            if (words.isEmpty() || queryLower == "android app") return@filter true

            val nameLower = repo.name.lowercase()
            val fullLower = repo.fullName.lowercase()
            val descLower = repo.description?.lowercase().orEmpty()
            val topicsLower = repo.topics.orEmpty().joinToString(" ") { it.lowercase() }

            if (fullLower.contains(queryLower) || nameLower.contains(queryLower) || descLower.contains(queryLower)) {
                return@filter true
            }
            words.all { w ->
                nameLower.contains(w) || fullLower.contains(w) || descLower.contains(w) || topicsLower.contains(w)
            }
        }

        return when (filters.sortBy) {
            SortOption.STARS -> matched.sortedByDescending { it.repo.stars }
            SortOption.FORKS -> matched.sortedByDescending { it.repo.forks }
            SortOption.UPDATED -> matched.sortedByDescending { it.repo.updatedAt }
            SortOption.HELP_WANTED_ISSUES,
            SortOption.BEST_MATCH -> rankByMatch(matched, queryLower, words)
        }
    }

    fun suggestNames(query: String, limit: Int = 5): List<String> {
        val q = query.trim().lowercase()
        if (q.length < 2) return emptyList()
        val source = feedCache["categories/all.json"]?.second ?: itemByFullName.values.toList()
        return source
            .asSequence()
            .map { it.repo.name }
            .distinct()
            .filter { it.lowercase().contains(q) }
            .take(limit)
            .toList()
    }

    fun clearCache() {
        feedCache.clear()
        itemByFullName.clear()
    }

    private fun fetchFeed(relativePath: String): List<AppItem> {
        val now = System.currentTimeMillis()
        feedCache[relativePath]?.let { (cachedAt, items) ->
            if ((now - cachedAt) < CACHE_TTL_MS) return items
        }

        val request = Request.Builder()
            .url("$normalizedBaseUrl$relativePath")
            .header("Accept", "application/json")
            .header("User-Agent", "RepoStore-Android")
            .build()

        val items = client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Catalog HTTP ${response.code} for $relativePath")
            }
            val body = response.body?.string()
                ?: throw IOException("Empty catalog response for $relativePath")
            val envelope = gson.fromJson(body, CatalogEnvelope::class.java)
                ?: throw IOException("Invalid catalog JSON for $relativePath")
            envelope.repositories.mapNotNull { it.toAppItemOrNull() }
        }

        feedCache[relativePath] = now to items
        items.forEach { item ->
            itemByFullName[item.repo.fullName.lowercase()] = item
        }
        return items
    }

    private fun rankByMatch(
        items: List<AppItem>,
        queryLower: String,
        words: List<String>
    ): List<AppItem> {
        if (queryLower.isBlank() || queryLower == "android app") return items
        return items.sortedByDescending { item ->
            val repo = item.repo
            val name = repo.name.lowercase()
            val full = repo.fullName.lowercase()
            val desc = repo.description?.lowercase().orEmpty()
            var score = 0.0
            when {
                name == queryLower || full == queryLower -> score += 140
                name.startsWith(queryLower) -> score += 70
                name.contains(queryLower) -> score += 35
                words.all { name.contains(it) } -> score += 25
            }
            if (desc.contains(queryLower)) score += 15
            if (!item.latestRelease?.assets.isNullOrEmpty()) score += 30
            if (repo.stars > 0) score += kotlin.math.log10(repo.stars.toDouble()) * 5
            score
        }
    }

    companion object {
        const val DEFAULT_BASE_URL =
            "https://raw.githubusercontent.com/samyak2403/awesome-repostore/main/catalog/"
        private const val CACHE_TTL_MS = 10 * 60 * 1000L

        internal fun categorySlug(category: AppCategory): String {
            return when (category) {
                AppCategory.UNIT_CONVERTOR -> "unit-converter"
                else -> category.name.lowercase().replace('_', '-')
            }
        }

        private fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }
}

private data class CatalogEnvelope(
    val category: String? = null,
    val platform: String? = null,
    val lastUpdated: String? = null,
    val totalCount: Int = 0,
    val repositories: List<CatalogRepo> = emptyList()
)

private data class CatalogRepo(
    val id: Long = 0L,
    val name: String? = null,
    val fullName: String? = null,
    val owner: CatalogOwner? = null,
    val description: String? = null,
    val defaultBranch: String? = "main",
    val htmlUrl: String? = null,
    val stargazersCount: Int = 0,
    val forksCount: Int = 0,
    val language: String? = null,
    val topics: List<String>? = null,
    val updatedAt: String? = null,
    val createdAt: String? = null,
    val downloadCount: Int = 0,
    val archived: Boolean = false,
    val androidApk: CatalogApk? = null,
    val apkSecurity: CatalogApkSecurity? = null,
    val latestReleaseDate: String? = null,
    val iconUrl: String? = null
) {
    fun toAppItemOrNull(): AppItem? {
        val safeName = name?.takeIf { it.isNotBlank() } ?: return null
        val ownerLogin = owner?.login?.takeIf { it.isNotBlank() }
            ?: fullName?.substringBefore('/')?.takeIf { it.isNotBlank() }
            ?: return null
        val safeFullName = fullName?.takeIf { it.isNotBlank() } ?: "$ownerLogin/$safeName"
        val safeHtmlUrl = htmlUrl?.takeIf { it.isNotBlank() } ?: "https://github.com/$safeFullName"
        val safeAvatar = owner?.avatarUrl ?: ""
        val safeUpdatedAt = updatedAt ?: latestReleaseDate ?: ""
        val safeCreatedAt = createdAt ?: safeUpdatedAt

        val repo = GitHubRepo(
            id = id,
            name = safeName,
            fullName = safeFullName,
            description = description,
            htmlUrl = safeHtmlUrl,
            stars = stargazersCount,
            forks = forksCount,
            language = language,
            updatedAt = safeUpdatedAt,
            createdAt = safeCreatedAt,
            archived = archived,
            owner = GitHubRepo.Owner(
                login = ownerLogin,
                avatarUrl = safeAvatar,
                htmlUrl = "https://github.com/$ownerLogin"
            ),
            topics = topics,
            defaultBranch = defaultBranch
        )

        val release = androidApk?.let { apk ->
            if (apk.apkUrl.isNullOrBlank() || apk.fileName.isNullOrBlank()) {
                null
            } else {
                val tag = apk.tag?.takeIf { it.isNotBlank() } ?: "latest"
                val published = apk.publishedAt ?: latestReleaseDate ?: safeUpdatedAt
                val securityInfo = apkSecurity?.toApkSecurityInfo()
                val formattedDigest = securityInfo?.sha256
                    ?.takeIf { it.isNotBlank() }
                    ?.let { if (it.startsWith("sha256:", ignoreCase = true)) it else "sha256:$it" }
                GitHubRelease(
                    id = id,
                    tagName = tag,
                    name = tag,
                    body = null,
                    htmlUrl = "$safeHtmlUrl/releases/tag/$tag",
                    publishedAt = published,
                    prerelease = false,
                    draft = false,
                    assets = listOf(
                        ReleaseAsset(
                            id = id,
                            name = apk.fileName,
                            size = apk.size,
                            downloadCount = downloadCount.coerceAtLeast(0),
                            downloadUrl = apk.apkUrl,
                            contentType = "application/vnd.android.package-archive",
                            digest = formattedDigest,
                            apkSecurity = securityInfo
                        )
                    )
                )
            }
        }

        val resolvedIcons = IconResolver.resolve(ownerLogin, safeName, defaultBranch, language)
        val iconUrls = if (!iconUrl.isNullOrBlank()) {
            (listOf(iconUrl) + resolvedIcons).distinct()
        } else {
            resolvedIcons
        }

        val tag = determineCatalogTag(repo, release)
        return AppItem(repo = repo, latestRelease = release, tag = tag, iconUrls = iconUrls)
    }
}

private data class CatalogOwner(
    val login: String? = null,
    val avatarUrl: String? = null
)

private data class CatalogApk(
    val tag: String? = null,
    val fileName: String? = null,
    val apkUrl: String? = null,
    val size: Long = 0L,
    val publishedAt: String? = null
)

private data class CatalogApkSecurity(
    val status: String? = null,
    val verified: Boolean? = null,
    val signed: Boolean? = null,
    val signatureSchemes: List<String>? = null,
    val sha256: String? = null,
    val adModules: List<String>? = null,
    val analyticsModules: List<String>? = null,
    val paymentModules: List<String>? = null,
    val trackerCount: Int = 0,
    val vtDetected: Int? = null,
    val vtPermalink: String? = null,
    val reason: String? = null,
    val checkedAt: String? = null
) {
    fun toApkSecurityInfo(): ApkSecurityInfo = ApkSecurityInfo(
        status = status,
        verified = verified,
        signed = signed,
        signatureSchemes = signatureSchemes.orEmpty(),
        sha256 = sha256,
        adModules = adModules.orEmpty(),
        analyticsModules = analyticsModules.orEmpty(),
        paymentModules = paymentModules.orEmpty(),
        trackerCount = trackerCount.coerceAtLeast(0),
        vtDetected = vtDetected,
        vtPermalink = vtPermalink,
        reason = reason,
        checkedAt = checkedAt
    )
}

private fun determineCatalogTag(repo: GitHubRepo, release: GitHubRelease?): AppTag? {
    if (repo.archived) return AppTag.ARCHIVED
    val now = Instant.now()
    val created = parseInstant(repo.createdAt)
    if (created != null && ChronoUnit.DAYS.between(created, now) <= 30) {
        return AppTag.NEW
    }
    val published = parseInstant(release?.publishedAt)
    if (published != null && ChronoUnit.DAYS.between(published, now) <= 7) {
        return AppTag.UPDATED
    }
    return null
}

private fun com.samyak.repostore.data.model.UpdatedWithin.toCutoffInstant(): Instant? {
    val days = when (this) {
        com.samyak.repostore.data.model.UpdatedWithin.ANY_TIME -> null
        com.samyak.repostore.data.model.UpdatedWithin.LAST_WEEK -> 7L
        com.samyak.repostore.data.model.UpdatedWithin.LAST_MONTH -> 30L
        com.samyak.repostore.data.model.UpdatedWithin.LAST_3_MONTHS -> 90L
        com.samyak.repostore.data.model.UpdatedWithin.LAST_YEAR -> 365L
    } ?: return null
    return Instant.now().minus(days, ChronoUnit.DAYS)
}

private fun parseInstant(raw: String?): Instant? {
    if (raw.isNullOrBlank()) return null
    return try {
        Instant.parse(raw)
    } catch (_: Exception) {
        null
    }
}
