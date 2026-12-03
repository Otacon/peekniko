plugins {
    alias(libs.plugins.ksp)
    alias(libs.plugins.kotest)
    alias(libs.plugins.peeknikoMultiplatform)
    alias(libs.plugins.peeknikoAndroidLibrary)
    alias(libs.plugins.peeknikoPublishing)
}

kotlin {
    android {
        namespace = "peekniko.io"
    }
    jvm()
    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        commonMain.dependencies {
            api(libs.kotlinx.io.core)
        }
        // Code that Android and the JVM share: both run on java.io.
        val androidJvmMain = create("androidJvmMain").apply {
            dependsOn(commonMain.get())
        }
        androidMain {
            dependsOn(androidJvmMain)
        }
        jvmMain {
            dependsOn(androidJvmMain)
        }
        commonTest.dependencies {
            implementation(libs.kotest.framework.engine)
            implementation(libs.kotest.assertions.core)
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
    coordinates(artifactId = "io")
}
