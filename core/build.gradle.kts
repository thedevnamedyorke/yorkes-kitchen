// Plain Java, no Android: recipe reading, planning, shopping lists and the save format.
plugins {
    `java-library`
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
}

val coreTests by tasks.registering(JavaExec::class) {
    description = "Runs the core tests (same as tools/test.sh)."
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("com.yorkeskitchen.core.CoreTests")
    jvmArgs("-Dfile.encoding=UTF-8")
}

tasks.named("check") { dependsOn(coreTests) }
