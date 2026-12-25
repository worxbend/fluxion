// Linux launcher (LWJGL3) for amd64 and arm64, plus the capture mode.
plugins {
    application
}

configurations.all {
    resolutionStrategy.eachDependency {
        if (requested.group == "org.lwjgl") useVersion(libs.versions.lwjgl.get())
    }
}

dependencies {
    implementation(project(":client"))
    implementation(libs.gdx.lwjgl3)
    runtimeOnly(variantOf(libs.gdx.platform) { classifier("natives-desktop") })
}

application {
    mainClass = "io.worxbend.lodeember.desktop.DesktopLauncher"
    applicationName = "lode-and-ember"
    applicationDefaultJvmArgs = listOf(
        "--enable-native-access=ALL-UNNAMED",
        "--sun-misc-unsafe-memory-access=allow",
        "-Xms512m", "-Xmx1g", "-XX:+UseZGC",
    )
}

tasks.named<JavaExec>("run") { workingDir = rootDir }
