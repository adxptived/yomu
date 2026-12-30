import com.android.build.api.variant.HostTestBuilder

plugins {
    id("yomu.android.application")
    id("yomu.android.compose")
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.roborazzi)
}

val releaseKeystore: String? = providers.environmentVariable("YOMU_KEYSTORE_PATH").orNull

// "-nightly.42", "-beta.1": appended to versionName by the GitHub workflows (-Pyomu.versionSuffix=…), see docs/RELEASING.md.
val versionSuffix: String? = providers.gradleProperty("yomu.versionSuffix").orNull?.trim()?.takeIf { it.isNotEmpty() }
// OAuth client ids of the tracking services (2.0.0, docs/TRACKING.md): -PYOMU_ANILIST_CLIENT_ID=… or the environment
// variable of the same name. Empty = the user enters their own in Settings → Tracking.
fun trackerKey(name: String): String =
    (providers.gradleProperty(name).orNull ?: providers.environmentVariable(name).orNull).orEmpty().trim().replace("\"", "")
// gradle/debug.keystore (password "android"): the shared key of debug builds, see signingConfigs.
val sharedDebugKey: File? = rootProject.file("gradle/debug.keystore").takeIf { it.isFile }

android {
    namespace = "app.yomu"
    defaultConfig {
        applicationId = "app.yomu.reader"
        versionCode = 53
        versionName = "3.0.8"
        versionSuffix?.let { versionNameSuffix = it }
        buildConfigField("String", "ANILIST_CLIENT_ID", "\"${trackerKey("YOMU_ANILIST_CLIENT_ID")}\"")
        buildConfigField("String", "MAL_CLIENT_ID", "\"${trackerKey("YOMU_MAL_CLIENT_ID")}\"")
        buildConfigField("String", "SHIKIMORI_CLIENT_ID", "\"${trackerKey("YOMU_SHIKIMORI_CLIENT_ID")}\"")
        buildConfigField("String", "SHIKIMORI_CLIENT_SECRET", "\"${trackerKey("YOMU_SHIKIMORI_CLIENT_SECRET")}\"")
        buildConfigField("String", "GITHUB_CLIENT_ID", "\"${trackerKey("YOMU_GITHUB_CLIENT_ID")}\"")
        buildConfigField("String", "DROPBOX_CLIENT_ID", "\"${trackerKey("YOMU_DROPBOX_CLIENT_ID")}\"")
        buildConfigField("String", "ONEDRIVE_CLIENT_ID", "\"${trackerKey("YOMU_ONEDRIVE_CLIENT_ID")}\"")
        buildConfigField("String", "GDRIVE_CLIENT_ID", "\"${trackerKey("YOMU_GDRIVE_CLIENT_ID")}\"")
    }
    androidResources {
        generateLocaleConfig = true
        localeFilters += listOf("en", "ru", "de", "fr", "es")
    }
    signingConfigs {
        // One debug key for every computer and CI run (1.9.0), so a debug APK installs over the previous one instead
        // of asking for a clean install. The key is public on purpose: it signs only the ".debug" app, never a
        // release (a release built without the secrets keeps the local throwaway key, see docs/RELEASING.md).
        if (sharedDebugKey != null) {
            create("sharedDebug") {
                storeFile = sharedDebugKey
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
        create("release") {
            if (releaseKeystore != null) {
                storeFile = file(releaseKeystore)
                storePassword = providers.environmentVariable("YOMU_KEYSTORE_PASSWORD").orNull
                keyAlias = providers.environmentVariable("YOMU_KEY_ALIAS").orNull
                keyPassword = providers.environmentVariable("YOMU_KEY_PASSWORD").orNull
            }
        }
    }
    buildTypes {
        debug {
            applicationIdSuffix = if (providers.gradleProperty("yomuAudit").isPresent) ".audit19debug" else ".debug"
            versionNameSuffix = "-debug"
            if (sharedDebugKey != null) signingConfig = signingConfigs.getByName("sharedDebug")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // A release is never signed with the public debug key: without the real keystore the APK stays
            // unsigned, and the assemble/bundle task below refuses to create it.
            signingConfig = if (releaseKeystore != null) signingConfigs.getByName("release") else null
        }
        // The debug app built like a release (R8, not debuggable), `./gradlew assembleFast` (1.9.0). A debug build is
        // too slow to judge animations by; this one installs over it (same package and key) and keeps its data.
        create("fast") {
            initWith(getByName("release"))
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-fast"
            matchingFallbacks += "release"
            signingConfig = signingConfigs.getByName(if (sharedDebugKey != null) "sharedDebug" else "debug")
        }
        // Isolated build for plan acceptance on a device with the user's main app and library.
        create("planQa") {
            initWith(getByName("fast"))
            applicationIdSuffix = if (providers.gradleProperty("yomuAudit").isPresent) ".audit19r8" else ".acceptance"
            versionNameSuffix = "-planqa"
            matchingFallbacks += "fast"
        }
    }
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = false
        }
    }
    buildFeatures { buildConfig = true }
}

