plugins { id("yomu.android.feature") }
android {
    testOptions.unitTests.isIncludeAndroidResources = true
}
dependencies {
    implementation(project(":feature:catalog"))
    implementation(project(":feature:translator"))
    implementation(libs.androidx.paging.compose)
    implementation(libs.androidx.documentfile)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    testRuntimeOnly(libs.junit.vintage)
    debugImplementation(libs.compose.ui.test.manifest)
}
