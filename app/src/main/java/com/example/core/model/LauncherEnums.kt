package com.example.core.model

import androidx.annotation.Keep

@Keep
enum class ModLoaderType(val displayName: String, val modrinthSlug: String) {
    VANILLA("Vanilla", "vanilla"),
    FABRIC("Fabric", "fabric"),
    FORGE("Forge", "forge"),
    NEOFORGE("NeoForge", "neoforge"),
    QUILT("Quilt", "quilt"),
    OPTIFINE("OptiFine", "optifine")
}

@Keep
enum class JreRuntime(
    val label: String,
    val majorVersion: Int,
    val recommendedFor: String,
    val dirName: String
) {
    JRE_8("OpenJDK 8", 8, "Minecraft 1.7.10 – 1.16.5", "jre-8"),
    JRE_17("OpenJDK 17", 17, "Minecraft 1.17 – 1.20.4", "jre-17"),
    JRE_21("OpenJDK 21", 21, "Minecraft 1.20.5 – 1.21.4+", "jre-21")
}

@Keep
enum class GcAlgorithm(val displayName: String, val flag: String, val description: String) {
    G1GC("G1GC", "-XX:+UseG1GC", "Сбалансированный сборщик для большинства сборок"),
    ZGC("ZGC", "-XX:+UseZGC", "Минимальные задержки (JRE 17/21, 6+ ГБ ОЗУ)"),
    SHENANDOAH("Shenandoah", "-XX:+UseShenandoahGC", "Плавный фреймтайм на многоядерных ARM64"),
    SERIAL("SerialGC", "-XX:+UseSerialGC", "Низкое потребление памяти для 1.12.2 и ниже")
}

@Keep
enum class GraphicsRenderer(
    val displayName: String,
    val libraryName: String,
    val apiBackend: String,
    val description: String
) {
    GL4ES("GL4ES", "libgl4es_114.so", "OpenGL ES 2/3", "Максимальная совместимость (1.7–1.21)"),
    ZINK("Zink", "libOSMesa.so", "Vulkan", "Высокая производительность на Adreno/Turnip"),
    ANGLE("ANGLE", "libEGL_angle.so", "OpenGL ES / Vulkan", "Стабильная трансляция шейдеров и GUI"),
    VIRGL("VirGL", "libvirgl_test_server.so", "VirGL", "Экспериментальный бэкенд для редких GPU")
}

@Keep
enum class AccountType(val displayName: String) {
    MICROSOFT("Microsoft"),
    OFFLINE("Офлайн"),
    ELYBY("Ely.by")
}

@Keep
enum class SkinVariant(val displayName: String) {
    STEVE("Классический (4px)"),
    ALEX("Тонкие руки (3px)")
}

@Keep
enum class ContentType(val displayName: String, val projectType: String, val folderName: String) {
    MOD("Моды", "mod", "mods"),
    SHADER("Шейдеры", "shader", "shaderpacks"),
    RESOURCEPACK("Ресурспаки", "resourcepack", "resourcepacks"),
    MODPACK("Сборки", "modpack", "modpacks")
}

@Keep
enum class ThemeMode(val displayName: String) {
    DARK("Тёмная"),
    AMOLED("AMOLED"),
    LIGHT("Светлая")
}

@Keep
enum class AccentPalette(val displayName: String, val primaryHex: Long, val secondaryHex: Long) {
    JADE("Изумруд", 0xFF2EE59D, 0xFF4CC9F0),
    AMBER("Янтарь", 0xFFF5A623, 0xFFFF6B6B),
    COBALT("Кобальт", 0xFF56CCF2, 0xFF2F80ED),
    CRIMSON("Рубин", 0xFFFF5E7E, 0xFFFF9F43),
    AMETHYST("Аметист", 0xFFB388FF, 0xFF64FFDA)
}

@Keep
enum class FontChoice(val displayName: String) {
    SPACE_GROTESK("Space Grotesk"),
    INTER("Inter"),
    JETBRAINS_MONO("JetBrains Mono")
}

@Keep
enum class BackgroundPreset(val displayName: String) {
    MONOLITH_NIGHT("Монолит Ночь"),
    HERO_CANYON("Базальт Каньон"),
    NETHER_AMBER("Вулкан Незера"),
    NONE("Без фона"),
    CUSTOM("Своё фото")
}
