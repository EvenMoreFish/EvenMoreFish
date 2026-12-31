allprojects {
    repositories {
        //mavenLocal() // For testing local snapshots.
        gradlePluginPortal()
        mavenCentral()
        maven("https://repo.papermc.io/repository/maven-public/")
        maven("https://repo.codemc.io/repository/maven-public/")
        maven("https://repo.codemc.io/repository/EvenMoreFish/")
        maven("https://repo.codemc.io/repository/FireML/")
        maven("https://maven.enginehub.org/repo/")
        maven("https://repo.extendedclip.com/content/repositories/placeholderapi/")
        maven("https://repo.codemc.org/repository/maven-public/")
        maven("https://repo.essentialsx.net/releases/")
        maven("https://repo.auxilor.io/repository/maven-public/")
        maven("https://repo.rosewooddev.io/repository/public/")
        maven("https://maven.citizensnpcs.co/repo")
        maven("https://nexus.phoenixdevt.fr/repository/maven-public/")
        maven("https://repo.momirealms.net/releases/")
        maven("https://repo.oraxen.com/releases/")
        maven("https://repo.nexomc.com/releases/")
        maven("https://repo.nightexpressdev.com/releases/")
        maven("https://repo.phoenixplugins.com/repository/phoenix-plugins/")
        ivy {
            url = uri("https://github.com/sarhatabaot/WatchWolf-Tester/releases/download/")
            patternLayout {
                artifact("v[revision]/[artifact]-[revision].[ext]")
            }
            metadataSources {
                artifact()
            }
            content {
                includeModule("dev.watchwolf", "watchwolf-tester")
            }
        }

        // This should always be last because it likes to act up.
        maven("https://jitpack.io")
    }
}
