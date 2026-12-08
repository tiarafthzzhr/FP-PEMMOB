// Top-level build file. Plugin dideklarasikan di sini (apply false) lalu dipakai di modul :app.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.room) apply false
}

// Folder proyek berada di OneDrive, yang suka mengunci file hasil build ("Unable to delete directory").
// Karena itu output build dipindah ke luar OneDrive: %LOCALAPPDATA%\SnapMapBuild\<nama-modul>.
val externalBuildRoot = System.getenv("LOCALAPPDATA")?.let { File(it, "SnapMapBuild") }
if (externalBuildRoot != null) {
    allprojects {
        layout.buildDirectory.set(File(externalBuildRoot, if (this == rootProject) "root" else name))
    }
}
