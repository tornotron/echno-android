import com.android.build.api.variant.BuildConfigField
import java.net.URI
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ktlint)
}

// Machine-local overrides (git-ignored), e.g. to point the dev flavor at your laptop's LAN IP:
//   echno.dev.apiBaseUrl=http://192.168.1.20:8080/
//   echno.dev.authIssuer=http://192.168.1.20:8180/realms/echno-realm
val localProperties =
    Properties().apply {
        val file = rootProject.file("local.properties")
        if (file.exists()) file.inputStream().use(::load)
    }

fun local(key: String, default: String): String = localProperties.getProperty(key, default)

// A local.properties value as a Java string literal for buildConfigField. Backslashes are
// escaped before quotes so a stray `"` or `\` cannot break the generated BuildConfig.java.
fun localJavaString(key: String, default: String): String = "\"" + local(key, default).replace("\\", "\\\\").replace("\"", "\\\"") + "\""

// Release signing comes only from the environment, so no key or password ever lives in the
// repository. CI sets these from repository secrets (.github/workflows/release-apk.yml). Without
// ECHNO_SIGNING_STORE_FILE a release build stays unsigned, as the pull request checks expect.
fun env(name: String): String? = providers.environmentVariable(name).orNull?.takeIf { it.isNotBlank() }

fun requiredEnv(name: String): String = env(name) ?: error("$name must be set when ECHNO_SIGNING_STORE_FILE is set")

val releaseStoreFile = env("ECHNO_SIGNING_STORE_FILE")

// CI stamps each build so the next one installs over the last: the version code from the run
// number, the version name from the tag. Local builds keep the defaults in defaultConfig.
val ciVersionCode = env("ECHNO_VERSION_CODE")?.toInt()
val ciVersionName = env("ECHNO_VERSION_NAME")

android {
    namespace = "org.echno"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "org.echno"
        minSdk = 28
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // The public client registered in Keycloak (local-docs/keycloak-setup.md). The redirect URI
        // depends on the application id, so it is added per variant in androidComponents below.
        buildConfigField("String", "AUTH_CLIENT_ID", "\"echno-android-client\"")
    }

    flavorDimensions += "environment"
    productFlavors {
        create("dev") {
            dimension = "environment"
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
            // 10.0.2.2 is how the Android emulator reaches localhost on your computer.
            buildConfigField("String", "API_BASE_URL", localJavaString("echno.dev.apiBaseUrl", "http://10.0.2.2:8080/"))
            buildConfigField(
                "String",
                "AUTH_ISSUER",
                localJavaString("echno.dev.authIssuer", "http://10.0.2.2:8180/realms/echno-realm")
            )
        }
        create("staging") {
            dimension = "environment"
            applicationIdSuffix = ".staging"
            versionNameSuffix = "-staging"
            // IITM staging deployment.
            buildConfigField("String", "API_BASE_URL", localJavaString("echno.staging.apiBaseUrl", "https://backend.echno.in/"))
            buildConfigField(
                "String",
                "AUTH_ISSUER",
                localJavaString("echno.staging.authIssuer", "https://auth.echno.in/realms/echno-realm")
            )
        }
        create("prod") {
            dimension = "environment"
            // TODO: no production deployment exists yet. The .invalid domain can never resolve,
            // so a prod build cannot silently talk to staging. Set the real URLs before release.
            buildConfigField("String", "API_BASE_URL", "\"https://backend.echno.invalid/\"")
            buildConfigField("String", "AUTH_ISSUER", "\"https://auth.echno.invalid/realms/echno-realm\"")
        }
    }

    signingConfigs {
        if (releaseStoreFile != null) {
            create("release") {
                storeFile = file(releaseStoreFile)
                storeType = "pkcs12"
                storePassword = requiredEnv("ECHNO_SIGNING_STORE_PASSWORD")
                keyAlias = requiredEnv("ECHNO_SIGNING_KEY_ALIAS")
                keyPassword = requiredEnv("ECHNO_SIGNING_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            optimization {
                enable = true
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        // Android classes in JVM unit tests (e.g. an Intent passed through a ViewModel) return
        // defaults instead of throwing "Method ... not mocked".
        unitTests.isReturnDefaultValues = true
    }
    lint {
        baseline = file("lint-baseline.xml")
        abortOnError = true
    }
}

// The dev flavor may talk plain HTTP, but only to the hosts it is configured for: the emulator's
// alias for this computer plus whatever host local.properties points the API and Keycloak at.
// Generating the file keeps that list in step with the overrides instead of hard-coding it.
abstract class GenerateDevNetworkSecurityConfig : DefaultTask() {
    @get:Input
    abstract val cleartextHosts: SetProperty<String>

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun generate() {
        val domains =
            cleartextHosts.get().sorted().joinToString("\n") { host ->
                """        <domain includeSubdomains="false">$host</domain>"""
            }
        val file = outputDirectory.file("xml/network_security_config.xml").get().asFile
        file.parentFile.mkdirs()
        file.writeText(
            """
            |<?xml version="1.0" encoding="utf-8"?>
            |<!-- Generated by :app:$name. Dev only: plain HTTP to the configured local hosts. -->
            |<network-security-config>
            |    <base-config cleartextTrafficPermitted="false" />
            |    <domain-config cleartextTrafficPermitted="true">
            |$domains
            |    </domain-config>
            |</network-security-config>
            |
            """.trimMargin()
        )
    }
}

// Only http:// overrides need the exception; an https:// one (e.g. pointing dev at staging) stays
// encrypted-only.
val devCleartextHosts =
    setOf("10.0.2.2", "localhost") +
        listOf(
            local("echno.dev.apiBaseUrl", "http://10.0.2.2:8080/"),
            local("echno.dev.authIssuer", "http://10.0.2.2:8180/realms/echno-realm")
        ).map(::URI).filter { it.scheme == "http" }.mapNotNull { it.host }

androidComponents {
    onVariants { variant ->
        variant.outputs.forEach { output ->
            ciVersionCode?.let { output.versionCode.set(it) }
            ciVersionName?.let { output.versionName.set(it) }
        }
        // Each build has its own application id (org.echno.dev, org.echno.staging, org.echno), so each
        // gets its own sign-in redirect and Android never asks which installed app should finish a login.
        // AppAuth's redirect activity registers for the appAuthRedirectScheme placeholder.
        variant.manifestPlaceholders.put("appAuthRedirectScheme", variant.applicationId)
        variant.buildConfigFields?.put(
            "AUTH_REDIRECT_URI",
            variant.applicationId.map { BuildConfigField("String", "\"$it:/oauth2redirect\"", null) }
        )
    }
    onVariants(selector().withFlavor("environment" to "dev")) { variant ->
        val task =
            tasks.register<GenerateDevNetworkSecurityConfig>(
                "generate${variant.name.replaceFirstChar(Char::uppercase)}NetworkSecurityConfig"
            ) {
                cleartextHosts.set(devCleartextHosts)
            }
        variant.sources.res?.addGeneratedSourceDirectory(task, GenerateDevNetworkSecurityConfig::outputDirectory)
    }
}

ktlint {
    android.set(true)
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material3.adaptive)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)

    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.kotlinx.serialization)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging.interceptor)

    implementation(libs.appauth)
    implementation(libs.androidx.datastore.preferences)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)

    implementation(libs.timber)

    // Attendance: the site photo is taken in the app, and the check-in carries the device's position.
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.play.services.location)
    implementation(libs.kotlinx.coroutines.play.services)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
