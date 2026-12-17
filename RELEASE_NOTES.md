# Release Notes - RepoStore v1.0.23

**Release Version:** `v1.0.23`  
**Version Code:** `24`  
**Release Date:** December 17, 2026  

---

### Highlights & Key Improvements

#### 🎨 Full Jetpack Compose UI Migration & Motion Polish
- **Modern Jetpack Compose Architecture**: Migrated screens and cards from legacy XML/Fragment/Activity layouts to Jetpack Compose (`ui/screens` and `ui/cards`) with Material 3 theming and tactile press interactions (`applePressableCard`).
- **Luminous Card Gradients**: Updated featured and trending cards with diagonal multi-shade gradient surfaces for cleaner visual hierarchy.
- **Home "New Releases" Section**: Added a **New Releases** shelf directly below **Recommended for you** on the Apps home tab, powered by the newly updated feed with full pagination via **See more**.
- **More Apps in Settings**: Added an **IPTVMine Pro** (`samyak2403/IPTVMine-Pro`) showcase card under Settings -> More Apps.

#### 📚 Default `awesome-repostore` Catalog + Live GitHub Search Fallback
- **Zero-Rate-Limit Default Discovery**: Added `AwesomeCatalogDataSource` so signed-out users browse curated feeds (`most-popular.json`, `trending.json`, `new-releases.json`, and category JSONs from `samyak2403/awesome-repostore`) without hitting GitHub's 60 req/hr unauthenticated rate limit.
- **Seamless Signed-In Switching**: Automatically switches to live GitHub REST API queries once signed in with a GitHub account or token.
- **Smart Non-Catalog Search Fallback**: Searching in default catalog mode checks the curated catalog first with zero GitHub API calls on name matches, and automatically falls back to live GitHub Search API (with Android-first -> broad README -> bare-term stages) when the requested app is not in the static catalog.

#### 🔒 Security, Reliability & Version Comparison Fixes
- **SHA-256 Verification & DataStore**: Enhanced `GitCore` with APK SHA-256 integrity verification and Jetpack DataStore-backed preferences.
- **Accurate Pre-Release Version Sorting**: Fixed `VersionComparator` to compare pre-release numbers numerically without `Long` overflow (`rc10` > `rc2`) while preserving separator boundaries (`rc.1` vs `rc1`).
- **GitHub URL Parsing**: Fixed `GitHubUrlParser` to recognize repository URLs containing `?query` parameters or `#fragment` anchors.
- **Pagination Stability**: Fixed an infinite pagination loop in `AppListViewModel` when receiving empty or duplicate pages, and fixed stale rank badges on list updates.

#### 🌍 Localization Updates
- **Brazilian Portuguese (`pt-BR`)**: Completed `pt-BR` translation (PR #54).
- **European Portuguese (`pt-PT`)**: Added `pt-PT` translation (PR #56).

---

### Full Changelog

- **Feat**: Migrate RepoStore UI to Jetpack Compose (`ui/screens`, `ui/cards`, `MainActivity`).
- **Feat**: Add `AwesomeCatalogDataSource` for default signed-out catalog browsing with automatic live GitHub Search API fallback (`GitHubRepository.kt`).
- **Feat**: Add **New Releases** shelf to the Apps home screen and wire `ListType.UPDATED` in `AppListViewModel`.
- **Feat**: Add **IPTVMine Pro** (`samyak2403/IPTVMine-Pro`) card to Settings -> More Apps.
- **Feat**: Enhance `GitCore` with SHA-256 APK verification, DataStore migration, and multi-stage search fallback.
- **Feat**: Use diagonal multi-shade gradients for featured and trending cards (`CardGradient.kt`).
- **Feat**: Add European Portuguese (`pt-PT`) and complete Brazilian Portuguese (`pt-BR`) translations.
- **Fix**: Compare pre-release numeric tokens accurately without overflow and preserve segment boundaries (`VersionComparator.kt`).
- **Fix**: Parse GitHub repository URLs with query strings and fragments (`GitHubUrlParser.kt`).
- **Fix**: Prevent infinite pagination loops in `AppListViewModel` and stale ranks on list shifts.
- **Test**: Add unit tests for `AwesomeCatalogDataSource`, non-catalog search fallback, `HomeViewModel.newReleaseApps`, `ListType.UPDATED`, `VersionComparator`, `GitHubUrlParser`, and `CardGradient`.
