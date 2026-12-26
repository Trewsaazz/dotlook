plugins { id("dotlook.library") }

dependencies {
    implementation(project(":core"))
    implementation(project(":design"))
    implementation(project(":revert"))
    implementation(project(":icons"))
    ksp(libs.room.compiler)
}
