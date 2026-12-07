plugins { id("cleanyourtv.jvm") }

dependencies {
    implementation(project(":adb:pairing"))

    api(project(":core:engine"))
    api(project(":core:registry"))
    api(project(":core:backup"))

    testImplementation(project(":testing:fixtures"))
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
}
