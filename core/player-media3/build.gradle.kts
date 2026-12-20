plugins {
    alias(libs.plugins.aether.android.library)
    alias(libs.plugins.aether.android.compose)
    alias(libs.plugins.aether.android.hilt)
}

android {
    namespace = "com.aether.player.core.playermedia3"
}

dependencies {
    api(projects.core.playerApi)
    implementation(projects.core.common)
    implementation(projects.core.domain)
    implementation(projects.core.datastore)

    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.exoplayer.dash)
    implementation(libs.media3.session)
    implementation(libs.media3.ui)
    implementation(libs.nextlib.media3ext)

    testImplementation(libs.kotlinx.coroutines.test)
}
