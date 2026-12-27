// شاشة توقف صور المستخدم للمعرض (backlog): DreamService يعرض الصور ومقاطع MP4 من المعرض
// بتقاطع ناعم، بلا إنترنت ولا أذونات. تُحزّم كبطاقة موقّعة عبر فهرس البذور مثل prayer وscore.
plugins {
    id("cleanyourtv.tv.app")
}

android {
    namespace = "com.midroid.mi5gtv.photos"
    defaultConfig {
        applicationId = "com.midroid.mi5gtv.photos"
        versionCode = 1
        versionName = "1.0.0"
    }
    testOptions { unitTests { isIncludeAndroidResources = true } }
}

dependencies {
    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
}

tasks.withType<Test>().configureEach {
    maxParallelForks = 1
    maxHeapSize = "1280m"
    systemProperty("robolectric.graphicsMode", "NATIVE")
    jvmArgs("--add-opens=java.base/java.io=ALL-UNNAMED", "--add-opens=java.base/java.lang=ALL-UNNAMED")
}
