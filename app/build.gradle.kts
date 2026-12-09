import java.util.Properties
import java.util.Base64
import java.net.URI
import com.android.build.api.artifact.SingleArtifact

abstract class VerifyReleaseManifest : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val manifestFile: RegularFileProperty

    @TaskAction
    fun verify() {
        val factory = javax.xml.parsers.DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
        }
        val application = factory.newDocumentBuilder().parse(manifestFile.get().asFile)
            .getElementsByTagName("application").item(0) as org.w3c.dom.Element
        check(application.getAttributeNS("http://schemas.android.com/apk/res/android", "debuggable") != "true") {
            "Release manifest must not enable debugging"
        }
        check(application.getAttributeNS("http://schemas.android.com/apk/res/android", "usesCleartextTraffic") == "false") {
            "Release manifest must explicitly disable cleartext traffic"
        }
    }
}

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

/**
 * Backend configuration from local.properties, which is gitignored.
 * See supabase.properties.template for what each value is and which ones are safe here.
 *
 * Missing values become empty strings rather than failing the build, so the project still
 * compiles on a fresh clone. The app checks them at startup and says what is missing.
 */
val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

fun config(key: String): String = localProperties.getProperty(key).orEmpty()

/**
 * Room writes one JSON file per schema version here, and they are committed.
 *
 * Required now that the database uses real migrations rather than destructive fallback: a
 * migration can only be tested against the schema it starts from, so the old versions have to
 * be kept somewhere. Room also uses them to fail the build when an entity changes without a
 * version bump, which is the mistake this catches earliest.
 */
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

// Secrets live only in the ignored root keystore.properties file.
val releaseKeystoreProperties = Properties().apply {
    val propertiesFile = rootProject.file("keystore.properties")
    if (propertiesFile.exists()) propertiesFile.inputStream().use { load(it) }
}

android {
    namespace = "com.example.stressguard"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.stressguard.mobile"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "SUPABASE_URL", "\"${config("supabase.url")}\"")
        buildConfigField("String", "SUPABASE_PUBLISHABLE_KEY", "\"${config("supabase.publishableKey")}\"")
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"${config("supabase.googleWebClientId")}\"")
    }

    buildFeatures {
        buildConfig = true
    }

    // Room's exported schema JSON, so MigrationTestHelper can open a database at an older
    // version and run the real migration against it. Without this on the test classpath a
    // migration can only be verified by hand on a device.
    sourceSets.getByName("androidTest").assets.srcDir(layout.projectDirectory.dir("schemas"))
    sourceSets.getByName("main").java.srcDir(rootProject.file("shared/src/main/java"))
    if (providers.gradleProperty("securityTestBuild").orNull == "true") {
        sourceSets.getByName("debug").java.srcDir("src/securityTest/java")
        sourceSets.getByName("debug").manifest.srcFile("src/securityTest/AndroidManifest.xml")
    }

    signingConfigs {
        create("release") {
            if (releaseKeystoreProperties.isNotEmpty()) {
                storeFile = rootProject.file(releaseKeystoreProperties.getProperty("storeFile"))
                storePassword = releaseKeystoreProperties.getProperty("storePassword")
                keyAlias = releaseKeystoreProperties.getProperty("keyAlias")
                keyPassword = releaseKeystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            // Device security tests must not touch the installed user's sessions or health data.
            if (providers.gradleProperty("securityTestBuild").orNull == "true") {
                applicationIdSuffix = ".securitytest"
            }
        }
        release {
            signingConfig = signingConfigs.getByName("release")
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
}

androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        val verifyManifest = tasks.register<VerifyReleaseManifest>("verifyReleaseManifest") {
            manifestFile.set(variant.artifacts.get(SingleArtifact.MERGED_MANIFEST))
        }
        tasks.matching { it.name == "assembleRelease" || it.name == "bundleRelease" }.configureEach {
            dependsOn(verifyManifest)
        }
    }
}

dependencies {

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.activity)
    implementation(libs.androidx.constraintlayout)
    implementation("com.google.android.gms:play-services-wearable:18.1.0")
    implementation("androidx.health.connect:connect-client:1.1.0-alpha07")
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.23.2")

    // Supabase: auth today, postgrest for profiles and stress history next.
    implementation(platform(libs.supabase.bom))
    implementation(libs.supabase.auth)
    implementation(libs.supabase.postgrest)
    implementation(libs.supabase.functions)
    implementation(libs.ktor.client.okhttp)

    // Google sign-in through Credential Manager, which replaces the deprecated
    // GoogleSignInClient from play-services-auth.
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services)
    implementation(libs.googleid)

    implementation(libs.kotlinx.coroutines.android)

    // Room: local history. The alert path and the latency figures must survive with no
    // network, so this is the durable store; Supabase syncs from it later.
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // WorkManager: drains the local queues to Supabase. Deliberately outside the alert path --
    // plan §4 and §25 both require that detection never waits on the network.
    implementation(libs.androidx.work.runtime.ktx)

    // Charts for the trends screen, plan §17.
    implementation(libs.mpandroidchart)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    // Real org.json for unit tests: the one bundled in android.jar is a stub that throws,
    // so tests that read the model manifest need an actual implementation on the classpath.
    testImplementation("org.json:json:20240303")
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.kotlinx.coroutines.test)
}

val verifyReleaseSigning by tasks.registering {
    doLast {
        val backend = URI(config("supabase.url"))
        check(backend.scheme == "https" && !backend.host.isNullOrBlank() &&
            backend.host !in listOf("localhost", "127.0.0.1", "10.0.2.2", "::1")) {
            "Release backend must use a non-local HTTPS endpoint"
        }
        val backendKey = config("supabase.publishableKey")
        check(backendKey.isNotBlank() && !backendKey.startsWith("sb_secret_")) {
            "Release requires a public Supabase client key"
        }
        if (backendKey.count { it == '.' } == 2) {
            val payload = String(Base64.getUrlDecoder().decode(backendKey.split('.')[1]))
            check(!payload.contains("service_role")) { "Never ship a Supabase service-role key" }
        }
        check(releaseKeystoreProperties.isNotEmpty()) { "Create root keystore.properties for release signing" }
        listOf("storeFile", "storePassword", "keyAlias", "keyPassword").forEach {
            check(!releaseKeystoreProperties.getProperty(it).isNullOrBlank()) { "Missing release signing property: $it" }
        }
        check(rootProject.file(releaseKeystoreProperties.getProperty("storeFile")).isFile) { "Release keystore is missing" }
    }
}
tasks.matching { it.name == "preReleaseBuild" }.configureEach { dependsOn(verifyReleaseSigning) }
