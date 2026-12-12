import com.android.build.api.dsl.LibraryExtension
import com.android.build.api.variant.LibraryAndroidComponentsExtension
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.publish.maven.MavenPublication
import org.gradle.plugins.signing.SigningExtension

plugins {
    id("com.android.library") version "9.4.1" apply false
    id("com.android.application") version "9.4.1" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
}
abstract class PrepareLegalResources : DefaultTask() {
    @get:Input abstract val moduleName: Property<String>
    @get:InputFiles @get:PathSensitive(PathSensitivity.NONE)
    abstract val legalFiles: ConfigurableFileCollection
    @get:OutputDirectory abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun prepare() {
        val output = outputDirectory.get().asFile
        output.deleteRecursively()
        val target = output.resolve("META-INF/vitreo/${moduleName.get()}")
        target.mkdirs()
        legalFiles.forEach { source ->
            val destination = if (source.extension == "txt") target.resolve("licenses/${source.name}")
                else target.resolve(source.name)
            destination.parentFile.mkdirs()
            source.copyTo(destination, overwrite = true)
        }
    }
}

allprojects {
    group = providers.gradleProperty("GROUP").get()
    version = providers.gradleProperty("VERSION_NAME").get()
}

subprojects {
    plugins.withId("com.android.library") {
        apply(plugin = "maven-publish")
        apply(plugin = "signing")
        // Vitreo publishes the Glasmio modules under its own artifact names; source directories keep upstream names.
        val artifactName = project.name.replaceFirst("glasmio-", "vitreo-")
        val legalResources = tasks.register<PrepareLegalResources>("prepareLegalResources") {
            moduleName.set(artifactName)
            legalFiles.from(rootProject.file("LICENSE"), rootProject.file("THIRD_PARTY_NOTICES.md"), rootProject.file("licenses/Apache-2.0.txt"))
            outputDirectory.set(layout.buildDirectory.dir("generated/legal-resources"))
        }
        configure<LibraryAndroidComponentsExtension> {
            onVariants(selector().all()) { variant ->
                variant.sources.resources?.addGeneratedSourceDirectory(
                    legalResources, PrepareLegalResources::outputDirectory,
                )
            }
        }
        tasks.withType<Jar>().configureEach {
            if (name == "sourceReleaseJar") {
                from(legalResources)
                if (project.name == "glasmio-glass") {
                    from("src/main/cpp") { into("native") }
                }
            }
        }
        configure<LibraryExtension> {
            compileSdk { version = release(37) { minorApiLevel = 1 } }
            defaultConfig { minSdk = 31; testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner" }
            compileOptions {
                sourceCompatibility = JavaVersion.VERSION_21
                targetCompatibility = JavaVersion.VERSION_21
            }
            buildFeatures { compose = true }
            buildTypes {
                create("demo") {
                    initWith(getByName("release"))
                    matchingFallbacks += "release"
                }
            }
            publishing { singleVariant("release") { withSourcesJar(); withJavadocJar() } }
            lint { abortOnError = true; checkReleaseBuilds = true }
        }
        afterEvaluate {
            configure<PublishingExtension> {
                publications {
                    create<MavenPublication>("release") {
                        from(components["release"])
                        artifactId = artifactName
                        pom {
                            name.set(artifactName)
                            description.set("Vitreo: iOS-inspired Jetpack Compose components and Liquid Glass rendering, based on Glasmio by NEORUAA")
                            url.set("https://github.com/henryz78/Glasmio")
                            licenses { license { name.set("Apache License, Version 2.0"); url.set("https://www.apache.org/licenses/LICENSE-2.0.txt") } }
                            developers { developer { id.set("henryz78"); name.set("henryz78"); url.set("https://github.com/henryz78") } }
                            scm { url.set("https://github.com/henryz78/Glasmio"); connection.set("scm:git:https://github.com/henryz78/Glasmio.git"); developerConnection.set("scm:git:ssh://git@github.com/henryz78/Glasmio.git") }
                        }
                    }
                }
                repositories { maven { name = "staging"; url = rootProject.layout.buildDirectory.dir("maven").get().asFile.toURI() } }
            }
            configure<SigningExtension> {
                val key = providers.environmentVariable("MAVEN_SIGNING_KEY").orNull
                if (key != null) {
                    useInMemoryPgpKeys(key, providers.environmentVariable("MAVEN_SIGNING_PASSWORD").orNull)
                    sign(project.extensions.getByType<PublishingExtension>().publications)
                }
            }
        }

    }
}
