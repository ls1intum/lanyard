plugins {
    java
    jacoco
    checkstyle
    alias(libs.plugins.spring.boot)
    alias(libs.plugins.spotless)
}

// The one Lanyard version. The web client and docs package.json files must match it (checkVersions), and a
// release tag vX.Y.Z must name it (publish.yml).
version = "0.1.0"

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}

repositories {
    mavenCentral()
}

val apiGenerator = configurations.create("apiGenerator")
val generatorJar = providers.gradleProperty("reactGeneratorJar")
val webClientDist = providers.gradleProperty("webClientDist")
// The image build has no .git folder and passes the commit; local and CI builds ask git.
val gitCommit = providers.gradleProperty("gitCommit")
    .orElse(providers.exec {
        commandLine("git", "rev-parse", "HEAD")
        isIgnoreExitValue = true
    }.standardOutput.asText.map { it.trim() })
    .map { it.ifBlank { "unknown" } }

springBoot {
    mainClass.set("de.tum.cit.aet.lanyard.LanyardApplication")
    buildInfo {
        // Without the build time, the output only changes with the commit, so Gradle can cache it.
        excludes.set(setOf("time"))
        properties { additional.put("commit", gitCommit) }
    }
}

dependencies {
    implementation(platform(org.springframework.boot.gradle.plugin.SpringBootPlugin.BOM_COORDINATES))
    implementation(platform(libs.jackson2.bom))
    constraints {
        // Keep the embedded Tomcat modules on the security patch release ahead of Spring Boot's BOM.
        val tomcatVersion = libs.versions.tomcat.get()
        implementation("org.apache.tomcat.embed:tomcat-embed-core:$tomcatVersion")
        implementation("org.apache.tomcat.embed:tomcat-embed-el:$tomcatVersion")
        implementation("org.apache.tomcat.embed:tomcat-embed-websocket:$tomcatVersion")
    }
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-oauth2-resource-server")
    implementation("org.springframework.boot:spring-boot-starter-mail")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation(libs.flyway.core)
    runtimeOnly(libs.flyway.postgres)
    runtimeOnly("org.postgresql:postgresql")
    implementation(libs.springdoc)
    implementation(libs.jsoup)
    implementation(libs.commonmark)

    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.testcontainers:testcontainers-postgresql")
    testImplementation(libs.archunit)
    testRuntimeOnly("com.h2database:h2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")

    apiGenerator(libs.openapi.generator)
    apiGenerator(files(generatorJar.map { file(it) }))
}

jacoco { toolVersion = libs.versions.jacoco.get() }

tasks.withType<JavaCompile>().configureEach {
    options.compilerArgs.addAll(listOf("-Xlint:all,-processing", "-Werror"))
}

tasks.test {
    useJUnitPlatform()
    systemProperty("lanyard.openapi.file", "../api/openapi.json")
    providers.environmentVariable("LANYARD_TEST_DATABASE").orNull?.let { inputs.property("testDatabase", it) }
    finalizedBy(tasks.jacocoTestReport)
}

tasks.jacocoTestReport {
    reports { xml.required.set(true) }
}

tasks.register<Test>("updateApi") {
    description = "Export the running server's OpenAPI document."
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform()
    filter.includeTestsMatching("*OpenApiDocumentTest")
    systemProperty("lanyard.openapi.file", "../api/openapi.json")
    systemProperty("lanyard.openapi.update", "true")
    outputs.upToDateWhen { false }
}

val generatedReactApi = layout.buildDirectory.dir("generated/react-api")
val generateReactApiSource = tasks.register<JavaExec>("generateReactApiSource") {
    val document = layout.projectDirectory.file("../api/openapi.json")
    val destination = generatedReactApi.get().asFile
    inputs.file(document)
    outputs.dir(destination)
    doFirst {
        require(file(generatorJar.get()).isFile) { "Use -PreactGeneratorJar to select the pinned TUM generator JAR." }
        destination.deleteRecursively()
    }
    classpath = apiGenerator
    mainClass.set("org.openapitools.codegen.OpenAPIGenerator")
    args("generate", "-g", "react-query", "-i", document.asFile.absolutePath,
        "-o", destination.absolutePath,
        "--global-property", "apiDocs=false,modelDocs=false,apiTests=false,modelTests=false",
        "--additional-properties", "hideGenerationTimestamp=true")
}

