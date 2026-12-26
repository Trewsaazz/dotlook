plugins { id("dotlook.library") }

dependencies {
    implementation(project(":core"))
    implementation(project(":design"))
    implementation(project(":revert"))
    implementation(libs.hilt.work)
    ksp(libs.hiltx.compiler)
}
