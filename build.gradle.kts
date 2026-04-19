buildscript {
	repositories {
		mavenCentral()
	}
	dependencies {
		classpath("org.liquibase:liquibase-core:5.0.2")
	}
}

plugins {
	kotlin("jvm") version "2.3.20"
	kotlin("plugin.spring") version "2.3.20"
	id("org.springframework.boot") version "4.0.5"
	id("io.spring.dependency-management") version "1.1.7"
	kotlin("plugin.jpa") version "2.3.20"
	id("org.liquibase.gradle") version "3.1.0"
}

group = "com.chanakanlabs.tabby"
version = "0.0.1-SNAPSHOT"
description = "Tabby Backend"

java {
	toolchain {
		languageVersion = JavaLanguageVersion.of(25)
	}
}

repositories {
	mavenCentral()
}

dependencies {
	implementation("org.springframework.boot:spring-boot-starter-actuator")
	implementation("org.springframework.boot:spring-boot-starter-amqp")
	implementation("org.springframework.boot:spring-boot-starter-data-jpa")
	implementation("org.springframework.boot:spring-boot-starter-security")
	implementation("org.springframework.boot:spring-boot-starter-validation")
	implementation("org.springframework.boot:spring-boot-starter-webmvc")
	implementation("io.micrometer:micrometer-tracing-bridge-otel")
	implementation("net.coobird:thumbnailator:0.4.20")
	implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:2.8.6")
	implementation("org.bouncycastle:bcprov-jdk18on:1.78.1")
	implementation("org.jetbrains.kotlin:kotlin-reflect")
	implementation("tools.jackson.module:jackson-module-kotlin")
	implementation("io.jsonwebtoken:jjwt-api:0.13.0")
	implementation("org.liquibase:liquibase-core")
	implementation("software.amazon.awssdk:auth:2.31.59")
	implementation("software.amazon.awssdk:s3:2.31.59")
	implementation("software.amazon.awssdk:url-connection-client:2.31.59")
	runtimeOnly("io.opentelemetry:opentelemetry-exporter-otlp")
	runtimeOnly("io.jsonwebtoken:jjwt-impl:0.13.0")
	runtimeOnly("io.jsonwebtoken:jjwt-jackson:0.13.0")
	runtimeOnly("org.postgresql:postgresql")
	testImplementation("org.springframework.boot:spring-boot-starter-test")
	testImplementation("org.springframework.security:spring-security-test")
	testImplementation("org.jetbrains.kotlin:kotlin-test-junit5")
	testImplementation("io.mockk:mockk:1.13.13")
	testRuntimeOnly("org.junit.platform:junit-platform-launcher")

	// Liquibase Gradle Plugin dependencies
	liquibaseRuntime("org.liquibase:liquibase-core:5.0.2")
	liquibaseRuntime("org.liquibase.ext:liquibase-hibernate6:5.0.2") // Match Liquibase core version
	liquibaseRuntime("org.postgresql:postgresql")
	liquibaseRuntime("org.springframework.boot:spring-boot-starter-data-jpa") {
		exclude(group = "org.hibernate.orm", module = "hibernate-core")
	}
	liquibaseRuntime("org.hibernate.orm:hibernate-core:6.6.5.Final")
	liquibaseRuntime("org.jetbrains.kotlin:kotlin-stdlib")
	liquibaseRuntime("info.picocli:picocli:4.7.6") // Required for some liquibase versions
	liquibaseRuntime(sourceSets.main.get().output)
}

kotlin {
	compilerOptions {
		freeCompilerArgs.addAll("-Xjsr305=strict", "-Xannotation-default-target=param-property")
	}
}

allOpen {
	annotation("jakarta.persistence.Entity")
	annotation("jakarta.persistence.MappedSuperclass")
	annotation("jakarta.persistence.Embeddable")
}

val liquibaseDbHost = System.getenv("DB_HOST") ?: "localhost"
val liquibaseDbPort = System.getenv("DB_PORT") ?: "5432"
val liquibaseDbName = System.getenv("DB_DATABASE") ?: "tabby"
val liquibaseDbUsername = System.getenv("DB_USERNAME") ?: "tabby"
val liquibaseDbPassword = System.getenv("DB_PASSWORD") ?: findProperty("liquibaseDbPassword")?.toString()

liquibase {
	activities.register("main") {
		this.arguments = mapOf(
			"logLevel" to "info",
			"changelogFile" to "src/main/resources/db/changelog/db.changelog-master.yaml",
			"url" to "jdbc:postgresql://$liquibaseDbHost:$liquibaseDbPort/$liquibaseDbName",
			"username" to liquibaseDbUsername,
			"password" to (liquibaseDbPassword ?: ""),
			"driver" to "org.postgresql.Driver",
			"referenceUrl" to "hibernate:spring:com.chanakanlabs.tabby?dialect=org.hibernate.dialect.PostgreSQLDialect&hibernate.physical_naming_strategy=org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy&hibernate.implicit_naming_strategy=org.springframework.boot.hibernate.SpringImplicitNamingStrategy"
		)
	}
	runList = "main"
}

tasks.withType<Test> {
	useJUnitPlatform()
}
