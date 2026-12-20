plugins {
    kotlin("jvm")
    alias(libs.plugins.ksp)
    id("miwu-publish")
}

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

kotlin {
    jvmToolchain(21)
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21
    }
    sourceSets.main {
        kotlin.srcDir("build/generated/ksp/main/kotlin/")
    }
}

ksp {
    arg("miwu.spec.enabled", "true")
    arg("miwu.icon.enabled", "true")
    arg("miwu.icon.filePath", "$projectDir/icons.txt")
}

dependencies {
    ksp(project(":miwu-support-processor"))
    api(project(":miot-api-common"))
    implementation(project(":miwu-support-annotation"))
    implementation(project(":miot-api"))
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.squareup.okio)
    api(libs.kotlinx.coroutines.core)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}

tasks.register<JavaExec>("deviceCoverage") {
    group = "verification"
    description = "按本地 MIoT 实例检查设备注册、组件绑定与可读写能力"
    dependsOn(tasks.testClasses)
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("miwu.widget.DeviceCoverageKt")
    val samples = providers.gradleProperty("miwu.spec.samples")
    val report = layout.buildDirectory.file("reports/device-coverage.tsv")
    doFirst {
        require(samples.isPresent) { "请用 -Pmiwu.spec.samples 指定存放公开实例 JSON 的目录" }
        args(samples.get(), report.get().asFile.absolutePath)
    }
}

miwuPublishing {
    name = "MiWu Support"
    group = "io.github.sky130.miwu"
    artifactId = "miwu-support"
    version = autoVersion()
    description = "Core widget system and device management for MiWu"
    inceptionYear = "2026"
}
