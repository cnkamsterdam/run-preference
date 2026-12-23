import org.jetbrains.intellij.platform.gradle.TestFrameworkType
import org.jetbrains.intellij.platform.gradle.tasks.VerifyPluginTask.FailureLevel

plugins {
    id("org.jetbrains.kotlin.jvm") version "2.4.10"
    id("org.jetbrains.intellij.platform") version "2.20.1"
}

group = "com.cnkamsterdam.runpreference"
version = providers.gradleProperty("pluginVersion").get()

val localIde = file(providers.gradleProperty("localIdePath").get())

kotlin {
    jvmToolchain(25)
}

repositories {
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

dependencies {
    intellijPlatform {
        // "./gradlew test -PlocalIde" runs the tests on the installed IDE instead of the oldest supported one.
        if (providers.gradleProperty("localIde").isPresent) {
            local(localIde)
        } else {
            intellijIdea(providers.gradleProperty("platformVersion"))
        }
        testFramework(TestFrameworkType.Platform)
        pluginVerifier()
    }
    testImplementation("junit:junit:4.13.2")
}

intellijPlatform {
    pluginConfiguration {
        ideaVersion {
            sinceBuild = providers.gradleProperty("sinceBuild")
        }
    }
    pluginVerification {
        // Two internal APIs have no public alternative: looking up the overridden run widget, and recognizing
        // configurations that are delegated to a build tool. Check the verifier's report after IDE upgrades.
        failureLevel = listOf(
            FailureLevel.COMPATIBILITY_PROBLEMS,
            FailureLevel.MISSING_DEPENDENCIES,
            FailureLevel.INVALID_PLUGIN,
        )
        ides {
            current()
            if (localIde.exists()) local(localIde)
        }
    }
}

if (localIde.exists()) {
    intellijPlatformTesting.runIde.register("runLocalIde") { localPath = localIde }
}

/** Writes the file that tells installed copies of the plugin about this version. Each GitHub release contains it. */
tasks.register("updatePluginsXml") {
    val version = version.toString()
    val sinceBuild = providers.gradleProperty("sinceBuild").get()
    val file = layout.buildDirectory.file("distributions/updatePlugins.xml")
    inputs.properties("version" to version, "sinceBuild" to sinceBuild)
    outputs.file(file)
    doLast {
        file.get().asFile.writeText(
            """
            <plugins>
                <plugin id="com.cnkamsterdam.runpreference" version="$version"
                        url="https://github.com/cnkamsterdam/run-preference/releases/download/v$version/run-preference-$version.zip">
                    <name>Run Preference</name>
                    <vendor>C&amp;K Amsterdam</vendor>
                    <idea-version since-build="$sinceBuild"/>
                </plugin>
            </plugins>
            """.trimIndent() + "\n",
        )
    }
}
