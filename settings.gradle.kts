pluginManagement {
    includeBuild("gradle/build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

// AGP 8.13 embeds R8 8.13 in builder.jar. Kotlin 2.4 metadata requires R8 9.1.29+.
buildscript {
    repositories { google() }
    dependencies { classpath("com.android.tools:r8:9.6.3") }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // QuickJS for Mihon/Tachiyomi extensions (same artifact the reference host app ships)
        maven("https://jitpack.io") { content { includeGroup("com.github.zhanghai.quickjs-java") } }
    }
}

rootProject.name = "Yomu"

fun includeInModules(vararg paths: String) {
    include(*paths)
    paths.forEach { path ->
        var current = project(path)
        while (current != rootProject) {
            current.projectDir = file("modules/" + current.path.removePrefix(":").replace(":", "/"))
            current = current.parent!!
        }
    }
}

include(":app")
if (providers.gradleProperty("yomuAudit").isPresent) includeInModules(":benchmark")
includeInModules(":core:common", ":core:ui", ":core:database", ":core:datastore", ":core:network")
includeInModules(":domain", ":data")
includeInModules(
    ":feature:library", ":feature:reader", ":feature:reader-epub", ":feature:reader-pdf", ":feature:reader-manga",
    ":feature:annotations", ":feature:dictionary", ":feature:translator",
    ":feature:editor", ":feature:catalog", ":feature:downloads", ":feature:settings", ":feature:audio",
)
include(":source-api")
project(":source-api").projectDir = file("modules/sources/api")
includeInModules(":sources:opds", ":sources:mangadex", ":sources:novels", ":sources:local")
includeInModules(":compat:tachiyomi")
