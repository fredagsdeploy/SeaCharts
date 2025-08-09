import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.composeHotReload)
    alias(libs.plugins.serialization)
}

kotlin {
    androidTarget {
        @OptIn(ExperimentalKotlinGradlePluginApi::class)
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_11)
        }
    }
    
    jvm()
    
    sourceSets {
        val commonMain by getting {
            // Bundle charts and generated index for desktop/JVM resources
            resources.srcDir(rootProject.file("charts"))
            resources.srcDir(layout.buildDirectory.dir("generated/chartsIndex"))
        }
        androidMain.dependencies {
            implementation(compose.preview)
            implementation(libs.androidx.activity.compose)
            implementation("mil.nga.geopackage:geopackage-android:6.7.4")
        }
        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            implementation(compose.components.resources)
            implementation(compose.components.uiToolingPreview)
            implementation(libs.androidx.lifecycle.viewmodelCompose)
            implementation(libs.androidx.lifecycle.runtimeCompose)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
        jvmMain.dependencies {
            implementation(compose.desktop.currentOs)
            implementation(libs.kotlinx.coroutinesSwing)
            implementation("mil.nga.geopackage:geopackage:6.6.5")
            implementation("org.xerial:sqlite-jdbc:3.46.0.1")
        }
    }
}

android {
    namespace = "dev.fredag.chart"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "dev.fredag.chart"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 1
        versionName = "1.0"
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    // Include generated charts assets
    sourceSets {
        getByName("main") {
            assets.srcDirs(layout.buildDirectory.dir("generated/androidAssets"))
        }
    }
    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    debugImplementation(compose.uiTooling)
}

compose.desktop {
    application {
        mainClass = "dev.fredag.chart.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "dev.fredag.chart"
            packageVersion = "1.0.0"
        }
    }
}

// Copy charts into Android assets at build time
val generateChartsIndex by tasks.registering {
    val inputDir = rootProject.file("charts")
    val outputDir = layout.buildDirectory.dir("generated/chartsIndex")
    outputs.dir(outputDir)
    doLast {
        val outDir = outputDir.get().asFile
        outDir.mkdirs()
        val outFile = outDir.resolve("charts-index.txt")
        val names = inputDir.listFiles { file ->
            file.isFile && (file.extension.equals("json", ignoreCase = true) || file.extension.equals("gpkg", ignoreCase = true))
        }?.map { it.name }?.sorted() ?: emptyList()
        outFile.writeText(names.joinToString("\n"))
    }
}

val copyChartsToAndroidAssets by tasks.registering(Copy::class) {
    dependsOn(generateChartsIndex)
    from(rootProject.file("charts"))
    from(layout.buildDirectory.dir("generated/chartsIndex"))
    into(layout.buildDirectory.dir("generated/androidAssets/charts"))
}

afterEvaluate {
    tasks.matching { it.name.startsWith("merge") && it.name.endsWith("Assets") }
        .configureEach { dependsOn(copyChartsToAndroidAssets) }
    // Ensure index exists for desktop/common resources as well
    tasks.matching { it.name == "copyNonXmlValueResourcesForCommonMain" }
        .configureEach { dependsOn(generateChartsIndex) }
}


