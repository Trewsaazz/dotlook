plugins { id("dotlook.library") }

dependencies {
    implementation(project(":core"))
    ksp(libs.room.compiler)
}
