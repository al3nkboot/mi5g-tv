plugins { id("cleanyourtv.jvm") }

dependencies {
    // api: PairingResult shows in SetupExtras (pairingError) and in PairingGateway, so consumers
    // of this module need it on their compile classpath too.
    api(project(":adb:pairing"))

    api(project(":core:engine"))
    api(project(":core:registry"))
    api(project(":core:backup"))

    testImplementation(project(":testing:fixtures"))
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
}
