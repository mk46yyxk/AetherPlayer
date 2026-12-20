plugins {
    alias(libs.plugins.aether.android.library)
    alias(libs.plugins.aether.android.hilt)
    alias(libs.plugins.aether.android.room)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.aether.player.core.database"
}

dependencies {
    api(projects.core.model)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.room.testing)
}
