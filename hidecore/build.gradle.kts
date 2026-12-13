import javax.inject.Inject

// The facade of the engine (ADR-0001): the only thing the app calls, never the JNI. It ships the
// engine itself, hide-core compiled for Android by cargo-ndk from ../hide-android.
plugins {
    alias(libs.plugins.android.library)
}

val shippedAbis = listOf("arm64-v8a", "x86_64")
val minSdkVersion = 26

android {
    namespace = "uk.hideapp.hide.core"
    compileSdk = 36
    ndkVersion = libs.versions.ndk.get()

    defaultConfig {
        minSdk = minSdkVersion
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        consumerProguardFiles("consumer-rules.pro")
        ndk { abiFilters += shippedAbis }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        // As in the app (app/build.gradle.kts). ChromeOsAbiSupport cannot read shippedAbis, which
        // has x86_64; scripts/check-apk.sh checks the ABIs of the APK.
        disable += listOf("OldTargetApi", "GradleDependency", "AndroidGradlePluginVersion", "ChromeOsAbiSupport")
        warningsAsErrors = true
    }
}

/**
 * Compiles hide-android for each ABI the app ships, in release even for a debug build (the engine in
 * debug is too slow to open a photo), into a folder of jniLibs.
 */
abstract class CargoNdkBuild : DefaultTask() {
    @get:Inject abstract val exec: ExecOperations
    @get:Inject abstract val files: FileSystemOperations

    /** The crate: what is compiled, without its `target` folder. */
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: ConfigurableFileCollection

    @get:Internal abstract val crate: DirectoryProperty
    @get:Internal abstract val ndk: DirectoryProperty
    @get:Input abstract val abis: ListProperty<String>
    @get:Input abstract val platform: Property<Int>
    @get:OutputDirectory abstract val jniLibs: DirectoryProperty

    @TaskAction
    fun build() {
        files.delete { delete(jniLibs) }
        // The cargo of rustup, which reads the crate's rust-toolchain.toml, even when Gradle was not
        // started from a shell that has it in its PATH.
        val home = File(System.getProperty("user.home"), ".cargo/bin/cargo")
        exec.exec {
            workingDir = crate.get().asFile
            executable = if (home.canExecute()) home.path else "cargo"
            environment("ANDROID_NDK_HOME", ndk.get().asFile.path)
            args(
                listOf("ndk") + abis.get().flatMap { listOf("-t", it) } +
                    listOf("-P", platform.get().toString(), "-o", jniLibs.get().asFile.path, "build", "--release"),
            )
        }
    }
}

val crateDirectory = rootProject.layout.projectDirectory.dir("hide-android")
val cargoBuild = tasks.register<CargoNdkBuild>("cargoBuild") {
    crate = crateDirectory
    sources.from(fileTree(crateDirectory) { exclude("target/**") })
    ndk = androidComponents.sdkComponents.ndkDirectory
    abis = shippedAbis
    platform = minSdkVersion
    jniLibs = layout.buildDirectory.dir("rustJniLibs")
}

androidComponents.onVariants { variant ->
    variant.sources.jniLibs?.addGeneratedSourceDirectory(cargoBuild, CargoNdkBuild::jniLibs)
}

dependencies {
    implementation(libs.exifinterface)
    implementation(libs.annotation)

    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.zxing.core)
}
