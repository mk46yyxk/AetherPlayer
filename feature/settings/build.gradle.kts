plugins {
    alias(libs.plugins.aether.android.feature)
}

android {
    namespace = "com.aether.player.feature.settings"
}

dependencies {
    implementation(projects.core.model)
    implementation(projects.core.common)
    implementation(projects.core.domain)
    implementation(projects.core.datastore)
    implementation(projects.core.playerApi)
    implementation(projects.core.designsystem)
}
