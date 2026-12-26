plugins { id("dotlook.library") }

dependencies {
    implementation(project(":core"))
    implementation(project(":design"))
    implementation(project(":icons")) // icon drawings for the separate app entries
}
