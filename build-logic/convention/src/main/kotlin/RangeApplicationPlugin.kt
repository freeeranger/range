import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.variant.ApplicationAndroidComponentsExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

class RangeApplicationPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("com.android.application")

        extensions.configure<ApplicationExtension> {
            configureRangeAndroid(this)
            defaultConfig.targetSdk = RangeSdk.TARGET

            // The release key, from ~/.gradle/gradle.properties on a machine that has it and from a
            // secret in CI. Without it (F-Droid signs with its own key) release builds use the
            // debug key, so they still install for testing.
            val release = providers.gradleProperty("range.signing.storeFile").orNull?.let { store ->
                signingConfigs.create("range") {
                    storeFile = file(store)
                    storePassword = providers.gradleProperty("range.signing.storePassword").get()
                    keyAlias = providers.gradleProperty("range.signing.keyAlias").get()
                    keyPassword = providers.gradleProperty("range.signing.keyPassword").get()
                }
            }

            buildTypes.getByName("release") {
                isMinifyEnabled = true
                isShrinkResources = true
                proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
                signingConfig = release ?: signingConfigs.getByName("debug")
            }

            // Lists the app's languages for Android's per-app language setting, and drops the
            // dozens of translations AndroidX libraries carry for languages Range doesn't support.
            // Each app needs res/resources.properties naming its default language.
            androidResources.generateLocaleConfig = true
            androidResources.localeFilters += listOf("en", "sv")

            // F-Droid rejects the encrypted dependency blob Google adds for the Play Store.
            dependenciesInfo {
                includeInApk = false
                includeInBundle = false
            }
        }

        configureRangeVersion()
    }
}

/**
 * Every build's version code is the number of commits on main it was built from, so each
 * nightly is newer than the last and newer than the release it follows, and a release and the
 * nightly from the same commit match. The version name is the app's own (`versionName` in its
 * build file), with `-nightly.<code>` added for nightly builds (`-Prange.channel=nightly`);
 * a release build can set it outright (`-Prange.versionName=1.2.0`, from its tag).
 */
private fun Project.configureRangeVersion() {
    val commits = providers.exec {
        commandLine("git", "rev-list", "--count", "HEAD")
        isIgnoreExitValue = true
    }.standardOutput.asText.map { it.trim().toIntOrNull() ?: 1 }
    val code = providers.gradleProperty("range.versionCode").map { it.toInt() }.orElse(commits)
    val name = providers.gradleProperty("range.versionName")
    val nightly = providers.gradleProperty("range.channel").map { it == "nightly" }.orElse(false)

    extensions.configure<ApplicationAndroidComponentsExtension> {
        onVariants { variant ->
            variant.outputs.forEach { output ->
                val base = output.versionName.orNull.orEmpty()
                output.versionCode.set(code)
                output.versionName.set(name.orElse(code.zip(nightly) { c, n -> if (n) "$base-nightly.$c" else base }))
            }
        }
    }
}
