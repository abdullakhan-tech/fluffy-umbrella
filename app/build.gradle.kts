import java.time.Duration

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    // alias(libs.plugins.ksp) // Unused after migrating durable data to Cloud Firestore
    alias(libs.plugins.google.services)
}

// Automatically provide a template configuration if google-services.json is absent locally
val googleServicesJson = file("google-services.json")
val googleServicesExample = file("google-services.json.example")
if (!googleServicesJson.exists() && googleServicesExample.exists()) {
    googleServicesExample.copyTo(googleServicesJson, overwrite = false)
}

// Release signing is supplied only through environment variables. Never store upload
// keystores or passwords in the repository, Gradle files, or generated resources.
val uploadKeystorePath = providers.environmentVariable("ANDROID_UPLOAD_KEYSTORE_PATH").orNull
val uploadKeystorePassword = providers.environmentVariable("ANDROID_UPLOAD_KEYSTORE_PASSWORD").orNull
val uploadKeyAlias = providers.environmentVariable("ANDROID_UPLOAD_KEY_ALIAS").orNull
val uploadKeyPassword = providers.environmentVariable("ANDROID_UPLOAD_KEY_PASSWORD").orNull
val uploadSigningInputs = listOf(
    uploadKeystorePath,
    uploadKeystorePassword,
    uploadKeyAlias,
    uploadKeyPassword
)
val hasAnyUploadSigningInput = uploadSigningInputs.any { !it.isNullOrBlank() }
val hasCompleteUploadSigningInputs = uploadSigningInputs.all { !it.isNullOrBlank() }

if (hasAnyUploadSigningInput && !hasCompleteUploadSigningInputs) {
    throw GradleException(
        "Release signing is partially configured. Set all ANDROID_UPLOAD_* variables or none of them."
    )
}

val uploadKeystoreFile = uploadKeystorePath
    ?.takeIf { it.isNotBlank() }
    ?.let { file(it) }

android {
    namespace = "com.example"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.aistudio.zaythar.zxtmkr"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "2.0.0"
    }

    signingConfigs {
        if (hasCompleteUploadSigningInputs) {
            create("playRelease") {
                storeFile = uploadKeystoreFile
                storePassword = uploadKeystorePassword
                keyAlias = uploadKeyAlias
                keyPassword = uploadKeyPassword
            }
        }
    }

    buildTypes {
        release {
            if (hasCompleteUploadSigningInputs) {
                signingConfig = signingConfigs.getByName("playRelease")
            }
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }
}

tasks.register("verifyPlayReleaseSigning") {
    group = "verification"
    description = "Fails unless a complete, readable Android upload keystore is configured."

    doLast {
        if (!hasCompleteUploadSigningInputs) {
            throw GradleException(
                "Play release signing is not configured. Supply ANDROID_UPLOAD_KEYSTORE_PATH, " +
                    "ANDROID_UPLOAD_KEYSTORE_PASSWORD, ANDROID_UPLOAD_KEY_ALIAS, and " +
                    "ANDROID_UPLOAD_KEY_PASSWORD through a protected environment."
            )
        }
        val configuredKeystore = uploadKeystoreFile
        if (configuredKeystore == null || !configuredKeystore.isFile || configuredKeystore.length() == 0L) {
            throw GradleException("ANDROID_UPLOAD_KEYSTORE_PATH does not point to a readable keystore file.")
        }
    }
}

tasks.withType<Test> {
    failFast = true
    timeout.set(Duration.ofMinutes(2))
    systemProperty(
        "skipFirebaseTests",
        System.getProperty("skipFirebaseTests") ?: System.getenv("SKIP_FIREBASE_TESTS") ?: "false"
    )
    val containerM2 = file("/home/appuser/.m2/repository")
    if (containerM2.exists() && System.getProperty("user.home") == "/root") {
        systemProperty("maven.repo.local", containerM2.absolutePath)
    }
    testLogging {
        events("passed", "failed", "skipped")
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)

    // Room dependencies commented out after migrating durable records to Cloud Firestore
    // implementation(libs.androidx.room.runtime)
    // implementation(libs.androidx.room.ktx)
    // ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.ai)
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.auth)
    implementation(libs.firebase.functions)
    implementation(libs.firebase.appcheck.playintegrity)
    implementation(libs.firebase.appcheck.debug)

    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services)
    implementation(libs.googleid)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.multiplatform.markdown.renderer)
    implementation(libs.multiplatform.markdown.renderer.m3)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.test.manifest)
}
