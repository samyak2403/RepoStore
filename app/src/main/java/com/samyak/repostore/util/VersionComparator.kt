package com.samyak.repostore.util

/**
 * Utility for comparing version strings from GitHub releases with installed app versions.
 * Handles various version formats like "v1.2.3", "1.2.3", "2.0.0-beta", "1.0.0-rc1",
 * app-prefixed tags ("termux-v0.118.0", "app-1.2.3"), and version codes in parens ("1.2.0 (42)").
 */
object VersionComparator {

    // Packaging / architecture / build flavor suffixes that denote packaging variants,
    // NOT pre-releases. These are treated as equivalent to the base semantic version.
    private val FLAVOR_SUFFIXES = setOf(
        "release",
        "debug",
        "fdroid",
        "f-droid",
        "universal",
        "arm64-v8a",
        "armeabi-v7a",
        "armeabi",
        "x86",
        "x86_64",
        "apk"
    )

    private val SEMVER_REGEX = Regex("""(\d+(?:\.\d+)+)""")
    private val SINGLE_INT_REGEX = Regex("""\d+""")
    private val PRE_RELEASE_TOKEN_REGEX = Regex("""\d+|\D+""")

    // Suffixes that make a version older than the plain one: "beta2", "rc.1", "dev20260101", "b3",
    // or a bare number or letter ("-6", "g"). Anything else ("foss", "izzy", "r1086.2650830c")
    // only names the build.
    private val PRE_RELEASE_REGEX = Regex(
        "alpha|beta|preview|prerelease|nightly|snapshot|canary|milestone|unstable|experimental|testing|" +
            "(?<![a-z])(?:rc|pre|dev|develop|eap|test|internal|closed|demo|wip|poc|ci)(?![a-z])|" +
            "(?<![a-z0-9])[abm]\\d{0,3}(?![a-z0-9])|" +
            "^\\d+$|^[a-z](?![a-z0-9])"
    )

    /**
     * Check if the latest version is newer than the current installed version.
     * 
     * @param installedVersion The version string of the installed app (e.g., "1.2.3" or "1.2.3 (42)")
     * @param latestVersion The version string from GitHub release tag (e.g., "v1.2.4" or "app-v1.2.4")
     * @return true if latestVersion is newer than installedVersion
     */
    fun isNewerVersion(installedVersion: String, latestVersion: String): Boolean {
        val installedCore = normalizeVersion(installedVersion)
        val latestCore = normalizeVersion(latestVersion)
        
        if (installedCore.isEmpty() || latestCore.isEmpty()) {
            return false
        }
        
        // 1. Compare the numeric core (major.minor.patch...) using Long to tolerate
        //    large build numbers that would overflow Int.
        val installedParts = installedCore.split(".")
        val latestParts = latestCore.split(".")
        val maxLength = maxOf(installedParts.size, latestParts.size)
        
        for (i in 0 until maxLength) {
            val installedPart = installedParts.getOrNull(i)?.toLongOrNull() ?: 0L
            val latestPart = latestParts.getOrNull(i)?.toLongOrNull() ?: 0L
            
            when {
                latestPart > installedPart -> return true
                latestPart < installedPart -> return false
            }
        }
        
        // 2. Numeric cores are equal -- fall back to pre-release ordering.
        //    A stable release (no pre-release tag) outranks any pre-release of the
        //    same core (e.g. 1.0.0 is newer than 1.0.0-rc1), but not a named build
        //    of itself (e.g. 1.0.0-foss).
        val installedPre = extractPreRelease(installedVersion)
        val latestPre = extractPreRelease(latestVersion)
        
        return when {
            installedPre.isEmpty() && latestPre.isEmpty() -> false // truly equal
            installedPre.isNotEmpty() && latestPre.isEmpty() ->
                PRE_RELEASE_REGEX.containsMatchIn(installedPre) // stable > pre-release
            installedPre.isEmpty() && latestPre.isNotEmpty() -> false // pre-release < stable
            else -> comparePreRelease(latestPre, installedPre) > 0
        }
    }
    
