plugins {
    alias(libs.plugins.ksp)
    alias(libs.plugins.kotest)
    alias(libs.plugins.peeknikoMultiplatform)
    alias(libs.plugins.peeknikoAndroidLibrary)
    alias(libs.plugins.peeknikoPublishing)
}

kotlin {
    android {
        namespace = "peekniko.storage.filesystem"
    }
    jvm()
    iosArm64()
    iosSimulatorArm64()
    sourceSets {
        commonMain.dependencies {
            api(project(":library"))
            implementation(project(":library-io"))
            implementation(libs.kotlinx.coroutines.core)
        }
        commonTest.dependencies {
            implementation(libs.kotest.framework.engine)
            implementation(libs.kotest.assertions.core)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.turbine)
        }
        jvmTest.dependencies {
            implementation(libs.kotest.runner.junit5)
        }
        androidHostTest.dependencies {
            implementation(libs.kotest.runner.junit5)
            runtimeOnly(libs.junit.platform.launcher)
        }
    }
}

mavenPublishing {
    coordinates(artifactId = "storage-filesystem")
}
