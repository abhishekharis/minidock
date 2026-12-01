plugins {
    application
}

dependencies {
    testImplementation("org.junit.jupiter:junit-jupiter:5.14.5")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

application {
    mainClass.set("com.coolstuff.minidock.cli.Main")
}
