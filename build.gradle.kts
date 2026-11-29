// Root project. Plugin versions live in gradle/libs.versions.toml.
// `apply false` declares each plugin (and pins its version for the whole build) without
// applying it here — the :app module opts in via its own plugins { } block. ksp is applied
// only in :app, so it isn't declared at the root.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}
