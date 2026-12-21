import java.security.MessageDigest

plugins {
    id("cleanyourtv.jvm")
    id("cleanyourtv.serialization")
}

dependencies {
    api(project(":core:model"))
    api(libs.kotlinx.serialization.json)
    testImplementation(project(":testing:fixtures"))
}

// The upstream launcher repository, pinned by W1 (DECISIONS-W1.md, D-W1-8).
val upstream = rootProject.layout.projectDirectory.dir("third_party/cleanyourtv")
val upstreamCommit = "f63a1eb"

// D28: profiles are converted at build time from the pinned upstream examples and shipped as
// data (profiles.json, with the D26 sure sets). The converter is this module's own code, run
// from its compiled classes; profile-meta.json is passed as a file so the task does not depend
// on the resources it feeds.
val generatedProfiles = layout.buildDirectory.dir("generated/profiles")
val convertProfiles by tasks.registering(JavaExec::class) {
    description = "Converts upstream examples/*/debloat.txt into profiles.json"
    val meta = layout.projectDirectory.file("src/main/resources/tv/cleanyour/core/spec/profile-meta.json")
    // D2: upstream folders without a curated entry, skipped on purpose (ProfilesTest pins the list).
    val unconverted = layout.projectDirectory.file("upstream-feedback/unconverted.txt")
    val examples = upstream.dir("examples")
    inputs.dir(examples).withPathSensitivity(PathSensitivity.RELATIVE)
    val mi5gExamples = layout.projectDirectory.dir("mi5g-examples")
    inputs.dir(mi5gExamples).withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.file(meta).withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.file(unconverted).withPathSensitivity(PathSensitivity.RELATIVE)
    outputs.dir(generatedProfiles)
    classpath(sourceSets.main.map { it.output.classesDirs }, configurations.named("runtimeClasspath"))
    mainClass.set("tv.cleanyour.core.spec.ProfileConverter")
    maxHeapSize = "256m"
    args(examples.asFile.absolutePath, meta.asFile.absolutePath, upstreamCommit, generatedProfiles.get().asFile.absolutePath, unconverted.asFile.absolutePath, mi5gExamples.asFile.absolutePath)
}

// The bundled themes, from the pinned upstream themes/ folder. A theme brings a config.json and,
// optionally, one wallpaper.jpg or a wallpapers/ collection with its captions.txt. Collections are
// capped by -Pcleanyourtv.themeImagesPerTheme (0 = every picture, the upstream set): 20 collections
// are 22 MB of 1920x1080 JPEGs, so how much of that rides in the APK is a decision, not an accident.
val themeImagesPerTheme = providers.gradleProperty("cleanyourtv.themeImagesPerTheme").map(String::toInt).orElse(0)

val bundleThemes by tasks.registering(Sync::class) {
    from(upstream.dir("themes")) {
        include("*/config.json", "*/wallpaper.jpg", "*/CREDITS.md")
        include("*/wallpapers/*.jpg", "*/wallpapers/*.jpeg", "*/wallpapers/*.png", "*/wallpapers/*.webp")
        include("*/wallpapers/captions.txt")
        into("tv/cleanyour/core/spec/themes")
    }
    into(layout.buildDirectory.dir("generated/themes"))
    val cap = themeImagesPerTheme.get()
    val bundledRoot = layout.buildDirectory.dir("generated/themes/tv/cleanyour/core/spec/themes").get().asFile
    inputs.property("cap", cap)
    doLast {
        if (cap <= 0) return@doLast
        bundledRoot.listFiles().orEmpty().filter { it.isDirectory }.forEach { theme ->
            val shots = theme.resolve("wallpapers").listFiles().orEmpty()
                .filter { it.extension.lowercase() in setOf("jpg", "jpeg", "png", "webp") }
                .sortedBy { it.name }
            shots.drop(cap).forEach { it.delete() }
        }
    }
}

// The index of what the bundle holds: every collection picture's file name, sha256 and size. The
// phone builds the picker from this one small file instead of reading and hashing every picture.
// Names come from the theme folders, so they are plain file names: no escaping is needed here, and
// the captions stay the theme's own captions.txt, read only for the theme the person chose.
val themeIndex = layout.buildDirectory.dir("generated/theme-index")
val indexThemes by tasks.registering {
    description = "Writes themes/index.json from the bundled theme folders"
    dependsOn(bundleThemes)
    val src = layout.buildDirectory.dir("generated/themes/tv/cleanyour/core/spec/themes")
    val srcDir = src.get().asFile
    val outDir = themeIndex.get().asFile
    val cap = themeImagesPerTheme.get()
    inputs.dir(src).withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.property("cap", cap)
    outputs.dir(themeIndex)
    doLast {
        fun sha256(file: File): String {
            val md = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    md.update(buf, 0, n)
                }
            }
            val hex = StringBuilder()
            for (b in md.digest()) hex.append("%02x".format(b.toInt() and 0xff))
            return hex.toString()
        }
        val root = srcDir
        val out = File(outDir, "tv/cleanyour/core/spec/themes")
        out.mkdirs()
        val themes = root.listFiles().orEmpty()
            .filter { it.isDirectory && it.resolve("config.json").isFile }
            .sortedBy { it.name }
        val text = StringBuilder("{\"schema\":1,\"themes\":{")
        themes.forEachIndexed { ti, theme ->
            if (ti > 0) text.append(',')
            val shots = theme.resolve("wallpapers").listFiles().orEmpty()
                .filter { it.extension.lowercase() in setOf("jpg", "jpeg", "png", "webp") }
                .sortedBy { it.name }
            text.append('"').append(theme.name).append("\":{\"files\":[")
            shots.forEachIndexed { i, f ->
                if (i > 0) text.append(',')
                text.append("{\"name\":\"").append(f.name).append("\",\"sha256\":\"").append(sha256(f))
                    .append("\",\"size\":").append(f.length()).append('}')
            }
            text.append("]}")
        }
        text.append("}}\n")
        File(out, "index.json").writeText(text.toString(), Charsets.UTF_8)
    }
}

sourceSets.main {
    resources.srcDir(convertProfiles)
    resources.srcDir(bundleThemes)
    resources.srcDir(indexThemes)
}


// Differential test (F8): upstream Config.java and Festival.java at the pinned commit (v2.4.0),
// moved into their own package so they sit beside the vendored 1bbf0c9 copy (launcher 2.0) in the
// test sources.
val pinnedConfigSource by tasks.registering(Sync::class) {
    from(upstream.dir("launcher/app/src/main/java/com/gathin/tvhome")) {
        include("Config.java", "Festival.java", "Customize.java", "HomeLayout.java")
        into("com/gathin/tvhome/pinned")
        filter { line: String -> if (line == "package com.gathin.tvhome;") "package com.gathin.tvhome.pinned;" else line }
    }
    into(layout.buildDirectory.dir("generated/upstream-config/java"))
}

sourceSets.test {
    java.srcDir(pinnedConfigSource)
}
