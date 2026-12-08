rootProject.name = "even-more-fish"

pluginManagement {
    plugins {
        id("org.gradle.toolchains.foojay-resolver-convention") version "0.8.0"
    }
}

// Plugin Stuff
include(":even-more-fish-api")
include(":even-more-fish-plugin")

// Addons
include(":addons:addon-template") // Acts as a base for any addons we might need to load with a different Java or Minecraft version.
include(":addons:even-more-fish-addons-excellenteconomy")

// Versions
include(":versions:1-21:1-4") // 1.21.1 to 1.21.4
include(":versions:1-21:5-11") // 1.21.5 to 1.21.11
include(":versions:26-1")
include(":versions:26-2")
include(":versions:26-3")
include(":versions:26-4")