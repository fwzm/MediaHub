import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
}

/**
 * 刮削服务密钥的注入点：依次读取未跟踪的 local.properties 与 secrets.properties。
 * 两个文件都不存在 / 缺键时保持空串 —— 运行时功能降级，构建不失败，仓库不保存真实密钥。
 */
val metadataSecrets = Properties().apply {
    listOf(rootProject.file("local.properties"), rootProject.file("secrets.properties"))
        .filter { it.exists() }
        .forEach { file -> file.inputStream().use { load(it) } }
}

fun secret(name: String): String = metadataSecrets.getProperty(name)?.trim().orEmpty()

fun buildConfigString(value: String): String =
    "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

// 弹弹play 开放 API 凭据：只从本地 Gradle 属性读取（gradle.properties / -P 参数），
// 不写入仓库、不进入日志。未配置时在线弹幕保持关闭并给出明确错误。
val danDanPlayAppId = providers.gradleProperty("mediahub.dandanplay.appId")
    .orElse("")
    .get()
    .replace("\"", "")
val danDanPlayAppSecret = providers.gradleProperty("mediahub.dandanplay.appSecret")
    .orElse("")
    .get()
    .replace("\"", "")

android {
    namespace = "com.mediahub.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.mediahub.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        // Trakt 凭据注入点（条目 142/146）：缺失即空串，运行时降级为"未配置"，不崩溃。
        buildConfigField(
            "String",
            "TRAKT_CLIENT_ID",
            "\"${providers.gradleProperty("mediahub.trakt.clientId").orElse("").get()}\"",
        )
        buildConfigField(
            "String",
            "TRAKT_ACCESS_TOKEN",
            "\"${providers.gradleProperty("mediahub.trakt.accessToken").orElse("").get()}\"",
        )
        versionName = "0.1.0-alpha.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "TMDB_API_KEY", buildConfigString(secret("tmdb.apiKey")))
        buildConfigField("String", "MDBLIST_API_KEY", buildConfigString(secret("mdblist.apiKey")))
        buildConfigField("String", "DANDANPLAY_APP_ID", "\"$danDanPlayAppId\"")
        buildConfigField("String", "DANDANPLAY_APP_SECRET", "\"$danDanPlayAppSecret\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:model"))
    implementation(project(":core:network"))
    implementation(project(":core:database"))
    implementation(project(":core:security"))
    implementation(project(":core:logging"))
    implementation(project(":core:danmaku"))
    implementation(project(":core:ui"))
    implementation(project(":metadata"))
    implementation(libs.room.runtime)

    implementation(project(":player:engine"))
    implementation(project(":player:compatibility"))
    implementation(project(":player:mpv"))

    implementation(project(":provider:api"))
    implementation(project(":provider:base"))
    implementation(project(":provider:emby"))
    implementation(project(":provider:jellyfin"))
    implementation(project(":provider:webdav"))
    implementation(project(":provider:local"))
    implementation(project(":provider:iptv"))
    implementation(project(":core:download"))

    implementation(project(":feature:home"))
    implementation(project(":feature:server"))
    implementation(project(":feature:library"))
    implementation(project(":feature:detail"))
    implementation(project(":feature:search"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:stats"))
    implementation(project(":feature:player"))
    implementation(project(":core:trakt"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.datastore.preferences)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.coil.compose)
    implementation(libs.coil.video)

    testImplementation(libs.okhttp.mockwebserver)
    // A2-6 联合链路测试（WebDavJointChainTest）：真实 VM/Registry/Factory + Robolectric。
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.kotlinx.coroutines.test)
    // PlaybackEnginePort.subtitleCues 签名含 media3 CueGroup：测试内实现引擎端口需可解析该类型。
    testImplementation(libs.media3.common)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.uiautomator)
    // Optional native capability probe uses the exact same pinned AAR as production.
    androidTestImplementation(libs.libmpv.android)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.okhttp.mockwebserver)
}
