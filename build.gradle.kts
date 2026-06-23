plugins {
	kotlin("jvm") version "2.3.21"
}

group = "btpos.tf2.popfiledsl"
version = "1.0-SNAPSHOT"

repositories {
	mavenCentral()
}

dependencies {
	testImplementation(kotlin("test"))
}

kotlin {
	jvmToolchain(21)
}

tasks.test {
	useJUnitPlatform()
}