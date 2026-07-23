import org.gradle.api.attributes.java.TargetJvmVersion

plugins {
    `java-library`
}

group = project.property("group") as String
version = project.property("version") as String

repositories {
    mavenCentral()
    // Spigot API snapshots
    maven("https://hub.spigotmc.org/nexus/content/repositories/snapshots/")
    // Paper API
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    // paper-api is provided by the consuming plugin at runtime — compile against it but don't bundle it
    compileOnly("io.papermc.paper:paper-api:26.1.2.build.+")

    // Gson is provided by the server at runtime (Paper bundles it); compile against it but don't bundle it
    compileOnly("com.google.code.gson:gson:2.11.0")

    // paper-api must be available at both test compile time and test runtime (integration tests
    // bootstrap MockBukkit). compileOnly is NOT inherited by test scopes in Gradle.
    testImplementation("io.papermc.paper:paper-api:26.1.2.build.+")

    // Test dependencies
    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
    testImplementation("org.mockito:mockito-core:5.11.0")
    testImplementation("org.mockito:mockito-junit-jupiter:5.11.0")
    testImplementation("org.mockbukkit.mockbukkit:mockbukkit-v26.1.2:4.113.1")
    // Gradle 9 no longer auto-includes the JUnit Platform launcher; add it explicitly.
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

// Emit Java 21 bytecode regardless of the JDK used to compile.
tasks.withType<JavaCompile> {
    options.release.set(21)
    options.encoding = "UTF-8"
}

// paper-api (and the MockBukkit test harness) are compiled for Java 25 but are
// NEVER bundled — the consuming plugin provides the API at runtime. Gradle 9's JVM ecosystem
// compatibility checks would otherwise refuse to resolve JVM-25 JARs for a JVM-17
// compile target. We override the TargetJvmVersion attribute on the two configurations
// that hold those provided/test JARs so resolution uses the running JDK version.
val runningJvm = Runtime.version().feature()
listOf(
    configurations.compileClasspath,
    configurations.testCompileClasspath,
    configurations.testRuntimeClasspath
).forEach { cfg ->
    cfg.configure {
        attributes {
            attribute(TargetJvmVersion.TARGET_JVM_VERSION_ATTRIBUTE, runningJvm)
        }
    }
}

// Tests: JUnit Platform + the --add-opens flags required by MockBukkit v4 + ByteBuddy
// on Java 16+ where ClassLoader.defineClass is restricted.
tasks.test {
    useJUnitPlatform()
    jvmArgs(
        "-XX:+EnableDynamicAgentLoading",
        "--add-opens=java.base/java.lang=ALL-UNNAMED",
        "--add-opens=java.base/java.lang.reflect=ALL-UNNAMED"
    )
}
