plugins {
    kotlin("jvm") version "2.4.10"
    id("io.gatling.gradle") version "3.13.5.4"
}

group = "org.galaxio.performance.demo"
version = "0.1.0"

java {
    sourceCompatibility = JavaVersion.toVersion("17")
    targetCompatibility = JavaVersion.toVersion("17")
}

gatling {
    gatlingVersion = "3.13.5"
    includeMainOutput = false
    includeTestOutput = false
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    compilerOptions {
        allWarningsAsErrors.set(true)
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.fromTarget("17"))
    }
}

repositories {
    mavenCentral()
}

dependencies {
    gatlingImplementation(kotlin("stdlib"))
    gatlingImplementation("org.galaxio:gatling-picatinny_2.13:1.32.0")
    gatlingImplementation("org.galaxio:gatling-jdbc-plugin_2.13:1.8.0")
    // gatling-jdbc-plugin brings no vendor driver, so the one of PostgreSQL is declared next to it.
    gatlingImplementation("org.postgresql:postgresql:42.7.13")
    gatlingImplementation("org.galaxio:gatling-kafka-plugin_2.13:2.2.0")
    gatlingImplementation("org.galaxio:gatling-amqp-plugin_2.13:1.5.0")
    gatlingImplementation("io.gatling.highcharts:gatling-charts-highcharts:3.13.5")
    gatlingImplementation("io.gatling:gatling-test-framework:3.13.5")
    gatlingImplementation("org.codehaus.janino:janino:3.1.12")
}
