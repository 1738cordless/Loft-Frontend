import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

fun propertiesFrom(name: String): Properties? =
    rootProject.file(name).takeIf { it.exists() }?.let { file ->
        Properties().apply { file.inputStream().use(::load) }
    }

val versionProps = propertiesFrom("version.properties")!!
val versionLabel: String = versionProps.getProperty("name")
val buildNumber: Int = (findProperty("loft.build") as String?)?.toInt()
    ?: versionProps.getProperty("build").toInt()

require(buildNumber in 1..99) { "Raise the version name: build $buildNumber would overlap the next version" }

// 0.1.0 build 1 -> 10001. Always rises, so Android always accepts the next build as an update.
val versionNumber: Int = versionLabel.split(".").map(String::toInt)
    .let { (major, minor, patch) -> major * 1_000_000 + minor * 10_000 + patch * 100 + buildNumber }

val keystoreProps = propertiesFrom("keystore.properties")

// Tests can point the updater at a local server; shipped builds always use GitHub.
val updateFeed = findProperty("loft.updateFeed") as String?
    ?: "https://api.github.com/repos/1738cordless/Loft-Frontend/releases"

android {
    namespace = "dev.cordless.loft"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "dev.cordless.loft"
        minSdk = 30
        targetSdk = 36
        versionCode = versionNumber
        versionName = "$versionLabel ($buildNumber)"
        buildConfigField("String", "UPDATE_FEED", "\"$updateFeed\"")
        buildConfigField("String", "UPDATE_CHANNEL", "\"stable\"")
        buildConfigField("boolean", "DEV_TOOLS", "false")
        manifestPlaceholders["cleartext"] = updateFeed.startsWith("http://").toString()
    }

    signingConfigs {
        // One permanent key for every build. A build signed with any other key cannot update Loft.
        if (keystoreProps != null) {
            create("loft") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        val loftKey = signingConfigs.findByName("loft")
        debug {
            applicationIdSuffix = ".dev"
            loftKey?.let { signingConfig = it }
            resValue("string", "app_name", "Loft Dev")
            buildConfigField("String", "UPDATE_CHANNEL", "\"dev\"")
            buildConfigField("boolean", "DEV_TOOLS", "true")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = loftKey
            resValue("string", "app_name", "Loft Frontend")
        }
        // What gets published while Loft is in development: "Loft Dev", at full release speed.
        create("preview") {
            initWith(getByName("release"))
            applicationIdSuffix = ".dev"
            matchingFallbacks += "release"
            resValue("string", "app_name", "Loft Dev")
            buildConfigField("String", "UPDATE_CHANNEL", "\"dev\"")
            buildConfigField("boolean", "DEV_TOOLS", "true")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions.unitTests.isReturnDefaultValues = true
    packaging.resources.excludes += setOf("META-INF/{AL2.0,LGPL2.1}", "META-INF/*.version")
    lint {
        abortOnError = true
        checkReleaseBuilds = false
        // API 37 is not installed on the build machine yet; library versions are pinned to match.
        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion", "OldTargetApi")
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        optIn.add("kotlinx.coroutines.ExperimentalCoroutinesApi")
    }
}

dependencies {
    implementation(libs.androidx.core)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.androidx.datastore)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.animation)
    implementation(libs.coroutines.android)
    implementation(libs.serialization.json)
    implementation(libs.coil.compose)
    implementation(libs.coil.gif)
    implementation(libs.okhttp)

    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
}
