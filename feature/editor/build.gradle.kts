plugins { id("yomu.android.feature") }
dependencies {
    implementation(project(":feature:translator"))
    implementation(libs.androidx.webkit)
    implementation(libs.telephoto.zoomable)
    implementation(libs.telephoto.zoomable.coil)
}
