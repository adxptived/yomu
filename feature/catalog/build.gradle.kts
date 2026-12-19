plugins { id("yomu.android.feature") }
dependencies {
    testImplementation(libs.okhttp.mockwebserver)
    implementation(libs.androidx.paging.compose)
    implementation(libs.androidx.webkit)
    implementation(libs.androidx.fragment.compose)
    implementation(libs.androidx.preference)
    implementation(libs.androidx.documentfile)
}
