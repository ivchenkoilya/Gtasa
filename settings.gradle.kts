pluginManagement {
    repositories {
        google { content { includeGroupByRegex("com\\.android.*"); includeGroupByRegex("androidx.*"); includeGroup("com.google.testing.platform") } }
        mavenCentral()
        gradlePluginPortal()
    }
    resolutionStrategy.eachPlugin {
        if (requested.id.id == "com.android.application") useModule("com.android.tools.build:gradle:${requested.version}")
        if (requested.id.id == "com.google.dagger.hilt.android")
            useModule("com.google.dagger:hilt-android-gradle-plugin:${requested.version}")
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google { content { includeGroupByRegex("androidx.*"); includeGroupByRegex("com\\.android.*"); includeGroupByRegex("com\\.google.*") } }
        mavenCentral()
    }
}
rootProject.name = "GroveLife"
include(":app", ":engine")
