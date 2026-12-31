import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar

plugins {
    `java-library`
    `maven-publish`
    `jvm-test-suite`
    alias(libs.plugins.sonar)
    id("de.eldoria.plugin-yml.bukkit")
    id("org.evenmorefish.fish.shadow-conventions")
    id("org.evenmorefish.fish.publishing-conventions")
}

extra["plugin"] = true

group = "com.oheers.evenmorefish"
version = rootProject.property("project-version") as String

description = "A fishing extension bringing an exciting new experience to fishing."

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
}


dependencies {
    api(project(":even-more-fish-api"))

    compileOnly(libs.paper.api) {
        version {
            strictly("1.21.1-R0.1-SNAPSHOT")
        }
    }

    compileOnly(libs.vault.api)
    compileOnly(libs.placeholder.api)

    compileOnly(libs.bundles.worldguard) {
        exclude("com.sk89q.worldedit", "worldedit-core")
        exclude("org.spigotmc", "spigot-api")
    }

    compileOnly(libs.bundles.worldedit)
    compileOnly(libs.bundles.redprotect) {
        exclude("*", "*")
    }

    compileOnly(libs.aura.skills)

    compileOnly(libs.griefprevention)
    compileOnly(libs.mcmmo) {
        exclude("com.sk89q.worldguard", "worldguard-legacy")
    }
    compileOnly(libs.headdatabase.api)
    compileOnly(libs.playerpoints)
    compileOnly(libs.excellenteconomy)
    compileOnly(libs.phoenixcurrencies)

    implementation(libs.bstats)
    implementation(libs.inventorygui)
    implementation(libs.vanishchecker)
    api(libs.daisylib)

    implementation(libs.caffeine)
    implementation(libs.jdbi3.core)
    implementation(libs.jdbi3.sqlobject)

    implementation(libs.hikaricp)

    compileOnly(libs.bundles.flyway) {
        exclude("org.xerial", "sqlite-jdbc")
        exclude("com.mysql", "mysql-connector-j")
    }
    library(libs.friendlyid)
    library(libs.maven.artifact)

    library(libs.bundles.flyway) {
        exclude("org.xerial", "sqlite-jdbc")
        exclude("com.mysql", "mysql-connector-j")
    }

    implementation(libs.boostedyaml)

    library(libs.bundles.connectors)

    implementation(libs.dimensionfishing)

    compileOnly(libs.jspecify)

    // External Addons
    compileOnly(libs.nexo)
    compileOnly(libs.oraxen)
    compileOnly(libs.bundles.craftengine)
    compileOnly(libs.ecoitems)
    compileOnly("com.willfp:libreforge:4.81.0:all")
    compileOnly(libs.eco)
    compileOnly(libs.denizen.api)
    compileOnly(libs.itemsadder.api)
    compileOnly(libs.mmoitems.api)
    compileOnly(libs.mythic.lib)
}

bukkit {
    name = "EvenMoreFish"
    authors = listOf(
        "Oheers",
        "FireML",
        "sarhatabaot"
    )
    main = "com.oheers.fish.EvenMoreFish"
    version = project.version.toString()
    description = "A fishing extension bringing an exciting new experience to fishing."
    website = "https://github.com/EvenMoreFish/EvenMoreFish"
    apiVersion = "1.21"
    foliaSupported = true

    softDepend = listOf(
        "AuraSkills",
        "Denizen",
        "EcoItems",
        "GriefPrevention",
        "HeadDatabase",
        "ItemsAdder",
        "mcMMO",
        "Nexo",
        "Oraxen",
        "PlayerPoints",
        "PlaceholderAPI",
        "RedProtect",
        "Vault",
        "WorldGuard",
        "ExcellentEconomy",
        "PhoenixCurrencies",
        // VanishChecker dependencies.
        "Essentials",
        "CMI",
        "SayanVanish",
        "AdvancedVanish"
    )
    loadBefore = listOf("AntiAC")

    permissions {
        // emf.toggle permission should allow any toggle to be used.
        register("emf.toggle") {
            children = listOf(
                "emf.toggle.fishing",
                "emf.toggle.bossbar",
                "emf.toggle.catchmessage"
            )
        }
    }
}


sonar {
    properties {
        property("sonar.projectKey", "EvenMoreFish_EvenMoreFish")
        property("sonar.organization", "evenmorefish")
        property("sonar.host.url", "https://sonarcloud.io")
    }
}

