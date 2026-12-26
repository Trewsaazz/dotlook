plugins { id("dotlook.library") }

dependencies {
    implementation(project(":core"))
    implementation(project(":design"))
    ksp(libs.room.compiler)
}
