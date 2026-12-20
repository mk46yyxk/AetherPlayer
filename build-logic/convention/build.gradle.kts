import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    `kotlin-dsl`
}

group = "com.aether.player.buildlogic"

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

dependencies {
    compileOnly(libs.android.gradlePlugin)
    compileOnly(libs.kotlin.gradlePlugin)
    compileOnly(libs.compose.gradlePlugin)
    compileOnly(libs.ksp.gradlePlugin)
    compileOnly(libs.hilt.gradlePlugin)
    compileOnly(libs.room.gradlePlugin)
}

gradlePlugin {
    plugins {
        register("jvmLibrary") {
            id = "aether.jvm.library"
            implementationClass = "com.aether.player.buildlogic.JvmLibraryConventionPlugin"
        }
        register("androidApplication") {
            id = "aether.android.application"
            implementationClass = "com.aether.player.buildlogic.AndroidApplicationConventionPlugin"
        }
        register("androidLibrary") {
            id = "aether.android.library"
            implementationClass = "com.aether.player.buildlogic.AndroidLibraryConventionPlugin"
        }
        register("androidCompose") {
            id = "aether.android.compose"
            implementationClass = "com.aether.player.buildlogic.AndroidComposeConventionPlugin"
        }
        register("androidHilt") {
            id = "aether.android.hilt"
            implementationClass = "com.aether.player.buildlogic.AndroidHiltConventionPlugin"
        }
        register("androidRoom") {
            id = "aether.android.room"
            implementationClass = "com.aether.player.buildlogic.AndroidRoomConventionPlugin"
        }
        register("androidFeature") {
            id = "aether.android.feature"
            implementationClass = "com.aether.player.buildlogic.AndroidFeatureConventionPlugin"
        }
    }
}
