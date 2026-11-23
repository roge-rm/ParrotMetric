plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.kotlin.multiplatform.library) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.compose.multiplatform) apply false
}

// parrotmetric.buildRoot in ~/.gradle/gradle.properties moves every module's
// build folder there, one folder per checkout, and the OCCT build (core/build
// otherwise) to <root>/core-build, shared by all checkouts. Unset, everything
// builds in the usual place. The OCCT location reaches the scripts and CMake
// as PM_OCCT_ROOT (see core/scripts/build-occt.sh). app/ moves its .cxx too.
val buildRoot: String? = providers.gradleProperty("parrotmetric.buildRoot").orNull
extra["occtRoot"] = buildRoot?.let { File(it, "core-build").path } ?: ""
buildRoot?.let { root ->
    val base = File(root, rootDir.name)
    allprojects {
        layout.buildDirectory.set(File(base, if (this == rootProject) "root" else path.removePrefix(":").replace(':', '/')))
    }
}
