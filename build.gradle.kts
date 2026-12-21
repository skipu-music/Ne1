// Plugin versions live in gradle/libs.versions.toml so the app module and CI stay in sync.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
