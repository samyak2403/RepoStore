package com.samyak.repostore.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionComparatorTest {

    @Test
    fun isNewerVersion_withReleaseSuffix_detectsProperPrecedence() {
        // Same semantic version with -release suffix should be treated as equal (not newer)
        assertFalse(VersionComparator.isNewerVersion("1.2.0", "v1.2.0-release"))
        assertFalse(VersionComparator.isNewerVersion("v1.2.0-release", "1.2.0"))

        // Incremented version with -release is newer
        assertTrue(VersionComparator.isNewerVersion("1.2.0", "v1.2.1-release"))
        assertFalse(VersionComparator.isNewerVersion("1.2.1", "v1.2.0-release"))
    }

    @Test
    fun isNewerVersion_withBuildMetadata_stripsBuildInfo() {
        // Build metadata (+build4) does not change semantic precedence
        assertFalse(VersionComparator.isNewerVersion("1.2.0", "v1.2.0+build4"))
        assertFalse(VersionComparator.isNewerVersion("1.2.0+build4", "1.2.0"))

        // But higher base version with build metadata is newer
        assertTrue(VersionComparator.isNewerVersion("1.1.0", "v1.2.0+build4"))
        assertFalse(VersionComparator.isNewerVersion("1.2.0+build4", "1.1.0"))
    }

    @Test
    fun isNewerVersion_withFlavorSuffixes_treatedAsBaseVersion() {
        // -fdroid, -universal, -arm64-v8a, -debug are packaging flavors, not pre-releases
        assertFalse(VersionComparator.isNewerVersion("1.2.0", "v1.2.0-fdroid"))
        assertFalse(VersionComparator.isNewerVersion("1.2.0", "v1.2.0-universal"))
        assertFalse(VersionComparator.isNewerVersion("1.2.0", "v1.2.0-arm64-v8a"))
        assertFalse(VersionComparator.isNewerVersion("1.2.0", "v1.2.0-debug"))

        // Higher version with flavor suffix is newer
        assertTrue(VersionComparator.isNewerVersion("1.2.0", "v1.3.0-fdroid"))
        assertTrue(VersionComparator.isNewerVersion("1.2.0", "v1.2.1-universal"))
    }

    @Test
    fun isNewerVersion_withPreReleaseSuffixes_distinguishesFromStable() {
        // Stable release outranks pre-release of the same core version
        assertTrue(VersionComparator.isNewerVersion("1.2.0-beta1", "1.2.0"))
        assertTrue(VersionComparator.isNewerVersion("1.2.0-rc1", "1.2.0"))
        assertFalse(VersionComparator.isNewerVersion("1.2.0", "1.2.0-beta1"))

        // Pre-release progression
        assertTrue(VersionComparator.isNewerVersion("1.2.0-beta1", "1.2.0-beta2"))
        assertTrue(VersionComparator.isNewerVersion("1.2.0-alpha", "1.2.0-beta"))
        assertTrue(VersionComparator.isNewerVersion("1.2.0-beta", "1.2.0-rc1"))
    }

    @Test
    fun isNewerVersion_withNamedBuildInstalled_ignoresSameRelease() {
        // versionNameSuffix of the installed APK, the tag of the release it came from
        assertFalse(VersionComparator.isNewerVersion("v3.16.0-FOSS", "v3.16.0"))
        assertFalse(VersionComparator.isNewerVersion("2.3.0-izzy", "v2.3.0"))
        assertFalse(VersionComparator.isNewerVersion("3.1.0-Barracuda-oss", "3.1.0"))
        assertFalse(VersionComparator.isNewerVersion("1.4.0-26-gd7e925c", "v1.4.0"))
        assertFalse(VersionComparator.isNewerVersion("13.6.0.r1086.2650830c", "v13.6.0"))

        assertTrue(VersionComparator.isNewerVersion("v3.16.0-FOSS", "v3.16.1"))

        // A pre-release of a named build still gets the stable version
        assertTrue(VersionComparator.isNewerVersion("3.16.0-beta2-foss", "v3.16.0"))
        assertTrue(VersionComparator.isNewerVersion("3.16.0-foss-rc1", "v3.16.0"))
        assertTrue(VersionComparator.isNewerVersion("3.16.0-dev20260101", "v3.16.0"))
        assertTrue(VersionComparator.isNewerVersion("3.16.0b2", "v3.16.0"))
        assertTrue(VersionComparator.isNewerVersion("0.9.0-6", "0.9.0"))
    }

    @Test
    fun isNewerVersion_withReleasePrefix() {
        assertTrue(VersionComparator.isNewerVersion("1.1.9", "release-1.2.0"))
        assertFalse(VersionComparator.isNewerVersion("1.2.0", "release-1.2.0"))
    }

    @Test
    fun isNewerVersion_withAppPrefixedTags() {
        // Many GitHub repos prefix the tag with app name or repo name
        assertTrue(VersionComparator.isNewerVersion("0.117.0", "termux-v0.118.0"))
        assertFalse(VersionComparator.isNewerVersion("0.118.0", "termux-v0.118.0"))
        assertTrue(VersionComparator.isNewerVersion("1.9.4", "revanced-v1.9.5"))
        assertTrue(VersionComparator.isNewerVersion("1.0.0", "app-1.0.1"))
    }

    @Test
    fun isNewerVersion_withVersionCodeInParentheses() {
        // Android packageInfo.versionName often has versionCode in parentheses
        assertTrue(VersionComparator.isNewerVersion("1.2.0 (42)", "v1.2.1"))
        assertFalse(VersionComparator.isNewerVersion("1.2.0 (42)", "v1.2.0"))
        assertFalse(VersionComparator.isNewerVersion("1.2.1 (42)", "v1.2.0"))
    }

    @Test
    fun preReleaseNumbersCompareNumerically() {
        assertTrue(VersionComparator.isNewerVersion("1.2.0-rc2", "1.2.0-rc10"))
        assertFalse(VersionComparator.isNewerVersion("1.2.0-rc10", "1.2.0-rc2"))
        assertTrue(VersionComparator.isNewerVersion("1.2.0-beta9", "1.2.0-beta11"))
        assertFalse(VersionComparator.isNewerVersion("1.2.0-rc10", "1.2.0-rc10"))
    }

    @Test
    fun preReleaseSegmentBoundariesArePreserved() {
        assertTrue(VersionComparator.isNewerVersion("1.2.0-rc.1", "1.2.0-rc1"))
        assertFalse(VersionComparator.isNewerVersion("1.2.0-rc1", "1.2.0-rc.1"))
        assertTrue(VersionComparator.isNewerVersion("1.2.0-beta.2", "1.2.0-beta.10"))
    }

    @Test
    fun preReleaseNumbersBeyondLongRangeCompareNumerically() {
        assertTrue(VersionComparator.isNewerVersion("1.2.0-rc9", "1.2.0-rc10000000000000000000"))
        assertFalse(VersionComparator.isNewerVersion("1.2.0-rc10000000000000000000", "1.2.0-rc9"))
        assertFalse(VersionComparator.isNewerVersion("1.2.0-rc007", "1.2.0-rc7"))
    }
}
