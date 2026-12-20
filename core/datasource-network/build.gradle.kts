plugins {
    alias(libs.plugins.aether.android.library)
    alias(libs.plugins.aether.android.hilt)
}

android {
    namespace = "com.aether.player.core.datasourcenetwork"
}

dependencies {
    api(projects.core.playerApi)
    implementation(projects.core.common)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.documentfile)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.okhttp)
    implementation(libs.smbj)

    testImplementation(libs.kotlinx.coroutines.test)
}
