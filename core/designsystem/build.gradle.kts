plugins {
    alias(libs.plugins.aether.android.library)
    alias(libs.plugins.aether.android.compose)
}

android {
    namespace = "com.aether.player.core.designsystem"
}

dependencies {
    api(projects.core.model)
    api(libs.androidx.compose.material.icons.extended)
    api(libs.haze)
    api(libs.haze.materials)
}
