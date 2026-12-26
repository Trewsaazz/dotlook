plugins { id("dotlook.library") }

dependencies {
    implementation(project(":core"))
    implementation(project(":design"))
    implementation(libs.glance)
    implementation(libs.exif)
}
