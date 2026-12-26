plugins { id("dotlook.library") }

dependencies {
    implementation(project(":core"))
    api(libs.compose.material3)
    api(libs.lifecycle.service)
}
