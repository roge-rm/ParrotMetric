// The design and sketch solver are shared by all platforms.
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
}

kotlin {
    jvm()
    wasmJs { browser() }

    android {
        namespace = "com.rm.parrotmetric.model"
        compileSdk = 37
        minSdk = 27
    }

    sourceSets {
        jvmTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}