// Bundled addons come from the current build, never from old files left in src/main/resources.
sourceSets.main {
    resources.exclude("addons/**")
}

val copyVersions = tasks.register<Copy>("copyVersions") {
    description = "Copies version jars to the resources folder."

    dependsOn(
        ":versions:1-21:1-4:build",
        ":versions:1-21:5-11:build",
        ":versions:26-1:build",
        ":versions:26-2:build",
        ":versions:26-3:build",
        ":versions:26-4:build"
    )

    from(project(":versions:1-21:1-4").layout.buildDirectory.dir("libs"))
    from(project(":versions:1-21:5-11").layout.buildDirectory.dir("libs"))
    from(project(":versions:26-1").layout.buildDirectory.dir("libs"))
    from(project(":versions:26-2").layout.buildDirectory.dir("libs"))
    from(project(":versions:26-3").layout.buildDirectory.dir("libs"))
    from(project(":versions:26-4").layout.buildDirectory.dir("libs"))
    into(file("src/main/resources/versions"))
}


tasks {
    processResources {
        dependsOn(copyVersions)
        dependsOn(":addons:even-more-fish-addons-excellenteconomy:jar")
        from(project(":addons:even-more-fish-addons-excellenteconomy")
            .layout.buildDirectory.file("libs/EMF-Addons-EXCELLENTECONOMY.addon")) {
            into("addons")
        }
        doFirst {
            delete(destinationDir.resolve("addons"))
        }
    }

    clean {
        doFirst {
            val jitpack: Boolean = System.getenv("JITPACK").toBoolean()
            if (jitpack)
                return@doFirst

            for (file in File(project.projectDir, "src/main/resources/addons").listFiles()!!) {
                file.delete()
            }

            for (file in File(project.projectDir, "src/main/resources/versions").listFiles()!!) {
                file.delete()
            }
        }
    }

    compileJava {
        options.compilerArgs.add("-parameters")
        options.isFork = true
        options.encoding = "UTF-8"
    }

    shadowJar {
        dependsOn(":even-more-fish-api:shadowJar")
    }

    test {
        dependsOn(":even-more-fish-api:shadowJar")
    }

}

val prepareWatchWolfPlugin by tasks.registering(Copy::class) {
    group = "verification"
    description = "Copies the shaded plugin jar to the path used by WatchWolf"
    val pluginJar = tasks.named<ShadowJar>("shadowJar")
    dependsOn(pluginJar)
    from(pluginJar.flatMap { it.archiveFile }) {
        rename { "EvenMoreFish.jar" }
    }
    into(layout.buildDirectory.dir("watchwolf"))
}

testing {
    suites {
        named<JvmTestSuite>("test") {
            useJUnitJupiter()

            dependencies {
                implementation(project(":even-more-fish-api"))
                implementation(libs.junit.jupiter.api)
                implementation(libs.mockito.core)
                implementation(libs.boostedyaml)
                implementation(libs.paper.api) {
                    version {
                        strictly("1.21.1-R0.1-SNAPSHOT")
                    }
                }
                runtimeOnly(libs.junit.jupiter.engine)
                runtimeOnly(libs.junit.platform.launcher)
                runtimeOnly(libs.connectors.sqlite)
            }

            targets {
                all {
                    testTask.configure {
                        useJUnitPlatform()
                    }
                }
            }
        }

        val testWatchWolf by creating(JvmTestSuite::class) {
            useJUnitJupiter()

            dependencies {
                implementation(libs.watchwolf.tester)
                implementation(libs.watchwolf.snakeyaml)
                implementation(libs.junit.jupiter.api)
                implementation(libs.junit.jupiter.params)
                runtimeOnly(libs.junit.jupiter.engine)
                runtimeOnly(libs.junit.platform.launcher)
            }

            targets {
                all {
                    testTask.configure {
                        group = "verification"
                        description = "Runs real Paper integration tests through the WatchWolf fork"
                        dependsOn(prepareWatchWolfPlugin)
                        useJUnitPlatform()
                        testLogging.showStandardStreams = true
                    }
                }
            }
        }
    }
}

publishing {
    publications {
        create<MavenPublication>("core") {
            groupId = project.group.toString()
            artifactId = project.name
            version = project.version.toString()

            from(components["shadow"])
        }
    }
}


