import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    // 화면 스크린샷 (./gradlew recordRoborazziDebug → docs/screenshots/)
    alias(libs.plugins.roborazzi)
}

// Firebase(계정·동기화·랭킹)는 app/google-services.json 이 있을 때만 켠다.
// 파일이 없으면 플러그인을 적용하지 않고, 앱은 "로컬 전용 모드"로 동작한다. (README "Firebase 설정" 참고)
if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}

/**
 * 버전 관리 (Semantic Versioning).
 * 릴리스할 때는 appVersionName 만 올린다. versionCode 는 major×10000 + minor×100 + patch 로 자동 계산된다.
 * 예) 0.1.0 → 100, 0.2.3 → 203, 1.0.0 → 10000
 */
val appVersionName = "0.7.2"
val appVersionCode = appVersionName.split(".").map { it.toInt() }.let { (major, minor, patch) ->
    major * 10_000 + minor * 100 + patch
}

/**
 * 선택적 정식 서명. 환경변수(RUNQUEST_KEYSTORE_PATH 등, CI) 또는 저장소 루트의 keystore.properties(로컬, 커밋 금지)가
 * 있을 때만 release 빌드에 적용한다. 없으면 release APK 는 서명되지 않는다(배포는 디버그 서명 APK 사용).
 */
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun signingValue(env: String, prop: String): String? = System.getenv(env) ?: keystoreProps.getProperty(prop)
val releaseStoreFile = signingValue("RUNQUEST_KEYSTORE_PATH", "storeFile")

android {
    namespace = "com.runquest.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.runquest.app"
        minSdk = 26
        targetSdk = 35
        versionCode = appVersionCode
        versionName = appVersionName
    }

    signingConfigs {
        if (releaseStoreFile != null) {
            create("release") {
                storeFile = rootProject.file(releaseStoreFile)
                storePassword = signingValue("RUNQUEST_KEYSTORE_PASSWORD", "storePassword")
                keyAlias = signingValue("RUNQUEST_KEY_ALIAS", "keyAlias")
                keyPassword = signingValue("RUNQUEST_KEY_PASSWORD", "keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            // 에뮬레이터의 GPS 경로 재생(모의 위치)으로 테스트할 수 있도록 디버그 빌드에서는 허용
            buildConfigField("boolean", "ALLOW_MOCK_LOCATION", "true")
        }
        release {
            signingConfigs.findByName("release")?.let { signingConfig = it }
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            buildConfigField("boolean", "ALLOW_MOCK_LOCATION", "false")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        // Robolectric: 단위 테스트에서 Android 리소스·에셋을 쓴다
        unitTests.isIncludeAndroidResources = true
        // 가상 호환성 테스트가 Android 4개 버전(API 26·30·34·35)을 한 JVM 에 올리므로 테스트 JVM 메모리를 넉넉히 준다 (기본 512MB)
        unitTests.all { it.maxHeapSize = "1536m" }
    }
    sourceSets {
        // Room MigrationTestHelper 가 내보낸 스키마(JSON)를 에셋으로 읽는다.
        // Robolectric 은 debug 변형의 병합된 에셋을 쓰므로 debug 에만 넣는다 (release APK 에는 포함되지 않음).
        getByName("debug").assets.srcDir("$projectDir/schemas")
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.service)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.play.services.location)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.osmdroid.android)

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.googleid)

    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.ui.test.junit4)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
}
