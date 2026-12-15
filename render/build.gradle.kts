import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import javax.inject.Inject

plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.manedev.turfcontrol.render"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        minSdk = 26
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // I .filamat sono già compressi a modo loro: niente compressione aggiuntiva nell'APK.
    androidResources {
        noCompress += "filamat"
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    api(project(":core"))
    api(libs.filament.android)
}

/**
 * Compila i sorgenti .mat in .filamat con matc (strumento della release Filament).
 * Il percorso degli strumenti si imposta con la proprietà Gradle `filament.tools.dir`;
 * il default è <root>/.tools/filament, popolato da scripts/setup-filament-tools.sh.
 */
abstract class CompileMaterialsTask : DefaultTask() {
    @get:InputDirectory
    abstract val sourceDir: DirectoryProperty

    @get:Input
    abstract val matcPath: Property<String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @get:Inject
    abstract val execOps: ExecOperations

    @TaskAction
    fun compile() {
        val matc = File(matcPath.get())
        if (!matc.canExecute()) {
            throw GradleException(
                "matc non trovato in ${matc.path}. Esegui scripts/setup-filament-tools.sh " +
                    "oppure imposta filament.tools.dir in gradle.properties."
            )
        }
        val out = outputDir.get().asFile.resolve("materials")
        out.deleteRecursively()
        out.mkdirs()
        sourceDir.get().asFile.listFiles { f -> f.extension == "mat" }!!.sorted().forEach { src ->
            val dst = out.resolve(src.nameWithoutExtension + ".filamat")
            execOps.exec {
                commandLine(
                    matc.path,
                    "--platform", "mobile",
                    "--api", "opengl",
                    "--api", "vulkan",
                    "-o", dst.path,
                    src.path,
                )
            }
        }
    }
}

val filamentToolsDir = providers.gradleProperty("filament.tools.dir")
    .orElse(rootProject.layout.projectDirectory.dir(".tools/filament").asFile.path)

val compileMaterials = tasks.register<CompileMaterialsTask>("compileMaterials") {
    sourceDir.set(layout.projectDirectory.dir("src/main/materials"))
    matcPath.set(filamentToolsDir.map { "$it/bin/matc" })
    outputDir.set(layout.buildDirectory.dir("generated/filamat"))
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(compileMaterials, CompileMaterialsTask::outputDir)
    }
}
