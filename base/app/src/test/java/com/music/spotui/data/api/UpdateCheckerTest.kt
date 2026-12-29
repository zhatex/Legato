package com.music.spotui.data.api

import app.myspoti.engine.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {
    private val arm64 = listOf("arm64-v8a", "armeabi-v7a", "armeabi")
    @Test fun comparesNumericallyNotAsText() {
        assertTrue(UpdateChecker.isNewer("1.10.0", "1.9.2"))
        assertTrue(UpdateChecker.isNewer("0.9.1", "0.9.0"))
        assertTrue(UpdateChecker.isNewer("1.0", "0.9.9"))
    }
    @Test fun sameOrOlderIsNotAnUpdate() {
        assertFalse(UpdateChecker.isNewer("0.9.0", "0.9.0"))
        assertFalse(UpdateChecker.isNewer("0.9", "0.9.0"))
        assertFalse(UpdateChecker.isNewer("0.8.9", "0.9.0"))
        assertFalse(UpdateChecker.isNewer("0.9.0-beta", "0.9.0"))
        assertTrue(UpdateChecker.isNewer("2.0.0", "2.0.0-beta.3"))
        assertTrue(UpdateChecker.isNewer("2.0.0-beta.2", "2.0.0-beta.1"))
        assertFalse(UpdateChecker.isNewer("2.0.0-beta.1", "2.0.0-beta.1"))
        assertTrue(UpdateChecker.isNewer("2.0.1-beta.1", "2.0.0"))
    }
    @Test fun ordersBetasAndReleases() {
        assertTrue(UpdateChecker.isNewer("2.0.2-beta.7", "2.0.2-beta.6"))
        assertFalse(UpdateChecker.isNewer("2.0.2-beta.6", "2.0.2-beta.7"))
        assertTrue(UpdateChecker.isNewer("2.0.2-beta.10", "2.0.2-beta.9"))
        assertTrue(UpdateChecker.isNewer("2.0.2", "2.0.2-beta.7"))
        assertFalse(UpdateChecker.isNewer("2.0.2-beta.7", "2.0.2"))
        assertTrue(UpdateChecker.isNewer("2.0.3-beta.1", "2.0.2"))
        assertTrue(UpdateChecker.isNewer("2.1.0-beta.1", "2.0.9"))
        assertTrue(UpdateChecker.isNewer("2.0.2-beta.1", "2.0.1-beta.9"))
    }
    @Test fun notesKeepTheChangelogSectionAsPlainLines() {
        val body = "- **Local Files**: a folder\n  - nested [link](https://x.y)\n\n**Full Changelog**: https://github.com/a/b/compare/v1...v2"
        assertEquals("• Local Files: a folder\n  • nested link", UpdateChecker.cleanNotes(body))
    }
    @Test fun findsThisAppsApkForThisChannelAndAbi() {
        val r = org.json.JSONObject("""{"tag_name":"v2.5.0","assets":[
            {"name":"Orpheon-2.5.0-TV.apk","browser_download_url":"https://x/tv.apk"},
            {"name":"Orpheon-2.5.0-universal.apk","browser_download_url":"https://x/universal.apk"},
            {"name":"Orpheon-2.5.0-ARMv7.apk","browser_download_url":"https://x/v7.apk"},
            {"name":"Orpheon-2.5.0-ARMv8.apk","browser_download_url":"https://x/v8.apk"}]}""")
        // A 64-bit phone that also runs armeabi-v7a takes ARMv8, whatever the assets' order.
        assertEquals("https://x/v8.apk", UpdateChecker.apkAsset(r, beta = false, abis = arm64, name = "Orpheon"))
        assertEquals("https://x/v7.apk", UpdateChecker.apkAsset(r, beta = false, abis = listOf("armeabi-v7a", "armeabi"), name = "Orpheon"))
        // A stable release has no beta APK; an ABI the releases do not carry gets no link (the page opens).
        assertEquals("", UpdateChecker.apkAsset(r, beta = true, abis = arm64, name = "Orpheon"))
        assertEquals("", UpdateChecker.apkAsset(r, beta = false, abis = listOf("x86_64", "x86"), name = "Orpheon"))
        assertEquals("", UpdateChecker.apkAsset(r, beta = false, abis = emptyList(), name = "Orpheon"))
        assertEquals("", UpdateChecker.apkAsset(org.json.JSONObject("{}"), beta = false, abis = arm64, name = "Orpheon"))
        val b = org.json.JSONObject("""{"tag_name":"v2.5.0-beta.2","assets":[
            {"name":"Orpheon-Beta-2.5.0-beta.2-ARMv8.apk","browser_download_url":"https://x/b8.apk"}]}""")
        assertEquals("https://x/b8.apk", UpdateChecker.apkAsset(b, beta = true, abis = arm64, name = "Orpheon"))
        assertEquals("", UpdateChecker.apkAsset(b, beta = false, abis = arm64, name = "Orpheon"))
    }
    @Test fun anotherAppsApkIsNeverTaken() {
        // Myspoti's own releases (another package, Android cannot install it over this app), new
        // names or those of 2.3 and before: no link, so the release page opens.
        val myspoti = org.json.JSONObject("""{"tag_name":"v2.4.0","assets":[
            {"name":"Myspoti-2.4.0-ARMv8.apk","browser_download_url":"https://x/m8.apk"},
            {"name":"myspoti-stable-2.4.0-arm64-v8a.apk","browser_download_url":"https://x/legacy.apk"},
            {"name":"myspoti-2.4.0.apk","browser_download_url":"https://x/single.apk"}]}""")
        assertEquals("", UpdateChecker.apkAsset(myspoti, beta = false, abis = arm64, name = "Orpheon"))
        // And Myspoti's own build still finds its own.
        assertEquals("https://x/m8.apk", UpdateChecker.apkAsset(myspoti, beta = false, abis = arm64, name = "Myspoti"))
    }
    @Test fun readsTheChosenApksGithubDigest() {
        val r = org.json.JSONObject("""{"tag_name":"v2.5.0","html_url":"https://x/release","assets":[
            {"name":"Myspoti-2.5.0-ARMv8.apk","browser_download_url":"https://x/v8.apk","digest":"sha256:abc123"},
            {"name":"Myspoti-2.5.0-ARMv7.apk","browser_download_url":"https://x/v7.apk","digest":"sha256:def456"}]}""")
        assertEquals("sha256:abc123", UpdateChecker.apkDigest(r, beta = false, abis = arm64, name = "Myspoti"))
        assertEquals("sha256:def456", UpdateChecker.apkDigest(r, beta = false, abis = listOf("armeabi-v7a"), name = "Myspoti"))
        assertEquals("", UpdateChecker.apkDigest(r, beta = true, abis = arm64, name = "Myspoti"))
        val release = UpdateChecker.newest(listOf(r), beta = false, abis = arm64, name = "Myspoti")
        assertEquals("sha256:abc123", release?.apkDigest)
    }

    @Test fun findsTheV107ReleaseWithItsLegatoApks() {
        val r = org.json.JSONObject("""{"tag_name":"v1.0.7","html_url":"https://github.com/zhatex/Myspot/releases/tag/v1.0.7","draft":false,"prerelease":false,"assets":[
            {"name":"Legato-1.0.7-ARMv8.apk","browser_download_url":"https://x/armv8.apk","digest":"sha256:abc"},
            {"name":"Legato-1.0.7-ARMv7.apk","browser_download_url":"https://x/armv7.apk","digest":"sha256:def"}]}""")
        assertTrue(UpdateChecker.isVersionTag("v1.0.7"))
        assertTrue(UpdateChecker.isNewer("1.0.7", "1.0.6"))
        assertEquals("Legato", BuildConfig.APK_NAME)
        val found = UpdateChecker.newest(listOf(r), beta = false, abis = arm64)
        assertEquals("1.0.7", found?.version)
        assertEquals("https://x/armv8.apk", found?.apkUrl)
        assertEquals("sha256:abc", found?.apkDigest)
        assertEquals("https://x/armv7.apk", UpdateChecker.newest(listOf(r), beta = false, abis = listOf("armeabi-v7a", "armeabi"))?.apkUrl)
    }

    @Test fun parsesTheRealGitHubApiReleasePayload() {
        val text = javaClass.classLoader!!.getResourceAsStream("github-release-v1.0.7.json")!!
            .bufferedReader(Charsets.UTF_8).use { it.readText() }
        val release = org.json.JSONObject(text)
        // The payload is GitHub's real response for v1.0.7: its 4 Legato APKs with sha256 digests.
        val list = listOf(release)
        val arm64Release = UpdateChecker.newest(list, beta = false, abis = arm64, name = "Legato")
        assertEquals("1.0.7", arm64Release?.version)
        assertEquals("https://github.com/zhatex/Myspot/releases/tag/v1.0.7", arm64Release?.pageUrl)
        assertEquals("https://github.com/zhatex/Myspot/releases/download/v1.0.7/Legato-1.0.7-ARMv8.apk", arm64Release?.apkUrl)
        assertEquals("sha256:b9b48d997610df16156262448767a390f3d63c500a0f3d7605aa8dcccff7b8a3", arm64Release?.apkDigest)
        assertTrue(arm64Release!!.notes.contains("Legato 1.0.7"))
        val armv7Release = UpdateChecker.newest(list, beta = false, abis = listOf("armeabi-v7a", "armeabi"), name = "Legato")
        assertEquals("https://github.com/zhatex/Myspot/releases/download/v1.0.7/Legato-1.0.7-ARMv7.apk", armv7Release?.apkUrl)
        assertEquals("sha256:5e5b892665a21cbb2e4ac98e18d2d01e75d4e7368961293dc2e188a099a334d0", armv7Release?.apkDigest)
        // The beta channel also sees this stable release, with the same APK.
        assertEquals("1.0.7", UpdateChecker.newest(list, beta = true, abis = arm64, name = "Legato")?.version)
        // No x86 APK is published: such a device opens the release page instead of installing.
        assertEquals("", UpdateChecker.apkAsset(release, beta = false, abis = listOf("x86_64", "x86"), name = "Legato"))
    }

    @Test fun findsTheV108ReleaseWithItsLegatoApks() {
        val r = org.json.JSONObject("""{"tag_name":"v1.0.8","html_url":"https://github.com/zhatex/Myspot/releases/tag/v1.0.8","draft":false,"prerelease":false,"assets":[
            {"name":"Legato-1.0.8-ARMv8.apk","browser_download_url":"https://x/armv8.apk","digest":"sha256:aaa"},
            {"name":"Legato-1.0.8-ARMv7.apk","browser_download_url":"https://x/armv7.apk","digest":"sha256:bbb"}]}""")
        assertTrue(UpdateChecker.isVersionTag("v1.0.8"))
        assertTrue(UpdateChecker.isNewer("1.0.8", "1.0.7"))
        val found = UpdateChecker.newest(listOf(r), beta = false, abis = arm64, name = "Legato")
        assertEquals("1.0.8", found?.version)
        assertEquals("https://x/armv8.apk", found?.apkUrl)
        assertEquals("sha256:aaa", found?.apkDigest)
        assertEquals("https://x/armv7.apk", UpdateChecker.newest(listOf(r), beta = false, abis = listOf("armeabi-v7a", "armeabi"), name = "Legato")?.apkUrl)
    }

    @Test fun findsTheV109ReleaseWithItsLegatoApks() {
        val r = org.json.JSONObject("""{"tag_name":"v1.0.9","html_url":"https://github.com/zhatex/Myspot/releases/tag/v1.0.9","draft":false,"prerelease":false,"assets":[
            {"name":"Legato-1.0.9-ARMv8.apk","browser_download_url":"https://x/armv8.apk","digest":"sha256:aaa"},
            {"name":"Legato-1.0.9-ARMv7.apk","browser_download_url":"https://x/armv7.apk","digest":"sha256:bbb"}]}""")
        assertTrue(UpdateChecker.isVersionTag("v1.0.9"))
        assertTrue(UpdateChecker.isNewer("1.0.9", "1.0.8"))
        assertEquals("Legato", BuildConfig.APK_NAME)
        val found = UpdateChecker.newest(listOf(r), beta = false, abis = arm64, name = "Legato")
        assertEquals("1.0.9", found?.version)
        assertEquals("https://x/armv8.apk", found?.apkUrl)
        assertEquals("sha256:aaa", found?.apkDigest)
        assertEquals("https://x/armv7.apk", UpdateChecker.newest(listOf(r), beta = false, abis = listOf("armeabi-v7a", "armeabi"), name = "Legato")?.apkUrl)
    }

    @Test fun findsTheV1010BetaReleaseWithItsLegatoBetaApks() {
        val r = org.json.JSONObject("""{"tag_name":"v1.0.10-beta.1","html_url":"https://github.com/zhatex/Myspot/releases/tag/v1.0.10-beta.1","draft":false,"prerelease":true,"assets":[
            {"name":"Legato-Beta-1.0.10-beta.1-ARMv8.apk","browser_download_url":"https://x/beta-armv8.apk","digest":"sha256:ccc"},
            {"name":"Legato-Beta-1.0.10-beta.1-ARMv7.apk","browser_download_url":"https://x/beta-armv7.apk","digest":"sha256:ddd"}]}""")
        assertTrue(UpdateChecker.isVersionTag("v1.0.10-beta.1"))
        assertTrue(UpdateChecker.isNewer("1.0.10-beta.1", "1.0.9"))
        assertEquals("Legato", BuildConfig.APK_NAME)
        val found = UpdateChecker.newest(listOf(r), beta = true, abis = arm64, name = "Legato")
        assertEquals("1.0.10-beta.1", found?.version)
        assertEquals("https://x/beta-armv8.apk", found?.apkUrl)
        assertEquals("sha256:ccc", found?.apkDigest)
        assertEquals("https://x/beta-armv7.apk", UpdateChecker.newest(listOf(r), beta = true, abis = listOf("armeabi-v7a", "armeabi"), name = "Legato")?.apkUrl)
        // The stable channel ignores pre-releases.
        assertEquals(null, UpdateChecker.newest(listOf(r), beta = false, abis = arm64, name = "Legato"))
    }

    @Test fun digestHelperFormatsLowercaseHex() {
        assertEquals("00ff10", with(AppUpdater) { byteArrayOf(0, -1, 16).toHex() })
    }

    @Test fun onlyAVersionTagIsARelease() {
        assertTrue(UpdateChecker.isVersionTag("v2.4.0"))
        assertTrue(UpdateChecker.isVersionTag("2.5.0-beta.1"))
        assertFalse(UpdateChecker.isVersionTag("automix2-build205"))
        assertFalse(UpdateChecker.isVersionTag("mixlab-3150-private"))
        assertFalse(UpdateChecker.isVersionTag(""))
    }

    /** Myspoti's releases share the repository: never this app's update, however high their number. */
    @Test fun onlyThisAppsReleasesAreOffered() {
        fun rel(tag: String, pre: Boolean, vararg apks: String) = org.json.JSONObject().put("tag_name", tag).put("prerelease", pre)
            .put("html_url", "https://x/$tag").put("body", "")
            .put("assets", org.json.JSONArray(apks.map { org.json.JSONObject().put("name", it).put("browser_download_url", "https://x/$it") }))
        val arm64 = listOf("arm64-v8a", "armeabi-v7a")
        val list = listOf(
            rel("v2.4.0", false, "Myspoti-2.4.0-ARMv8.apk"),
            rel("v2.4.1-beta.1", true, "Myspoti-Beta-2.4.1-beta.1-ARMv8.apk"),
            rel("v1.0.0-beta.2", true, "Orpheon-Beta-1.0.0-beta.2-ARMv8.apk"),
            rel("v1.0.0-beta.1", true, "Orpheon-Beta-1.0.0-beta.1-ARMv8.apk"),
            rel("v1.0.1-beta.1", true),
        )
        assertEquals("1.0.0-beta.2", UpdateChecker.newest(list, beta = true, abis = arm64, name = "Orpheon")?.version)
        // No stable Orpheon yet: Myspoti's 2.4.0 is not one.
        assertEquals(null, UpdateChecker.newest(list, beta = false, abis = arm64, name = "Orpheon"))
        val stable = list + rel("v1.0.0", false, "Orpheon-1.0.0-ARMv8.apk")
        assertEquals("1.0.0", UpdateChecker.newest(stable, beta = false, abis = arm64, name = "Orpheon")?.version)
        // One app for both channels: the beta channel also takes a release newer than its betas,
        // with that release's own (non-beta) APK.
        val onBeta = UpdateChecker.newest(stable, beta = true, abis = arm64, name = "Orpheon")
        assertEquals("1.0.0", onBeta?.version)
        assertEquals("https://x/Orpheon-1.0.0-ARMv8.apk", onBeta?.apkUrl)
    }
}