androidComponents {
    // Compose host tests use the test activity declared by the debug-only test manifest.
    // The debug variant runs the complete host suite, including the app's logic tests.
    listOf("fast", "release", "planQa").forEach { buildType ->
        beforeVariants(selector().withBuildType(buildType)) { variant ->
            variant.hostTests[HostTestBuilder.UNIT_TEST_TYPE]?.enable = false
        }
    }
}

// A release without the real key must fail loudly instead of producing a debug-signed APK that anybody can replace.
tasks.configureEach {
    if (name == "assembleRelease" || name == "bundleRelease") {
        doFirst {
            // Read the environment in the task: capturing the script's `releaseKeystore` breaks the configuration cache.
            check(System.getenv("YOMU_KEYSTORE_PATH") != null) {
                "YOMU_KEYSTORE_PATH is not set: refusing to build a release. Use assembleFast for a test build."
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    maxHeapSize = "2048m"
    forkEvery = 30L
    systemProperty("robolectric.logging", "stdout")
    jvmArgs(
        "--add-opens=java.base/java.lang=ALL-UNNAMED",
        "--add-opens=java.base/java.util=ALL-UNNAMED",
        "--add-opens=java.base/java.io=ALL-UNNAMED",
        "--add-opens=java.base/java.nio=ALL-UNNAMED",
    )
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:ui"))
    implementation(project(":core:database"))
    implementation(project(":core:datastore"))
    implementation(project(":core:network"))
    implementation(project(":domain"))
    implementation(project(":data"))
    implementation(project(":source-api"))
    implementation(project(":sources:opds"))
    implementation(project(":sources:mangadex"))
    implementation(project(":sources:novels"))
    implementation(project(":sources:local"))
    implementation(project(":compat:tachiyomi"))
    implementation(project(":feature:library"))
    implementation(project(":feature:reader"))
    implementation(project(":feature:annotations"))
    implementation(project(":feature:dictionary"))
    implementation(project(":feature:translator"))
    implementation(project(":feature:editor"))
    implementation(project(":feature:catalog"))
    implementation(project(":feature:downloads"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:audio"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.compose.material3.adaptive.navigation.suite)
    implementation(libs.androidx.documentfile)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.biometric)
    implementation(libs.kotlinx.serialization.json)
    implementation(platform(libs.koin.bom))
    implementation(libs.koin.android)
    implementation(libs.koin.compose)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.timber)

    testImplementation(project(":feature:reader-manga"))
    testImplementation(libs.junit4)
    testRuntimeOnly(libs.junit.vintage)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.paging.runtime)
    testImplementation(libs.okhttp.mockwebserver)
    // The reader settings screenshots need a text engine controller (UiUxScreensTest).
    testImplementation(project(":feature:reader-epub"))
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
    androidTestImplementation(project(":feature:reader-epub"))
    androidTestImplementation(project(":feature:reader-manga"))
    androidTestImplementation(project(":feature:reader-pdf"))
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext)
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.espresso.core)
}

