plugins { id("dotlook.library") }

android { buildFeatures { aidl = true } }

dependencies {
    api(libs.datastore)
    api(libs.room.runtime)
    ksp(libs.room.compiler)
    api(libs.room.ktx)
    api(libs.work)
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)
}
