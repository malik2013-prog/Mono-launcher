package com.example

import com.example.core.model.ModLoaderType
import com.example.core.network.CachedValue
import com.example.core.network.CompatibilityLevel
import com.example.core.network.CurseForgeConstants
import com.example.core.network.DependencyRelation
import com.example.core.network.DependencyResolver
import com.example.core.network.ModLoaderCompatibilityChecker
import com.example.core.network.UnifiedDependency
import com.example.core.network.UnifiedProject
import com.example.core.network.UnifiedVersion
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CompatibilityAndResolverTest {

    @Test
    fun `quilt accepts fabric mod via bridge`() {
        val project = UnifiedProject(
            id = "sodium",
            provider = "MODRINTH",
            title = "Sodium",
            slug = "sodium",
            author = "jellysquid3",
            description = "Renderer",
            projectType = "mod",
            downloads = 1_000_000L,
            gameVersions = listOf("1.21.4"),
            loaders = listOf("fabric")
        )
        val report = ModLoaderCompatibilityChecker.checkProject(project, "1.21.4", ModLoaderType.QUILT)
        assertEquals(CompatibilityLevel.BRIDGE_COMPATIBLE, report.level)
        assertFalse(report.isBlocking)
    }

    @Test
    fun `forge mod is incompatible with fabric instance`() {
        val project = UnifiedProject(
            id = "create",
            provider = "CURSEFORGE",
            title = "Create",
            slug = "create",
            author = "simibubi",
            description = "Tech mod",
            projectType = "mod",
            downloads = 2_000_000L,
            gameVersions = listOf("1.20.1"),
            loaders = listOf("forge")
        )
        val report = ModLoaderCompatibilityChecker.checkProject(project, "1.20.1", ModLoaderType.FABRIC)
        assertEquals(CompatibilityLevel.LOADER_MISMATCH, report.level)
        assertTrue(report.isBlocking)
    }

    @Test
    fun `curseforge loader id mapping round-trips cleanly`() {
        assertEquals(CurseForgeConstants.LOADER_FABRIC, CurseForgeConstants.loaderIdFor("fabric"))
        assertEquals(CurseForgeConstants.LOADER_NEOFORGE, CurseForgeConstants.loaderIdFor("neoforge"))
        assertEquals("forge", CurseForgeConstants.loaderSlugForId(CurseForgeConstants.LOADER_FORGE))
    }

    @Test
    fun `dependency resolver prevents cycles and detects conflicts`() = runTest {
        val root = UnifiedProject(
            id = "mod_a", provider = "MODRINTH", title = "Mod A", slug = "mod-a",
            author = "dev", description = "", projectType = "mod", downloads = 100L,
            gameVersions = listOf("1.21.4"), loaders = listOf("fabric")
        )
        val depB = root.copy(id = "mod_b", title = "Lib B", slug = "lib-b")
        val conflictC = root.copy(id = "mod_c", title = "Conflict C", slug = "conflict-c")

        val projects = mapOf("mod_a" to root, "mod_b" to depB, "mod_c" to conflictC)
        val versions = mapOf(
            "mod_a" to listOf(
                UnifiedVersion(
                    id = "v1", projectId = "mod_a", provider = "MODRINTH", name = "1.0",
                    versionNumber = "1.0", gameVersions = listOf("1.21.4"), loaders = listOf("fabric"),
                    fileName = "mod_a.jar", downloadUrl = "https://example.com/a.jar", fileSize = 1024L,
                    dependencies = listOf(
                        UnifiedDependency(projectId = "mod_b", relation = DependencyRelation.REQUIRED.name),
                        UnifiedDependency(projectId = "mod_c", relation = DependencyRelation.INCOMPATIBLE.name)
                    )
                )
            ),
            "mod_b" to listOf(
                UnifiedVersion(
                    id = "v2", projectId = "mod_b", provider = "MODRINTH", name = "2.0",
                    versionNumber = "2.0", gameVersions = listOf("1.21.4"), loaders = listOf("fabric"),
                    fileName = "lib_b.jar", downloadUrl = "https://example.com/b.jar", fileSize = 2048L,
                    dependencies = listOf(
                        // Циклическая ссылка обратно на mod_a
                        UnifiedDependency(projectId = "mod_a", relation = DependencyRelation.REQUIRED.name)
                    )
                )
            )
        )

        val resolver = DependencyResolver(
            fetchProject = { _, id -> projects[id]?.let { CachedValue(it, fromCache = true) } },
            fetchVersions = { _, id, _, _ -> CachedValue(versions[id].orEmpty(), fromCache = false) }
        )

        val plan = resolver.resolvePlan(
            rootProject = root,
            targetMcVersion = "1.21.4",
            targetLoader = ModLoaderType.FABRIC,
            installedProjectIds = setOf("mod_c")
        )

        assertEquals(1, plan.requiredItems.size)
        assertEquals("mod_b", plan.requiredItems.first().project.id)
        assertEquals(1, plan.incompatibleWarnings.size)
        assertTrue(plan.hasBlockingConflict)
        assertEquals(3072L, plan.totalRequiredBytes)
    }
}
