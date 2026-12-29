package com.example

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FossComplianceTest {

    private fun repoRoot(): File {
        val cwd = File(".").canonicalFile
        return if (File(cwd, "settings.gradle.kts").exists()) cwd else cwd.parentFile
    }

    @Test
    fun licenseFile_containsCompleteVerbatimGplV3Text() {
        val licenseFile = File(repoRoot(), "LICENSE")
        assertTrue("LICENSE must exist at repo root", licenseFile.exists())
        val text = licenseFile.readText()
        assertTrue("LICENSE must contain full GPL v3 text (> 30 KB), got ${text.length}", text.length > 30_000)
        assertTrue(text.contains("GNU GENERAL PUBLIC LICENSE"))
        assertTrue(text.contains("Version 3, 29 June 2007"))
        assertTrue(text.contains("END OF TERMS AND CONDITIONS"))
        assertFalse("LICENSE must not be a placeholder stub", text.contains("curl -fsSL"))
    }

    @Test
    fun noticeFile_documentsOpenDatasetsAndActualBundledFonts() {
        val root = repoRoot()
        val notice = File(root, "NOTICE.md").readText()
        assertTrue(notice.contains("Ciqual", ignoreCase = true))
        assertTrue(notice.contains("Open Food Facts"))
        assertTrue(notice.contains("JetBrains Mono"))
        assertTrue(notice.contains("Outfit"))
        assertTrue(notice.contains("Plus Jakarta Sans"))
        assertFalse("NOTICE.md should not reference unbundled Fraunces font", notice.contains("Fraunces"))
        assertFalse("NOTICE.md should not reference Coil 3 while using Coil 2", notice.contains("coil3"))
    }

    @Test
    fun fastlaneMetadata_coversEnFrEsWithinStrictCharacterLimits() {
        val fastlaneBase = File(repoRoot(), "fastlane/metadata/android")
        val locales = listOf("en-US", "fr-FR", "es-ES")
        for (locale in locales) {
            val dir = File(fastlaneBase, locale)
            assertTrue("Missing Fastlane locale directory: $locale", dir.isDirectory)

            val title = File(dir, "title.txt").readText().trim()
            assertTrue("$locale title must be non-empty and <= 30 chars (was ${title.length})", title.isNotEmpty() && title.length <= 30)

            val shortDesc = File(dir, "short_description.txt").readText().trim()
            assertTrue(
                "$locale short_description must be non-empty and <= 80 chars (was ${shortDesc.length})",
                shortDesc.isNotEmpty() && shortDesc.length <= 80
            )

            val fullDesc = File(dir, "full_description.txt").readText().trim()
            assertTrue(
                "$locale full_description must be non-empty and <= 4000 chars (was ${fullDesc.length})",
                fullDesc.isNotEmpty() && fullDesc.length <= 4000
            )

            val changelog = File(dir, "changelogs/1.txt").readText().trim()
            assertTrue(
                "$locale changelogs/1.txt must be non-empty and <= 500 chars (was ${changelog.length})",
                changelog.isNotEmpty() && changelog.length <= 500
            )
        }
    }

    @Test
    fun sourcesAndVersionCatalog_containZeroProprietaryPlayOrFirebaseReferences() {
        val root = repoRoot()
        val forbiddenTokens = listOf(
            "com.google.firebase",
            "com.google.android.gms",
            "com.google.android.play",
            "com.google.mlkit",
            "com.android.vending",
            "market://details"
        )

        val tomlText = File(root, "gradle/libs.versions.toml").readText()
        for (token in forbiddenTokens) {
            assertFalse("Forbidden proprietary reference '$token' found in libs.versions.toml", tomlText.contains(token))
        }

        val mainSrcDir = File(root, "app/src/main")
        mainSrcDir.walkTopDown()
            .filter { it.isFile && (it.extension == "kt" || it.extension == "xml") }
            .forEach { file ->
                val content = file.readText()
                for (token in forbiddenTokens) {
                    assertFalse(
                        "Forbidden proprietary reference '$token' found in ${file.relativeTo(root)}",
                        content.contains(token)
                    )
                }
            }
    }

    @Test
    fun staticShortcuts_targetPackageMatchesBuildConfigApplicationId() {
        val shortcutsFile = File(repoRoot(), "app/src/main/res/xml/shortcuts.xml")
        assertTrue("shortcuts.xml must exist", shortcutsFile.exists())
        val xml = shortcutsFile.readText()
        val matches = Regex("""android:targetPackage="([^"]+)"""").findAll(xml).toList()
        assertTrue("Expected at least 3 static shortcut <intent> targetPackage attributes", matches.size >= 3)
        matches.forEach { match ->
            val pkg = match.groupValues[1]
            assertTrue(
                "Shortcut targetPackage '$pkg' must match BuildConfig.APPLICATION_ID ('${BuildConfig.APPLICATION_ID}')",
                pkg == BuildConfig.APPLICATION_ID
            )
        }
    }

    @Test
    fun gradleWrapper_pinsDistributionSha256Sum() {
        val wrapperProps = File(repoRoot(), "gradle/wrapper/gradle-wrapper.properties")
        assertTrue("gradle-wrapper.properties must exist", wrapperProps.exists())
        val content = wrapperProps.readText()
        val shaMatch = Regex("""(?m)^distributionSha256Sum=([0-9a-fA-F]{64})$""").find(content)
        assertTrue("gradle-wrapper.properties must pin a 64-hex distributionSha256Sum", shaMatch != null)
    }
}
