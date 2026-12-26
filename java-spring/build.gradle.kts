import java.io.File
import java.security.KeyPairGenerator
import java.util.Base64
import java.util.Properties

plugins {
    java
    id("org.springframework.boot") version "3.4.13"
    id("io.spring.dependency-management") version "1.1.7"
}

group = "com.catchu"
version = "0.2.0"

java {
    toolchain { languageVersion = JavaLanguageVersion.of(21) }
}

repositories {
    mavenCentral()
}

// Spring Boot 3.4 ships an older Testcontainers that cannot talk to Docker 29 or newer.
extra["testcontainers.version"] = "1.21.4"

dependencyManagement {
    imports {
        mavenBom("org.springframework.modulith:spring-modulith-bom:1.3.10")
    }
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.flywaydb:flyway-core")
    implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:2.8.8")
    // Signs CatchU's access tokens and checks Google's ID tokens.
    implementation("com.nimbusds:nimbus-jose-jwt:10.11.1")
    runtimeOnly("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.postgresql:postgresql")

    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation("org.springframework.modulith:spring-modulith-starter-test")
    testImplementation("org.testcontainers:postgresql")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

// The demo data is shared with the Python track, so it lives in ../contract.
tasks.processResources {
    from("../contract") { include("demo_data.sql") }
}

// `./gradlew bootRun` is for development, so it uses the "local" profile unless told otherwise.
tasks.bootRun {
    systemProperty("spring.profiles.active", System.getenv("SPRING_PROFILES_ACTIVE") ?: "local")
}

tasks.test {
    useJUnitPlatform()
}

// Sign-in setup: `./gradlew signInSetup` fills in .env for local development.
// - Generates the JWT signing key if there is none.
// - Copies the Google web client ID and the Facebook app ID from the Android app's
//   local.properties (../../CatchU-Android, or -PandroidDir=<path>), so both sides use the same.
// - Reports what is still missing. It never prints a secret.
tasks.register("signInSetup") {
    group = "help"
    description = "Fills in .env with the sign-in settings and checks them against the Android app."
    val envFile = layout.projectDirectory.file(".env").asFile
    val androidDir = providers.gradleProperty("androidDir")
        .map { file(it) }
        .orElse(layout.projectDirectory.dir("../../CatchU-Android").asFile)
    doLast {
        val env = SignInSetup.readEnv(envFile)
        val android = SignInSetup.readProperties(androidDir.get().resolve("local.properties"))
        val report = mutableListOf("", "Sign-in settings in ${envFile.path}:")

        if (env["CATCHU_JWT_PRIVATE_KEY"].isNullOrBlank()) {
            env["CATCHU_JWT_PRIVATE_KEY"] = SignInSetup.newRsaKey()
            report += "  CATCHU_JWT_PRIVATE_KEY       generated (a new 2048-bit RSA key)"
        } else {
            report += "  CATCHU_JWT_PRIVATE_KEY       set"
        }

        val webClientId = android["catchu.googleWebClientId"].orEmpty()
        val clientIds = env["CATCHU_GOOGLE_CLIENT_IDS"].orEmpty()
        report += when {
            clientIds.isBlank() && webClientId.isNotBlank() -> {
                env["CATCHU_GOOGLE_CLIENT_IDS"] = webClientId
                "  CATCHU_GOOGLE_CLIENT_IDS     copied from the Android app: $webClientId"
            }
            clientIds.isBlank() -> {
                env["CATCHU_GOOGLE_CLIENT_IDS"] = ""
                "  CATCHU_GOOGLE_CLIENT_IDS     MISSING: the Google web client ID"
            }
            webClientId.isNotBlank() && webClientId !in clientIds.split(",").map { it.trim() } ->
                "  CATCHU_GOOGLE_CLIENT_IDS     MISMATCH: the Android app asks for $webClientId"
            else -> "  CATCHU_GOOGLE_CLIENT_IDS     set: $clientIds"
        }

        val androidAppId = android["catchu.facebookAppId"].orEmpty()
        val appId = env["CATCHU_FACEBOOK_APP_ID"].orEmpty()
        report += when {
            appId.isBlank() && androidAppId.isNotBlank() -> {
                env["CATCHU_FACEBOOK_APP_ID"] = androidAppId
                "  CATCHU_FACEBOOK_APP_ID       copied from the Android app: $androidAppId"
            }
            appId.isBlank() -> {
                env["CATCHU_FACEBOOK_APP_ID"] = ""
                "  CATCHU_FACEBOOK_APP_ID       MISSING: the Facebook app ID"
            }
            androidAppId.isNotBlank() && androidAppId != appId ->
                "  CATCHU_FACEBOOK_APP_ID       MISMATCH: the Android app uses $androidAppId"
            else -> "  CATCHU_FACEBOOK_APP_ID       set: $appId"
        }
        report += if (env["CATCHU_FACEBOOK_APP_SECRET"].isNullOrBlank()) {
            env.putIfAbsent("CATCHU_FACEBOOK_APP_SECRET", "")
            "  CATCHU_FACEBOOK_APP_SECRET   MISSING: Meta for Developers > App settings > Basic > App secret"
        } else {
            "  CATCHU_FACEBOOK_APP_SECRET   set"
        }
        env.putIfAbsent("CATCHU_GOOGLE_ANDROID_CLIENT_IDS", "")
        report += if (env["CATCHU_GOOGLE_ANDROID_CLIENT_IDS"].isNullOrBlank()) {
            "  CATCHU_GOOGLE_ANDROID_CLIENT_IDS  optional, not set: tokens from any app of the project are accepted"
        } else {
            "  CATCHU_GOOGLE_ANDROID_CLIENT_IDS  set: only CatchU builds with a registered SHA-1 can sign in"
        }

        SignInSetup.writeEnv(envFile, env)
        report += ""
        if (android.isEmpty()) {
            report += "No local.properties found in ${androidDir.get()}; pass -PandroidDir=<CatchU-Android folder>."
        }
        report += "The SHA-1 fingerprints are registered in Google Cloud and Meta, not here:"
        report += "run `./gradlew :app:signingKeys` in the Android project. See docs/social-sign-in.md."
        logger.lifecycle(report.joinToString("\n"))
    }
}

object SignInSetup {
    private val names = listOf(
        "CATCHU_JWT_PRIVATE_KEY",
        "CATCHU_GOOGLE_CLIENT_IDS",
        "CATCHU_GOOGLE_ANDROID_CLIENT_IDS",
        "CATCHU_FACEBOOK_APP_ID",
        "CATCHU_FACEBOOK_APP_SECRET",
    )

    fun readProperties(file: File): Map<String, String> {
        if (!file.isFile) return emptyMap()
        val properties = Properties()
        file.reader().use { properties.load(it) }
        return properties.stringPropertyNames().associateWith { properties.getProperty(it).trim() }
    }

    fun readEnv(file: File): MutableMap<String, String> = LinkedHashMap(readProperties(file))

    /** Keeps the sign-in settings in a fixed order, after any other settings already in the file. */
    fun writeEnv(file: File, values: Map<String, String>) {
        val others = values.filterKeys { it !in names }
        val lines = mutableListOf("# Local settings for `./gradlew bootRun`. Not committed: it holds secrets.")
        others.forEach { (key, value) -> lines += "$key=$value" }
        names.filter { it in values }.forEach { lines += "$it=${values.getValue(it)}" }
        file.writeText(lines.joinToString("\n", postfix = "\n"))
        file.setReadable(false, false)
        file.setReadable(true, true)
    }

    fun newRsaKey(): String {
        val generator = KeyPairGenerator.getInstance("RSA")
        generator.initialize(2048)
        return Base64.getEncoder().encodeToString(generator.generateKeyPair().private.encoded)
    }
}
