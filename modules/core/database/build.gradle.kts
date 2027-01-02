plugins {
    id("yomu.android.library")
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}
room { schemaDirectory("$projectDir/schemas") }
// Robolectric migration tests read exported Room schemas from the unit test APK.
android {
    sourceSets.getByName("test").assets.srcDir("schemas")
    testOptions.unitTests.isIncludeAndroidResources = true
}
dependencies {
    api(libs.androidx.room.runtime)
    api(libs.androidx.room.ktx)
    api(libs.androidx.room.paging)
    ksp(libs.androidx.room.compiler)
    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.junit4)
    testRuntimeOnly(libs.junit.vintage)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}
