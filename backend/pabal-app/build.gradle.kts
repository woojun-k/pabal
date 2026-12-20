import com.github.jk1.license.render.JsonReportRenderer
import org.springframework.boot.gradle.tasks.bundling.BootJar
import org.springframework.boot.gradle.tasks.run.BootRun

tasks.named<BootRun>("bootRun") {
    workingDir = rootProject.projectDir
}

plugins {
    alias(libs.plugins.spring.boot)
    alias(libs.plugins.license.report)
    id("pabal.java-conventions")
}

licenseReport {
    configurations = arrayOf("productionRuntimeClasspath")
    renderers = arrayOf(JsonReportRenderer("index.json", false))
}

val thirdPartyNotices = tasks.register<ThirdPartyNotices>("thirdPartyNotices") {
    dependsOn("generateLicenseReport")
    report.set(layout.buildDirectory.file("reports/dependency-license/index.json"))
    val external = configurations["productionRuntimeClasspath"].incoming.artifactView {
        componentFilter { it !is ProjectComponentIdentifier }
    }
    libraries.from(external.files)
    coordinates.set(external.artifacts.resolvedArtifacts.map { artifacts ->
        artifacts.associate { artifact ->
            val id = artifact.id.componentIdentifier as? ModuleComponentIdentifier
                ?: error("Review local dependency ${artifact.file.name} in docs/licenses.md")
            artifact.file.name to "${id.group}:${id.module}:${id.version}"
        }
    })
    supplements.set(layout.projectDirectory.dir("licenses"))
    notices.set(layout.buildDirectory.file("generated/licenses/THIRD-PARTY-NOTICES.txt"))
}

tasks.check { dependsOn(thirdPartyNotices) }

tasks.named<BootJar>("bootJar") {
    into("META-INF") {
        from(rootProject.file("../LICENSE"))
        from(thirdPartyNotices)
        from("licenses") { into("licenses") }
    }
}

dependencies {
    developmentOnly(platform(libs.spring.boot.dependencies))

    implementation(project(":pabal-common"))
    implementation(project(":pabal-web"))
    implementation(project(":pabal-security"))
    implementation(project(":pabal-authorization"))
    implementation(project(":pabal-infra-redis"))
    implementation(project(":pabal-tenant-api"))
    implementation(project(":pabal-tenant-application"))
    implementation(project(":pabal-tenant-infrastructure"))
    implementation(project(":pabal-workspace-api"))
    implementation(project(":pabal-workspace-application"))
    implementation(project(":pabal-workspace-infrastructure"))
    implementation(project(":pabal-user-api"))
    implementation(project(":pabal-user-application"))
    implementation(project(":pabal-user-infrastructure"))
    implementation(project(":pabal-messenger-api"))
    implementation(project(":pabal-messenger-application"))
    implementation(project(":pabal-messenger-infrastructure"))

    developmentOnly(libs.spring.boot.devtools)
    developmentOnly(libs.spring.boot.docker.compose)
    developmentOnly(libs.netty.resolver.dns.native.macos) {
        artifact {
            classifier = "osx-aarch_64"
        }
    }

    implementation(libs.spring.boot.starter.actuator)
    implementation(libs.spring.boot.starter.validation)
    implementation(libs.spring.boot.starter.opentelemetry)

    runtimeOnly(libs.postgresql)
    runtimeOnly(libs.flyway.database.postgresql)

    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.spring.boot.starter.websocket.test)
    testImplementation(libs.spring.boot.starter.security.test)
    testImplementation(libs.spring.tx)
    testImplementation(libs.spring.jdbc)
    testImplementation(libs.spring.boot.starter.oauth2.resource.server)
    testImplementation(libs.spring.boot.testcontainers)
    testImplementation(libs.testcontainers.junit)
    testImplementation(libs.testcontainers.postgresql)
    testImplementation(libs.archunit.junit5)
}
