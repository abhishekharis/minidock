plugins {
    id("org.springframework.boot") version "3.5.16" apply false
    id("io.spring.dependency-management") version "1.1.7" apply false
}

allprojects {
    group = "com.coolstuff.minidock"
    version = "0.1.0-SNAPSHOT"

    repositories {
        mavenCentral()
    }
}

subprojects {
    apply(plugin = "java")

    // Target Java 21 per the plan's tech stack, even though the host JDK may be newer.
    // The foojay resolver (declared in settings.gradle.kts) lets Gradle auto-provision
    // a JDK 21 toolchain if one isn't already installed on this machine.
    configure<JavaPluginExtension> {
        toolchain {
            languageVersion.set(JavaLanguageVersion.of(21))
        }
    }

    tasks.withType<Test> {
        useJUnitPlatform()
    }
}
