// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 The Plainphone authors
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val upload = System.getenv("PLAINPHONE_SOLO_UPLOAD")?.let { file(it) }
    ?.takeIf { it.isFile }?.let { f -> Properties().apply { f.inputStream().use { load(it) } } }

android {
    namespace = "org.plainphone.solo"
    compileSdk = 37
    defaultConfig {
        applicationId = "org.plainphone.solo"
        minSdk = 29
        targetSdk = 37
        versionCode = 10
        versionName = "0.1.9"
    }
    buildTypes {
        release {
            if (upload != null) {
                signingConfig = signingConfigs.create("upload") {
                    storeFile = file(upload.getProperty("storeFile"))
                    storePassword = upload.getProperty("storePassword")
                    keyAlias = upload.getProperty("keyAlias")
                    keyPassword = upload.getProperty("keyPassword")
                }
            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    androidResources.localeFilters += listOf("en", "da", "sv", "nb", "de", "fr")
    bundle.language.enableSplit = false
    buildFeatures {
        buildConfig = true
        compose = true
    }
    // Plain Kotlin that both small apps use.
    sourceSets["main"].kotlin.directories.add("../shared/src")
    testOptions.unitTests.isIncludeAndroidResources = true
}

val robolectricArtifacts = Properties().apply {
    val manifest = rootProject.layout.projectDirectory.file("gradle/robolectric.properties")
    load(providers.fileContents(manifest).asText.get().reader())
}
val robolectricVersion = requireNotNull(robolectricArtifacts.remove("robolectric"))
val robolectricSdkVersions = robolectricArtifacts.stringPropertyNames().sorted()
    .map(robolectricArtifacts::getProperty)
// Keep the restored cache available when clean and the tests run together.
val robolectricDependencyDir = rootProject.layout.projectDirectory.dir(".gradle/robolectric")
val prepareRobolectricSdks = tasks.register<Sync>("prepareRobolectricSdks") {
    // Separate configurations let Gradle resolve several versions of the same module.
    from(robolectricSdkVersions.map { version ->
        configurations.detachedConfiguration(
            project.dependencies.create("org.robolectric:android-all-instrumented:$version")
        ).apply { isTransitive = false }
    })
    into(robolectricDependencyDir)
}
val restoredRobolectricSdks = providers.environmentVariable("ROBOLECTRIC_SDK_CACHE_HIT").orNull == "true" &&
    robolectricSdkVersions.all { version ->
        robolectricDependencyDir.file("android-all-instrumented-$version.jar").asFile.isFile
    }

tasks.withType<Test>().configureEach {
    // Robolectric and Compose screenshot tests outgrow the 512 MB default test heap.
    maxHeapSize = "1536m"
    if (!restoredRobolectricSdks) dependsOn(prepareRobolectricSdks)
    inputs.dir(robolectricDependencyDir).withPropertyName("robolectricSdks")
    systemProperty("robolectric.offline", "true")
    systemProperty("robolectric.dependency.dir", robolectricDependencyDir.asFile.absolutePath)
}

dependencies {
    // Match the annotation version resolved by the other Android tests.
    constraints { testImplementation("com.google.code.findbugs:jsr305:3.0.2") }
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.activity:activity-compose:1.13.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:$robolectricVersion")
    testImplementation("androidx.test:core:1.7.0")
    testImplementation("com.google.truth:truth:1.4.5")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

// Inspect the merged application, before the instrumentation harness adds its own permissions.
androidComponents.onVariants { variant ->
    val manifest = variant.artifacts.get(com.android.build.api.artifact.SingleArtifact.MERGED_MANIFEST)
    tasks.withType<Test>().matching { it.name == "test${variant.name.replaceFirstChar { c -> c.uppercase() }}UnitTest" }
        .configureEach {
            inputs.file(manifest)
            systemProperty("solo.manifest", manifest.get().asFile.absolutePath)
        }
}
