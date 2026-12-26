plugins { id("dotlook.library") }

dependencies {
    api(libs.datastore)
    api(libs.room.runtime)
    api(libs.room.ktx)
    ksp(libs.room.compiler)
    api(libs.shizuku.api)
    implementation(libs.shizuku.provider)
    api(libs.work)
}
