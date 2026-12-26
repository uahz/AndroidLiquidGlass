import org.gradle.api.publish.maven.MavenPublication

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    `maven-publish`
}

group = findProperty("POM_GROUP_ID")?.toString() ?: "io.github.androidliquidglass"
version = findProperty("POM_VERSION")?.toString() ?: "0.1.0-alpha01"

android {
    namespace = "io.github.androidliquidglass.core"
    compileSdk = 35

    defaultConfig {
        minSdk = 34
        consumerProguardFiles("consumer-rules.pro")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    publishing {
        singleVariant("release") {
            withSourcesJar()
        }
    }
}

dependencies {
    api(platform(libs.androidx.compose.bom))
    api(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.core.ktx)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.ext.junit)
}

afterEvaluate {
    extensions.configure<PublishingExtension>("publishing") {
        publications {
            create<MavenPublication>("mavenRelease") {
                from(components["release"])
                groupId = project.group.toString()
                artifactId = "glass-core"
                version = project.version.toString()
                pom {
                    name.set("AndroidLiquidGlass Core")
                    description.set("AGSL background sampling, refraction and material rendering core for AndroidLiquidGlass.")
                    val repoUrl = "https://github.com/uahz/AndroidLiquidGlass"
                    url.set(findProperty("POM_URL")?.toString() ?: repoUrl)
                    licenses {
                        license {
                            name.set("MIT License")
                            url.set("$repoUrl/blob/main/LICENSE")
                            distribution.set("repo")
                        }
                    }
                    developers {
                        developer {
                            id.set("uahz")
                            name.set("uahz")
                        }
                    }
                    scm {
                        connection.set("scm:git:git://github.com/uahz/AndroidLiquidGlass.git")
                        developerConnection.set("scm:git:ssh://github.com/uahz/AndroidLiquidGlass.git")
                        url.set(repoUrl)
                    }
                }
            }
        }
    }
}
