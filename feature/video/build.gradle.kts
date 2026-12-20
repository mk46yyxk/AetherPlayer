plugins {
    alias(libs.plugins.aether.android.feature)
}

android {
    namespace = "com.aether.player.feature.video"
}

dependencies {
    implementation(projects.core.model)
    implementation(projects.core.common)
    implementation(projects.core.domain)
    implementation(projects.core.playerApi)
    implementation(projects.core.datastore)
    implementation(projects.core.designsystem)
    implementation(libs.coil.compose)
    implementation(libs.coil.video)
}
