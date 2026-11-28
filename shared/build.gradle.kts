import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
}

// Keys that must not live in the repo are read from the untracked local.properties
// (`giphy.apiKey=...`) and generated into a Kotlin object at build time. A missing key
// builds fine and only disables the feature that needs it.
val generateLocalSecrets by tasks.registering {
    val outDir = layout.buildDirectory.dir("generated/localSecrets/kotlin")
    val propsFile = rootProject.file("local.properties")
    val giphyKey = providers.provider {
        val props = Properties()
        if (propsFile.exists()) propsFile.inputStream().use { props.load(it) }
        props.getProperty("giphy.apiKey", "").trim()
    }
    inputs.property("giphyKey", giphyKey)
    outputs.dir(outDir)
    doLast {
        val file = outDir.get().file("app/musicrant/data/giphy/LocalSecrets.kt").asFile
        file.parentFile.mkdirs()
        file.writeText(
            "package app.musicrant.data.giphy\n\n" +
                "internal object LocalSecrets {\n" +
                "    const val GIPHY_API_KEY = \"${giphyKey.get()}\"\n" +
                "}\n"
        )
    }
}

kotlin {
    compilerOptions {
        // expect/actual classes (e.g. AudioPlayer) are still flagged Beta; opt in to silence it.
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }
    listOf(
        iosArm64(),
        iosSimulatorArm64()
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "Shared"
            isStatic = true
        }
    }

    androidLibrary {
       namespace = "app.musicrant.shared"
       compileSdk = libs.versions.android.compileSdk.get().toInt()
       minSdk = libs.versions.android.minSdk.get().toInt()

       compilerOptions {
           jvmTarget = JvmTarget.JVM_11
       }
       androidResources {
           enable = true
       }
       withHostTest {
           isIncludeAndroidResources = true
       }
    }

    sourceSets {
        commonMain {
            kotlin.srcDir(generateLocalSecrets)
        }
        androidMain.dependencies {
            implementation(libs.compose.uiToolingPreview)
            implementation(libs.androidx.activity.compose)
            implementation(libs.ktor.client.okhttp)
            implementation(libs.kotlinx.coroutines.android)
            implementation(libs.koin.android)
            implementation(libs.androidx.security.crypto)
            implementation(libs.androidx.credentials)
            implementation(libs.androidx.credentials.playServicesAuth)
            implementation(libs.googleid)
            // Our own video player (the controls are Compose) and on-device trim/crop.
            implementation(libs.media3.exoplayer)
            implementation(libs.media3.transformer)
            implementation(libs.media3.effect)
            // The in-app camera.
            implementation(libs.camerax.camera2)
            implementation(libs.camerax.lifecycle)
            implementation(libs.camerax.video)
            implementation(libs.camerax.view)
            // AdMob native ads in the feeds, and Google's consent form (UMP) that has to run first.
            implementation(libs.play.services.ads)
            implementation(libs.user.messaging.platform)
        }
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.ui)
            implementation(libs.compose.components.resources)
            implementation(libs.compose.uiToolingPreview)
            implementation(libs.androidx.lifecycle.viewmodel)
            implementation(libs.androidx.lifecycle.viewmodelCompose)
            implementation(libs.androidx.lifecycle.runtimeCompose)

            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.contentNegotiation)
            implementation(libs.ktor.serialization.json)
            implementation(libs.ktor.client.logging)
            implementation(libs.ktor.client.auth)
            implementation(libs.ktor.client.websockets)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.datetime)

            implementation(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.koin.compose.viewmodel)

            implementation(libs.multiplatform.settings)

            implementation(libs.coil.compose)
            implementation(libs.coil.network.ktor3)
            implementation(libs.coil.gif)
        }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}

dependencies {
    androidRuntimeClasspath(libs.compose.uiTooling)
}
