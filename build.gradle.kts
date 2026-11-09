
plugins {
    id("com.gtnewhorizons.gtnhconvention")
}

// --- Два артефакта: серверный jar (без клиентских классов) и клиентский jar (полный мод) ---
// База — финальный reobfJar (уже с шейдом JLayer и обфускацией, как основной jar).

val reobfJarTask = tasks.named("reobfJar")

tasks.register<org.gradle.jvm.tasks.Jar>("serverJar") {
    group = "build"
    description = "Jar for the server: omits client-only classes (com.example.serverradio.client)."
    archiveClassifier.set("server")
    dependsOn(reobfJarTask)
    from(reobfJarTask.map { zipTree(it.outputs.files.singleFile) }) {
        exclude("com/example/serverradio/client/**")
    }
}

tasks.register<org.gradle.jvm.tasks.Jar>("clientJar") {
    group = "build"
    description = "Jar for each player's client: the full mod with shaded runtime dependencies."
    archiveClassifier.set("client")
    dependsOn(reobfJarTask)
    from(reobfJarTask.map { zipTree(it.outputs.files.singleFile) })
}
