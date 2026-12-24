plugins {
    id("org.evenmorefish.fish.publishing-conventions")
    id("org.evenmorefish.fish.shadow-conventions")
    `java-library`
}

group = "com.oheers.evenmorefish"
version = rootProject.property("project-version") as String

dependencies {
    compileOnly(libs.paper.api) {
        version {
            strictly("1.21.1-R0.1-SNAPSHOT")
        }
    }
    compileOnly(libs.boostedyaml) // Relocated to "org.evenmorefish.fish.libs.boostedyaml"
    compileOnly(libs.daisylib) // Relocated to "org.evenmorefish.fish.libs.daisylib"

    compileOnly(libs.jspecify)
}


java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
    withSourcesJar()
    withJavadocJar()
}

publishing {
    publications {
        create<MavenPublication>("api") {
            groupId = project.group.toString()
            artifactId = project.name
            version = project.version.toString()

            from(components["shadow"])
        }
    }
}

tasks.javadoc {
    // Don't fail when missing Javadoc comments
    isFailOnError = false
    // Disable warnings about missing Javadoc comments
    (options as CoreJavadocOptions).apply {
        addBooleanOption("Xdoclint:none", true)
    }
}

testing {
    suites {
        named<JvmTestSuite>("test") {
            useJUnitJupiter()

            dependencies {
                implementation(libs.junit.jupiter.api)
                runtimeOnly(libs.junit.jupiter.engine)
                runtimeOnly(libs.junit.platform.launcher)
                implementation(libs.mockito.core)
                implementation(libs.paper.api) {
                    version {
                        strictly("1.21.1-R0.1-SNAPSHOT")
                    }
                }
            }

            targets {
                all {
                    testTask.configure {
                        useJUnitPlatform()
                    }
                }
            }
        }
    }
}