tasks.register<Sync>("generateApiClient") {
    description = "Generate the TypeScript client and React Query hooks."
    from(generateReactApiSource)
    into(layout.projectDirectory.dir("../client/src/api/generated"))
}

tasks.processResources {
    // The image build passes the web client's Vite output, so one JAR serves the user interface and the API.
    webClientDist.orNull?.let { dist ->
        inputs.dir(dist)
        from(dist) { into("static") }
    }
}

tasks.bootJar {
    archiveFileName.set("lanyard.jar")
}

// Formatting and style rules follow ls1intum/Artemis: Spotless with the Eclipse formatter fixes what it can
// (./gradlew spotlessApply), Checkstyle reports the rest. Both run in ./gradlew build.
spotless {
    java {
        target("src/main/java/**/*.java", "src/test/java/**/*.java")
        eclipse().configFile("config/spotless/lanyard-style.xml")
        importOrderFile("config/spotless/lanyard.importorder")
        removeUnusedImports()
        forbidWildcardImports()
        replaceRegex("Remove commented-out imports", "\\n// import .*?;.*", "")
        replaceRegex("Remove Javadoc tags without a description", "(?m)^ *\\* *@(?:param|throws|return) *\\w* *\\n", "")
        replaceRegex("Remove empty Javadoc and block comments", "/\\*+\\s*\\n(\\s*\\*\\s*\\n)*\\s*\\*+/\\s*\\n", "")
        trimTrailingWhitespace()
        endWithNewline()
    }
}

checkstyle {
    toolVersion = libs.versions.checkstyle.get()
    configFile = file("config/checkstyle/checkstyle.xml")
    maxErrors = 0
    maxWarnings = 0
}

// Test code needs no Javadoc, so it gets only the rules that apply to it.
tasks.checkstyleTest {
    configFile = file("config/checkstyle/checkstyle-test.xml")
}

val checkVersions = tasks.register("checkVersions") {
    description = "Fails when the web client or docs package.json version differs from the Gradle version."
    group = "verification"
    val expected = project.version.toString()
    val packages = listOf("../client/package.json", "../docs/package.json").map { layout.projectDirectory.file(it) }
    inputs.files(packages)
    inputs.property("version", expected)
    val marker = layout.buildDirectory.file("checkVersions/ok")
    outputs.file(marker)
    doLast {
        val pattern = Regex("\"version\"\\s*:\\s*\"([^\"]+)\"")
        val wrong = packages.map { it.asFile }.mapNotNull { file ->
            val found = pattern.find(file.readText())?.groupValues?.get(1)
            if (found == expected) null else "${file.parentFile.name}/package.json has ${found ?: "no version"}"
        }
        check(wrong.isEmpty()) { "Version $expected from build.gradle.kts differs: ${wrong.joinToString()}" }
        marker.get().asFile.apply { parentFile.mkdirs() }.writeText(expected)
    }
}

tasks.check { dependsOn(checkVersions) }

configurations.matching { it.name in setOf("runtimeClasspath", "testRuntimeClasspath", "apiGenerator", "checkstyle") }.configureEach {
    resolutionStrategy.activateDependencyLocking()
}

tasks.jacocoTestCoverageVerification {
    dependsOn(tasks.test)
    violationRules {
        rule {
            limit {
                counter = "LINE"
                minimum = "0.80".toBigDecimal()
            }
        }
    }
}

tasks.check {
    dependsOn(tasks.jacocoTestCoverageVerification)
}
