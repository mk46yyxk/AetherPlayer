plugins {
    alias(libs.plugins.aether.android.library)
    alias(libs.plugins.aether.android.compose)
    alias(libs.plugins.aether.android.hilt)
}

android {
    namespace = "com.aether.player.core.playermpv"
}

dependencies {
    api(projects.core.playerApi)
    implementation(projects.core.common)
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.libmpv)

    testImplementation(libs.kotlinx.coroutines.test)
}
