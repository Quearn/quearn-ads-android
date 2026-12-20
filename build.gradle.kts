// The Quearn Ads SDK for Android, published as com.quearn:ads. A single library module: no Play services, no
// advertising ID, one small dependency (androidx.browser, for Custom Tabs). Versions match apps/mobile's build.
buildscript {
    // AGP asks for Kotlin 2.3 helper libraries; the build compiles with Kotlin 2.2.0, so keep them on 2.2.0.
    configurations.classpath {
        resolutionStrategy.eachDependency {
            if (requested.group == "org.jetbrains.kotlin" && requested.version?.startsWith("2.3") == true) useVersion("2.2.0")
        }
    }
}

plugins {
    id("com.android.library") version "9.2.1"
    id("org.jetbrains.kotlin.android") version "2.2.0"
    `maven-publish`
}

group = "com.quearn"
version = "1.0.0"

android {
    namespace = "com.quearn.ads"
    compileSdk = 36

    defaultConfig {
        minSdk = 21
        consumerProguardFiles("consumer-rules.pro")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    publishing {
        singleVariant("release") {
            withSourcesJar()
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("androidx.browser:browser:1.8.0")
}

publishing {
    publications {
        register<MavenPublication>("release") {
            groupId = "com.quearn"
            artifactId = "ads"
            version = "1.0.0"
            afterEvaluate {
                from(components["release"])
            }
            pom {
                name.set("Quearn Ads")
                description.set("Quearn Ads for Android apps and games: banner, interstitial, rewarded and native ads.")
                url.set("https://quearn.com/advertise/publishers/integrations/android/")
                licenses {
                    license {
                        name.set("MIT License")
                        url.set("https://opensource.org/licenses/MIT")
                    }
                }
                organization {
                    name.set("Quearn")
                    url.set("https://quearn.com")
                }
                developers {
                    developer {
                        id.set("quearn")
                        name.set("Quearn")
                        url.set("https://quearn.com")
                    }
                }
                scm {
                    url.set("https://github.com/Quearn/quearn-ads-android")
                    connection.set("scm:git:https://github.com/Quearn/quearn-ads-android.git")
                    developerConnection.set("scm:git:ssh://git@github.com/Quearn/quearn-ads-android.git")
                }
            }
        }
    }
    repositories {
        maven {
            name = "Local"
            url = uri(layout.buildDirectory.dir("repo"))
        }
    }
}

// Compile check for the snippets the publisher portal prints (src/test: Kotlin and Java, never shipped).
// Runs whichever unit-test compile tasks this Android plugin version creates.
tasks.register("checkSnippets") {
    val names = Regex("compile(Debug|Release)UnitTest(Kotlin|JavaWithJavac)")
    dependsOn(provider { tasks.matching { names.matches(it.name) }.toList() })
    doLast {
        println("checkSnippets compiled: " + tasks.matching { names.matches(it.name) }.map { it.name })
    }
}
