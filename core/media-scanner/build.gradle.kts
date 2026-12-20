plugins {
    alias(libs.plugins.aether.android.library)
    alias(libs.plugins.aether.android.hilt)
}

android {
    namespace = "com.aether.player.core.mediascanner"
}

dependencies {
    api(projects.core.model)
    implementation(projects.core.common)
    implementation(projects.core.playerApi)
    implementation(projects.core.database)
    implementation(projects.core.datastore)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.taglib)
    implementation(libs.nextlib.mediainfo)

    testImplementation(libs.kotlinx.coroutines.test)
}
