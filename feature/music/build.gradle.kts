plugins {
    alias(libs.plugins.aether.android.feature)
}

android {
    namespace = "com.aether.player.feature.music"
}

dependencies {
    implementation(projects.core.model)
    implementation(projects.core.common)
    implementation(projects.core.domain)
    implementation(projects.core.playerApi)
    implementation(projects.core.designsystem)
    implementation(libs.androidx.palette.ktx)
    implementation(libs.coil.compose)
}
