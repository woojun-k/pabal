import groovy.json.JsonSlurper
import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction
import java.util.zip.ZipFile

abstract class ThirdPartyNotices : DefaultTask() {
    @get:InputFile abstract val report: RegularFileProperty
    @get:Input abstract val coordinates: MapProperty<String, String>
    @get:InputFiles abstract val libraries: ConfigurableFileCollection
    @get:InputDirectory abstract val supplements: DirectoryProperty
    @get:OutputFile abstract val notices: RegularFileProperty

    @TaskAction
    fun generate() {
        val data = JsonSlurper().parse(report.get().asFile) as Map<*, *>
        val modules = (data["dependencies"] as List<*>).map { it as Map<*, *> }
        val modulesByJar = coordinates.get()
        val remaining = libraries.files.groupBy { modulesByJar.getValue(it.name) }.toMutableMap()
        val lines = mutableListOf<String>()
        val sources = sortedSetOf<String>()
        val errors = mutableListOf<String>()
        val extras = supplements.get().asFile.listFiles().orEmpty()
            .filter { it.isFile && it.length() > 0 }.map { it.name }.toSet()

        for (module in modules) {
            val name = module["moduleName"].toString()
            val version = module["moduleVersion"].toString()
            val coordinate = "$name:$version"
            val artifact = name.substringAfter(':')
            val prefix = "$artifact-$version"
            val jars = remaining.remove(coordinate) ?: continue // BOMs have no binary.

            val declared = (module["moduleLicenses"] as? List<*>).orEmpty()
                .map { normalize(it as Map<*, *>) }.toSortedSet()
            val terms = when {
                name.startsWith("io.netty:") && "netty-$version.txt" !in extras -> null
                name in reviewedModules -> reviewed[coordinate]?.takeIf { it.first == declared }?.second
                else -> declared.singleOrNull()?.takeIf { it in permissive }
            }
            if (terms == null) {
                errors += "$coordinate: review licenses $declared"
                continue
            }
            if (terms != "Apache-2.0" && terms != "MIT-0" && "$prefix.txt" !in extras) {
                for (jar in jars) {
                    val embedded = ZipFile(jar).use { zip ->
                        zip.entries().asSequence().any {
                            it.size > 0 && it.name.matches(licenseFile)
                        }
                    }
                    if (!embedded && !(terms == "EPL-2.0" && "EPL-2.0.txt" in extras)) {
                        errors += "$coordinate: missing license text in ${jar.name}"
                    }
                }
            }
            lines += "$coordinate    $terms"
            if ("EPL-2.0" in terms) {
                val path = name.substringBefore(':').replace('.', '/')
                sources += "https://repo.maven.apache.org/maven2/$path/$artifact/$version/$prefix-sources.jar"
            }
        }
        remaining.keys.forEach { errors += "No license metadata for $it" }
        check(lines.isNotEmpty() && errors.isEmpty()) {
            "License review required. See docs/licenses.md\n" + errors.joinToString("\n")
        }
        notices.get().asFile.writeText("""
            Pabal Messenger
            Apache License 2.0 in META-INF/LICENSE.
            Third-party components retain their own terms. See the original licenses and notices
            in BOOT-INF/lib/*.jar and the supplemental texts in META-INF/licenses/.
            Spring Boot Loader and jarmode tools are supplied by Spring Boot under Apache-2.0.
            Logback copyright (C) 1999-2026, QOS.ch. All rights reserved.

            Unmodified EPL-2.0 components are available in source form under EPL-2.0 at
        """.trimIndent() + "\n" + sources.joinToString("\n") + "\n\n" + lines.sorted().joinToString("\n") + "\n")
    }

    private fun normalize(entry: Map<*, *>): String {
        val value = entry["moduleLicense"] ?: entry["moduleLicenseUrl"]
        return when (value) {
            "Apache 2.0", "Apache License 2.0", "Apache License Version 2.0",
            "Apache License, Version 2.0", "The Apache License, Version 2.0",
            "The Apache Software License, Version 2.0", "https://www.apache.org/licenses/LICENSE-2.0",
            "https://www.apache.org/licenses/LICENSE-2.0.txt" -> "Apache-2.0"
            "The MIT License" -> "MIT"
            "Eclipse Public License - v 2.0", "Eclipse Public License v. 2.0", "EPL 2.0" -> "EPL-2.0"
            "Eclipse Distribution License - v 1.0", "Eclipse Distribution License v. 1.0", "EDL 1.0" -> "EDL-1.0"
            "GNU General Public License, version 2 with the GNU Classpath Exception", "GPL2 w/ CPE" -> "GPL-2.0+CPE"
            else -> value.toString()
        }
    }

    private val licenseFile = Regex("(?i)(META-INF/)?(LICEN[CS]E|COPYING)([.-].+)?")
    private val permissive = setOf("Apache-2.0", "MIT", "MIT-0", "BSD-2-Clause", "BSD-3-Clause", "ISC")
    private val logback = setOf("EPL-2.0", "LGPL-2.1-only") to "EPL-2.0"
    private val eclipse = setOf("EPL-2.0", "GPL-2.0+CPE")
    private val edl = (eclipse + "EDL-1.0") to "EDL-1.0"
    private val apache = (eclipse + "Apache-2.0") to "Apache-2.0"

    // Parent POMs also contribute license names. Never treat every list as a choice.
    private val reviewed = mapOf(
        "ch.qos.logback:logback-classic:1.6.6" to logback,
        "ch.qos.logback:logback-core:1.6.6" to logback,
        "com.sun.istack:istack-commons-runtime:4.1.2" to edl,
        "jakarta.activation:jakarta.activation-api:2.1.4" to edl,
        "jakarta.annotation:jakarta.annotation-api:3.0.0" to (eclipse to "EPL-2.0"),
        "jakarta.inject:jakarta.inject-api:2.0.1" to apache,
        "jakarta.persistence:jakarta.persistence-api:3.2.0" to edl,
        "jakarta.transaction:jakarta.transaction-api:2.0.1" to (eclipse to "EPL-2.0"),
        "jakarta.validation:jakarta.validation-api:3.1.1" to apache,
        "jakarta.xml.bind:jakarta.xml.bind-api:4.0.5" to edl,
        "org.eclipse.angus:angus-activation:2.0.3" to edl,
        "org.glassfish.jaxb:jaxb-core:4.0.9" to edl,
        "org.glassfish.jaxb:jaxb-runtime:4.0.9" to edl,
        "org.glassfish.jaxb:txw2:4.0.9" to edl,
        "org.aspectj:aspectjweaver:1.9.27" to (setOf("EPL-2.0") to "EPL-2.0"),
        "org.apache.tomcat.embed:tomcat-embed-core:11.0.27" to
            (setOf("Apache-2.0", "EPL-2.0") to "Apache-2.0 + EPL-2.0"),
        "org.hdrhistogram:HdrHistogram:2.2.2" to
            (setOf("BSD-2-Clause", "Public Domain, per Creative Commons CC0") to "BSD-2-Clause"),
    )
    private val reviewedModules = reviewed.keys.map { it.substringBeforeLast(':') }.toSet()
}
