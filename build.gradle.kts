import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    java
    application
    alias(libs.plugins.kotlin.jvm)
}

group = "ua.kpi.comsys"
version = "1.0.0"

repositories {
    mavenCentral()
}

val javaVersion = libs.versions.java.get().toInt()

// JDK Toolchain: і javac, і kotlinc працюють на JDK 25.
java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(javaVersion)
    }
}

kotlin {
    jvmToolchain(javaVersion)
    compilerOptions {
        // Байткод Kotlin-класів — Java 25 (class file major version 69).
        jvmTarget = JvmTarget.JVM_25
        // Порушення контракту JSpecify (@NullMarked/@Nullable) — помилка компіляції, а не попередження.
        freeCompilerArgs.add("-Xjspecify-annotations=strict")
    }
}

dependencies {
    implementation(libs.jspecify)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.jdk8)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release = javaVersion
    options.compilerArgs.add("-Xlint:all")
}

application {
    mainClass = "ua.kpi.comsys.java.HybridApp"
}

tasks.test {
    useJUnitPlatform()
    testLogging {
        events("passed", "skipped", "failed")
    }
}

// Перевірка версії байткоду Kotlin-класів: ./gradlew verifyBytecode
tasks.register("verifyBytecode") {
    group = "verification"
    description = "Checks that Kotlin classes are compiled to Java 25 bytecode (major version 69)."
    dependsOn(tasks.named("compileKotlin"))
    val classesDir = layout.buildDirectory.dir("classes/kotlin/main")
    doLast {
        val classFiles = classesDir.get().asFile.walkTopDown().filter { it.extension == "class" }.toList()
        check(classFiles.isNotEmpty()) { "No Kotlin classes found in ${classesDir.get()}" }
        classFiles.forEach { file ->
            val bytes = file.readBytes()
            val major = ((bytes[6].toInt() and 0xFF) shl 8) or (bytes[7].toInt() and 0xFF)
            check(major == 69) { "${file.name}: major version $major, expected 69" }
            println("${file.relativeTo(classesDir.get().asFile)}: major version: $major")
        }
    }
}
