buildscript {
    configurations.configureEach {
        resolutionStrategy.eachDependency {
            when {
                requested.group == "com.google.guava" && requested.name == "guava" -> {
                    useVersion(if (requested.version?.endsWith("-android") == true) "33.7.2-android" else "33.7.2-jre")
                    because("GHSA-xxph-c9ww-hj94: fix uncontrolled memory allocation during deserialization")
                }
                requested.group == "io.netty" && requested.version?.startsWith("4.1.") == true -> {
                    useVersion("4.1.137.Final")
                    because("Fix Netty 4.1.x CVEs reported by Dependabot")
                }
                requested.group == "org.bouncycastle" && requested.name in setOf("bcprov-jdk18on", "bcpkix-jdk18on", "bcutil-jdk18on") -> {
                    val parts = requested.version?.split(".")?.mapNotNull { it.toIntOrNull() }
                    if (parts != null && parts.size >= 2 && (parts[0] < 1 || (parts[0] == 1 && parts[1] < 85))) {
                        useVersion("1.85")
                        because("Fix Bouncy Castle CVEs (GHSA-9pwp-9qqc-pr26, GHSA-qp49-qgx5-5m26, etc.)")
                    }
                }
                requested.group == "com.google.protobuf" && requested.name in setOf("protobuf-java", "protobuf-kotlin", "protobuf-java-util") && requested.version?.startsWith("3.") == true -> {
                    useVersion("3.25.5")
                    because("GHSA-735f-pc8j-v9w8: fix protobuf DoS")
                }
                requested.group == "org.apache.commons" && requested.name == "commons-compress" -> {
                    useVersion("1.28.0")
                    because("Fix Commons Compress CVEs (GHSA-4g9r-vxhx-9pgx, GHSA-4265-ccf5-phj5)")
                }
                requested.group == "org.bitbucket.b_c" && requested.name == "jose4j" -> {
                    useVersion("0.9.6")
                    because("GHSA-3677-xxcr-wjqv: fix jose4j compressed JWE DoS")
                }
                requested.group == "org.jdom" && requested.name == "jdom2" -> {
                    useVersion("2.0.6.1")
                    because("GHSA-2363-cqg2-863c: fix JDOM XXE")
                }
            }
        }
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.room) apply false
    alias(libs.plugins.roborazzi) apply false
    alias(libs.plugins.detekt)
}

detekt {
    buildUponDefaultConfig = true
    allRules = false
    parallel = true
    config.setFrom(files("$rootDir/gradle/config/detekt/detekt.yml"))
    source.setFrom(files(subprojects.map { "${it.projectDir}/src/main/kotlin" }))
    basePath = rootDir.absolutePath
}

dependencies {
    detektPlugins(libs.detekt.formatting)
}

tasks.withType<io.gitlab.arturbosch.detekt.Detekt>().configureEach {
    jvmTarget = "17"
    reports {
        html.required.set(true)
        xml.required.set(false)
        sarif.required.set(false)
        txt.required.set(true)
    }
}

fun org.gradle.api.artifacts.Configuration.applySecurityResolutions() {
    resolutionStrategy.eachDependency {
        when {
            requested.group == "com.google.guava" && requested.name == "guava" -> {
                useVersion(if (requested.version?.endsWith("-android") == true) "33.7.2-android" else "33.7.2-jre")
                because("GHSA-xxph-c9ww-hj94: fix uncontrolled memory allocation during deserialization")
            }
            requested.group == "io.netty" && requested.version?.startsWith("4.1.") == true -> {
                useVersion("4.1.137.Final")
                because("Fix Netty 4.1.x CVEs reported by Dependabot")
            }
            requested.group == "org.bouncycastle" && requested.name in setOf("bcprov-jdk18on", "bcpkix-jdk18on", "bcutil-jdk18on") -> {
                val parts = requested.version?.split(".")?.mapNotNull { it.toIntOrNull() }
                if (parts != null && parts.size >= 2 && (parts[0] < 1 || (parts[0] == 1 && parts[1] < 85))) {
                    useVersion("1.85")
                    because("Fix Bouncy Castle CVEs (GHSA-9pwp-9qqc-pr26, GHSA-qp49-qgx5-5m26, etc.)")
                }
            }
            requested.group == "com.google.protobuf" && requested.name in setOf("protobuf-java", "protobuf-kotlin", "protobuf-java-util") && requested.version?.startsWith("3.") == true -> {
                useVersion("3.25.5")
                because("GHSA-735f-pc8j-v9w8: fix protobuf DoS")
            }
            requested.group == "org.apache.commons" && requested.name == "commons-compress" -> {
                useVersion("1.28.0")
                because("Fix Commons Compress CVEs (GHSA-4g9r-vxhx-9pgx, GHSA-4265-ccf5-phj5)")
            }
            requested.group == "org.bitbucket.b_c" && requested.name == "jose4j" -> {
                useVersion("0.9.6")
                because("GHSA-3677-xxcr-wjqv: fix jose4j compressed JWE DoS")
            }
            requested.group == "org.jdom" && requested.name == "jdom2" -> {
                useVersion("2.0.6.1")
                because("GHSA-2363-cqg2-863c: fix JDOM XXE")
            }
        }
    }
}

allprojects {
    configurations.configureEach { applySecurityResolutions() }
    buildscript.configurations.configureEach { applySecurityResolutions() }
}
