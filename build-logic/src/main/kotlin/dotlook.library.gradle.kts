import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.artifacts.VersionCatalogsExtension

// Convention plugin: every feature module applies this one line instead of repeating the setup.
plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
}

val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")
fun lib(name: String) = libs.findLibrary(name).get()

extensions.configure<LibraryExtension> {
    namespace = "com.trew.dotlook.${project.name}"
    compileSdk = 37
    buildToolsVersion = "36.0.0"
    defaultConfig {
        minSdk = 35
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    testOptions { unitTests.isIncludeAndroidResources = true }
}

tasks.withType<Test>().configureEach { failOnNoDiscoveredTests = false } // not every module has logic worth a unit test

dependencies {
    "implementation"(platform(lib("compose-bom")))
    "implementation"(lib("compose-ui"))
    "implementation"(lib("compose-foundation"))
    "implementation"(lib("activity-compose"))
    "implementation"(lib("core-ktx"))
    "implementation"(lib("lifecycle-compose"))
    "implementation"(lib("coroutines"))
    "implementation"(lib("hilt"))
    "ksp"(lib("hilt-compiler"))
    "testImplementation"(lib("junit"))
    "testImplementation"(lib("robolectric"))
    "testImplementation"(lib("test-ext"))
    "testImplementation"(lib("coroutines-test"))
}
