pluginManagement {
    includeBuild("build-logic")
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "DotLook"

include(
    ":app", ":core", ":design", ":revert", ":icons", ":wallpapers", ":sounds", ":widgets",
    ":launcher", ":overlays", ":glyph", ":systemlook", ":automation", ":companion", ":keyboard",
)
