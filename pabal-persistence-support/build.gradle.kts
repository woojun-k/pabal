plugins {
    id("pabal.java-library-conventions")
}

dependencies {
    implementation(project(":pabal-common"))

    compileOnly(libs.jakarta.persistence.api)
    compileOnly(libs.hibernate.core)
    compileOnly(libs.spring.orm)

    testImplementation(libs.jakarta.persistence.api)
    testImplementation(libs.hibernate.core)
    testImplementation(libs.spring.orm)
}
