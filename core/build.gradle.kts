plugins { id("dotlook.library") }

android { buildFeatures { aidl = true } }

dependencies {
    api(libs.datastore)
    api(libs.room.runtime)
    api(libs.room.ktx)
    api(libs.work)
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)
}
