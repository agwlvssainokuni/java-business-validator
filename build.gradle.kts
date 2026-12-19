/*
 * Copyright 2026 agwlvssainokuni
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

import net.ltgt.gradle.errorprone.CheckSeverity
import net.ltgt.gradle.errorprone.errorprone

plugins {
    `java-library`
    jacoco
    alias(libs.plugins.errorprone)
}

group = "cherry"
version = "0.0.1"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
    withSourcesJar()
    withJavadocJar()
}

repositories {
    mavenCentral()
}

// ミューテーションテスト（PIT）の実行に使う
val pitest: Configuration = configurations.create("pitest")

dependencies {
    api(libs.jspecify)

    errorprone(libs.errorprone.core)
    errorprone(libs.nullaway)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj.core)
    testImplementation(libs.archunit)
    testRuntimeOnly(libs.junit.platform.launcher)

    "pitest"(libs.pitest.command.line)
    "pitest"(libs.pitest.junit5.plugin)
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))
    options.errorprone {
        check("NullAway", CheckSeverity.ERROR)
        option("NullAway:OnlyNullMarked", "true")
        option("NullAway:JSpecifyMode", "true")
    }
}

tasks.compileTestJava {
    // 試験メソッド名に日本語を使うため
    options.errorprone.disable("UnicodeInCode")
}

tasks.jar {
    manifest {
        attributes(
            "Implementation-Title" to project.name,
            "Implementation-Version" to project.version,
            "Automatic-Module-Name" to "cherry.bizval",
        )
    }
}

tasks.withType<Jar>().configureEach {
    from(rootDir) {
        include("LICENSE")
        into("META-INF")
    }
}

tasks.withType<Javadoc>().configureEach {
    (options as StandardJavadocDocletOptions).apply {
        encoding = "UTF-8"
        charSet = "UTF-8"
        addStringOption("Xdoclint:none", "-quiet")
    }
}

tasks.test {
    useJUnitPlatform()
    finalizedBy(tasks.jacocoTestReport)
}

jacoco {
    toolVersion = libs.versions.jacoco.get()
}

tasks.jacocoTestReport {
    dependsOn(tasks.test)
    reports {
        xml.required = true
        html.required = true
    }
}

tasks.jacocoTestCoverageVerification {
    dependsOn(tasks.test)
    violationRules {
        rule {
            limit {
                counter = "LINE"
                minimum = "0.95".toBigDecimal()
            }
            limit {
                counter = "BRANCH"
                minimum = "0.90".toBigDecimal()
            }
        }
    }
}

// ミューテーションテスト（./gradlew pitest）。時間がかかるため check には含めない。
// PIT を直接実行する（Gradle プラグインは Gradle 11 で削除される API を使うため使わない）。
tasks.register<JavaExec>("pitest") {
    group = "verification"
    description = "ミューテーションテストを実行する（build/reports/pitest）"
    dependsOn(tasks.testClasses)
    val main = sourceSets.main.get()
    val test = sourceSets.test.get()
    classpath = pitest + test.runtimeClasspath
    mainClass = "org.pitest.mutationtest.commandline.MutationCoverageReport"
    val reportDir = layout.buildDirectory.dir("reports/pitest")
    outputs.dir(reportDir)
    argumentProviders.add(CommandLineArgumentProvider {
        listOf(
            "--reportDir", reportDir.get().asFile.path,
            "--targetClasses", "cherry.bizval.*",
            "--targetTests", "cherry.bizval.*",
            // 構造の検査は対象外
            "--excludedTestClasses", "cherry.bizval.ArchitectureTest",
            "--mutableCodePaths", main.output.classesDirs.files.joinToString(","),
            "--sourceDirs", main.java.srcDirs.joinToString(","),
            "--threads", Runtime.getRuntime().availableProcessors().toString(),
            "--outputFormats", "HTML,XML",
            "--timestampedReports", "false",
            "--verbosity", "QUIET_WITH_PROGRESS",
        )
    })
}

tasks.check {
    dependsOn(tasks.jacocoTestCoverageVerification)
}
