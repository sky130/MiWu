import com.android.build.gradle.internal.api.BaseVariantOutputImpl
import miwu.latestGitTag
import miwu.getVersionInt

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.jetbrains.kotlin.android)
    alias(libs.plugins.ksp)
    alias(libs.plugins.koin.compiler)
    kotlin("kapt")
    kotlin("plugin.serialization") version "2.3.21"
}

val tag = latestGitTag
val mockDevicesFile = layout.projectDirectory.file("mock-devices.yaml")

android {
    namespace = "com.github.miwu"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.github.miwu"
        minSdk = 23
        targetSdk = 35
        versionName = tag
        versionCode = getVersionInt(tag)
        buildConfigField("boolean", "MOCK_MODE_AVAILABLE", "false")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            isDebuggable = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            applicationVariants.all {
                outputs.all {
                    if (name.contains("release")) {
                        (this as BaseVariantOutputImpl).outputFileName =
                            "$name-$versionName-$versionCode.apk"
                    }
                }
            }
        }
        debug {
            isMinifyEnabled = false
            isShrinkResources = false
            isDebuggable = true
            buildConfigField("boolean", "MOCK_MODE_AVAILABLE", "true")
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-DEV"
        }
    }
    buildFeatures {
        buildConfig = true
        dataBinding = true
        viewBinding = true
    }
    sourceSets.getByName("androidTest").assets.srcDir("schemas")
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("miwu.mock.enabled", "true")
    arg("miwu.mock.filePath", mockDevicesFile.asFile.absolutePath)
}

tasks.matching { it.name.startsWith("ksp") }.configureEach {
    inputs.file(mockDevicesFile)
}

dependencies {
    ksp(project(":miwu-support-processor"))
    ksp(libs.glide.compiler)


    implementation(kotlin("reflect"))


    implementation(project(":miwu-android"))
    implementation(project(":miwu-support"))
    implementation(project(":miwu-support-annotation"))
    implementation(project(":miot-api"))
    implementation(project(":miot-api-common"))
    implementation(project(":miot-api-impl"))
    implementation(project(":miwu-dispatchers"))


    implementation(libs.glide)


    implementation(libs.kndroidx.core)
    implementation(libs.kndroidx.databinding)
    implementation(libs.kndroidx.recycler.databinding)
    implementation(libs.kndroidx.wear.recycler)
    implementation(libs.kndroidx.wear.tile)


    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.room.ktx)
    implementation(libs.androidx.room.runtime)


    ksp(libs.androidx.lifecycle.compiler)
    implementation(libs.androidx.lifecycle.common.java8)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.livedata.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.savedstate)


    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.swiperefreshlayout)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.gridlayout)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.datastore)


    implementation(libs.androidx.wear)
    implementation(libs.androidx.wear.tiles)
    implementation(libs.androidx.wear.protolayout)
    implementation(libs.androidx.wear.protolayout.material)
    implementation(libs.androidx.wear.protolayout.expression)
    implementation(libs.androidx.concurrent.futures)
    implementation(libs.androidx.wear.tiles.tooling.preview)
    implementation(libs.androidx.wear.tooling.preview)
    debugImplementation(libs.androidx.wear.tiles.tooling)

    implementation(libs.google.guava)
    implementation(libs.google.horologist.compose.tools)
    implementation(libs.google.horologist.tiles)
    implementation(libs.google.material)
    implementation(libs.google.flexbox)


    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)


    implementation(platform(libs.koin.bom))
    implementation(libs.koin.core)
    implementation(libs.koin.core.viewmodel)
    implementation(libs.koin.android)
    implementation(libs.koin.android.compat)
    implementation(libs.koin.annotations)


    implementation(libs.logback.android)
    implementation(libs.slf4j.api)
    implementation(libs.alexzhirkevich.custom.qr.generator)
    implementation(libs.squareup.okio)
    implementation(libs.resultat)


    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)


    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.androidx.test.runner)
}

afterEvaluate {
    tasks.named("kspDebugKotlin") {
        dependsOn("dataBindingGenBaseClassesDebug")
    }
    tasks.named("kspReleaseKotlin") {
        dependsOn("dataBindingGenBaseClassesRelease")
    }
}