    /**
     * Extract the pre-release identifier (the part after the semantic version digits),
     * e.g. "v1.2.3-rc2" -> "rc2". Returns "" when absent or when the suffix is a
     * packaging/flavor suffix (e.g. "-release", "-fdroid", "-universal").
     */
    private fun extractPreRelease(version: String): String {
        val trimmed = version.trim()
        val match = SEMVER_REGEX.find(trimmed) ?: return ""
        val afterSemver = trimmed.substring(match.range.last + 1)
        
        // Strip build metadata after '+', comment/code in '(', '[', or spaces
        val cleanAfter = afterSemver
            .substringBefore('+')
            .substringBefore('(')
            .substringBefore('[')
            .substringBefore(' ')
            .trimStart('-', '_')
            .lowercase()
            .trim()
        
        if (cleanAfter.isEmpty() || FLAVOR_SUFFIXES.contains(cleanAfter)) {
            return ""
        }
        
        return cleanAfter
    }
    
    /**
     * Compare two non-empty pre-release strings. Splits on common separators and
     * compares segment by segment (see [compareSegment]). A pre-release with fewer
     * segments is older. Returns >0 if [a] is newer, <0 if older, 0 if equal.
     */
    private fun comparePreRelease(a: String, b: String): Int {
        val aParts = a.split('.', '-', '_').filter { it.isNotEmpty() }
        val bParts = b.split('.', '-', '_').filter { it.isNotEmpty() }
        val max = maxOf(aParts.size, bParts.size)
        for (i in 0 until max) {
            val ap = aParts.getOrNull(i) ?: return -1 // shorter pre-release is older
            val bp = bParts.getOrNull(i) ?: return 1
            val cmp = compareSegment(ap, bp)
            if (cmp != 0) return cmp
        }
        return 0
    }

    /**
     * Compare a single separator-delimited segment. The segment is split into
     * alternating letter and digit runs so that "rc10" ([rc, 10]) compares
     * numerically against "rc2" ([rc, 2]) instead of lexically. Segment boundaries
     * are preserved by the caller, so "rc.1" and "rc1" remain distinct.
     */
    private fun compareSegment(a: String, b: String): Int {
        val aTokens = PRE_RELEASE_TOKEN_REGEX.findAll(a).map { it.value }.toList()
        val bTokens = PRE_RELEASE_TOKEN_REGEX.findAll(b).map { it.value }.toList()
        val max = maxOf(aTokens.size, bTokens.size)
        for (i in 0 until max) {
            val at = aTokens.getOrNull(i) ?: return -1
            val bt = bTokens.getOrNull(i) ?: return 1
            val cmp = if (at[0].isDigit() && bt[0].isDigit()) {
                compareDigitRuns(at, bt)
            } else {
                at.compareTo(bt)
            }
            if (cmp != 0) return cmp
        }
        return 0
    }

    /**
     * Compare two all-digit strings numerically without any size limit
     * (no Long overflow): ignore leading zeros, then the longer number is larger,
     * and equal-length numbers compare lexically.
     */
    private fun compareDigitRuns(a: String, b: String): Int {
        val an = a.trimStart('0')
        val bn = b.trimStart('0')
        return if (an.length != bn.length) an.length.compareTo(bn.length) else an.compareTo(bn)
    }

    /**
     * Normalize a version string by extracting the core numeric version (e.g. "1.2.3").
     * Handles prefixes ("v", "release-", "termux-v"), build metadata ("+build4"),
     * version codes in parentheses ("1.2.0 (42)"), and flavors ("-universal").
     */
    fun normalizeVersion(version: String): String {
        val trimmed = version.trim()
        val semverMatch = SEMVER_REGEX.find(trimmed)
        if (semverMatch != null) {
            return semverMatch.groupValues[1]
        }
        val singleIntMatch = SINGLE_INT_REGEX.find(trimmed)
        return singleIntMatch?.value ?: ""
    }
}
