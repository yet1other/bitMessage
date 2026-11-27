import org.gradle.api.artifacts.component.ProjectComponentIdentifier
import org.gradle.api.artifacts.result.ResolvedComponentResult
import org.gradle.api.artifacts.result.ResolvedDependencyResult
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.zip.ZipFile

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

val basePackage = providers.gradleProperty("app.basePackage").get()

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

dependencies {
    implementation(projects.sharedUI)
    implementation(projects.core.messaging)
    implementation(libs.androidx.activity.compose)
    // Raw mode (no Noise) exists only in debug builds (ADR-027); checkReleaseHasNoRawMode guards it.
    debugImplementation(projects.core.rawmode)
}

android {
    namespace = basePackage
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = basePackage
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        // fastlane passes the tag and the CI run number: -PappVersionName=1.2.3 -PappVersionCode=42
        versionCode = providers.gradleProperty("appVersionCode").orNull?.toIntOrNull() ?: 1
        versionName = providers.gradleProperty("appVersionName").orNull ?: "1.0"
    }
    signingConfigs {
        // Release signing comes only from the environment (CI, fastlane). Without KEYSTORE_PATH the release build
        // is unsigned, which is fine locally and is rejected by Play.
        create("release") {
            val keystorePath = System.getenv("KEYSTORE_PATH")
            if (!keystorePath.isNullOrBlank()) {
                storeFile = file(keystorePath)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            val releaseSigning = signingConfigs.getByName("release")
            if (releaseSigning.storeFile != null) {
                signingConfig = releaseSigning
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
}

// --- ADR-027: a release build never contains raw mode ------------------------------------------------------

/** Fails if the resolved release runtime classpath contains :core:rawmode. Runs before every release build. */
abstract class CheckNoRawModeOnClasspath : DefaultTask() {
    @get:Input abstract val components: ListProperty<String>

    @TaskAction
    fun check() {
        val raw = components.get().filter { it == ":core:rawmode" }
        if (raw.isNotEmpty()) throw GradleException("Release runtime classpath contains raw mode: $raw (ADR-027)")
    }
}

/** Project paths (":core:rawmode") for projects, display names for modules. */
fun ResolvedComponentResult.allComponentIds(seen: MutableSet<String> = mutableSetOf()): Set<String> {
    val key = (id as? ProjectComponentIdentifier)?.projectPath ?: id.displayName
    if (!seen.add(key)) return seen
    dependencies.filterIsInstance<ResolvedDependencyResult>().forEach { it.selected.allComponentIds(seen) }
    return seen
}

val checkReleaseHasNoRawMode = tasks.register<CheckNoRawModeOnClasspath>("checkReleaseHasNoRawMode") {
    group = "verification"
    description = "Fails if :core:rawmode is on the release runtime classpath (ADR-027)."
    components.set(
        configurations.named("releaseRuntimeClasspath").flatMap { config ->
            config.incoming.resolutionResult.rootComponent.map { it.allComponentIds().toList() }
        },
    )
}

/** Scans the classes of a built APK for the raw-mode package. */
abstract class VerifyApkHasNoRawMode : DefaultTask() {
    @get:InputDirectory abstract val apkDir: DirectoryProperty
    @get:Input abstract val forbiddenPath: Property<String>

    @TaskAction
    fun verify() {
        val apks = apkDir.get().asFile.walkTopDown().filter { it.extension == "apk" }.toList()
        if (apks.isEmpty()) throw GradleException("no release APK in ${apkDir.get()}")
        val needle = forbiddenPath.get().toByteArray()
        for (apk in apks) ZipFile(apk).use { zip ->
            zip.entries().asSequence().filter { it.name.endsWith(".dex") }.forEach { entry ->
                val bytes = zip.getInputStream(entry).readBytes()
                if (bytes.indexOf(needle) >= 0) {
                    throw GradleException("${apk.name}/${entry.name} contains ${forbiddenPath.get()} (ADR-027)")
                }
            }
        }
        logger.lifecycle("No raw mode in ${apks.joinToString { it.name }}")
    }

    private fun ByteArray.indexOf(needle: ByteArray): Int {
        outer@ for (i in 0..size - needle.size) {
            for (j in needle.indices) if (this[i + j] != needle[j]) continue@outer
            return i
        }
        return -1
    }
}

tasks.register<VerifyApkHasNoRawMode>("verifyReleaseApkHasNoRawMode") {
    group = "verification"
    description = "Builds the release APK and fails if its dex files contain the raw-mode package (ADR-027)."
    dependsOn("assembleRelease")
    apkDir.set(layout.buildDirectory.dir("outputs/apk/release"))
    forbiddenPath.set("L" + basePackage.replace('.', '/') + "/rawmode/")
}

tasks.matching { it.name == "preReleaseBuild" }.configureEach { dependsOn(checkReleaseHasNoRawMode) }
