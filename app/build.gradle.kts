/*
 * SPDX-FileCopyrightText: 2015 - 2025 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
@file:Suppress("UnstableApiUsage")

import java.util.Properties

plugins {
    id("com.osfans.trime.app-convention")
    id("com.osfans.trime.native-app-convention")
    id("com.osfans.trime.data-checksums")
    id("com.osfans.trime.native-cache-hash")
    id("com.osfans.trime.opencc-data")
    alias(libs.plugins.aboutlibraries)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kotlin.parcelize)
    alias(libs.plugins.ksp)
}

val zhuyinVersion = "1.1.1"
val zhuyinVersionCode = 10101
val pinyinVersion = "1.0.0"
val pinyinVersionCode = 10000

android {
    namespace = "com.osfans.trime"
    compileSdk = 37
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "com.osfans.trime"
        minSdk = 21
        targetSdk = 37
        // 12-22 隔空更新靠版本編號分新舊：每次編譯自動變大（1970 年起的分鐘數，比舊的 20261101 大）
        versionCode = (System.currentTimeMillis() / 60_000).toInt()
        versionName = "3.3.13"

        multiDexEnabled = true
        // 12-20 跨裝置互傳（剪貼簿、語音送 Mac）：自己用的版本預設開；注音版預設關、不帶任何位址
        buildConfigField("boolean", "ZHUYIN", "false")
        buildConfigField("String", "APP_LABEL", "\"注音鍵盤\"") // 說明和下載通知裡的名稱
        buildConfigField("boolean", "PINYIN", "false") // 12-28 拼音鍵盤：其他都跟注音鍵盤一樣（ZHUYIN 也是 true），只差說明文字
        // 位址放 local.properties 的 mac.host，不進 git
        val localProps = Properties().apply {
            rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
        }
        val macHost = localProps.getProperty("mac.host", "")
        // 12-22 App 內更新的清單網址（逗號分隔），一樣放 local.properties；公開的注音鍵盤在下面換成 GitHub
        buildConfigField("String", "UPDATE_URLS", "\"${localProps.getProperty("update.urls", "")}\"")
        buildConfigField("String", "MAC_HOST", "\"$macHost\"")
        // 01-02 語音打的字被改掉時，記「原本→改成」給自己的電腦學。公開的一律關，只有 debug（自己用的）而且 local.properties 有寫才開
        buildConfigField("boolean", "VOICE_LEARN", "false")
        buildConfigField("String", "BUILDER", "\"${project.builder}\"")
        buildConfigField("long", "BUILD_TIMESTAMP", project.buildTimestamp)
        buildConfigField("String", "BUILD_COMMIT_HASH", "\"${project.buildCommitHash}\"")
        buildConfigField("String", "BUILD_GIT_REPO", "\"${project.buildGitRepo}\"")
        buildConfigField("String", "BUILD_VERSION_NAME", "\"${project.buildVersionName}\"")
    }

    base {
        // https://www.norio.be/blog/archivesBaseName-removed-from-gradle9.html
        archivesName = "${android.defaultConfig.applicationId}-$buildVersionName"
    }

    buildFeatures {
        buildConfig = true
        viewBinding = true
        resValues = true
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig =
                project.signKeyFile?.let {
                    signingConfigs.create("release") {
                        storeFile = it
                        storePassword = project.signKeyStorePwd
                        keyAlias = project.signKeyAlias
                        keyPassword = project.signKeyPwd
                    }
                }

            resValue("string", "trime_app_name", "@string/app_name_release")
        }
        debug {
            applicationIdSuffix = ".debug"
            buildConfigField("boolean", "VOICE_LEARN", "${rootProject.file("local.properties").let { it.exists() && "voice.learn=true" in it.readLines() }}")

            resValue("string", "trime_app_name", "@string/app_name_debug")
        }
        // 12-20 注音鍵盤（給家人、可發布）：獨立 App，資料由 tools/zhuyin-assets.py 放進 src/zhuyin/assets
        create("zhuyin") {
            initWith(getByName("debug"))
            isDebuggable = false
            applicationIdSuffix = ".zhuyin"
            matchingFallbacks += listOf("debug", "release")
            buildConfigField("boolean", "ZHUYIN", "true")
            buildConfigField("boolean", "VOICE_LEARN", "false")
            buildConfigField("String", "MAC_HOST", "\"\"")
            if (!project.hasProperty("family")) buildConfigField("String", "UPDATE_URLS", "\"https://github.com/JJptt1980/zhuyin-keyboard/releases/latest/download/update.json\"")
            buildConfigField("String", "BUILD_GIT_REPO", "\"https://github.com/JJptt1980/zhuyin-keyboard\"")
            buildConfigField("String", "BUILD_VERSION_NAME", "\"$zhuyinVersion\"")
            resValue("string", "trime_app_name", "注音鍵盤")
            project.signKeyFile?.let {
                signingConfig = signingConfigs.create("zhuyin") {
                    storeFile = it
                    storePassword = project.signKeyStorePwd
                    keyAlias = project.signKeyAlias
                    keyPassword = project.signKeyPwd
                }
            }
        }
        // 12-28 拼音鍵盤（可發布）：做法跟注音鍵盤一樣，只換方案、鍵盤和名稱；資料由 tools/zhuyin-assets.py --pinyin 放進 src/pinyin/assets
        create("pinyin") {
            initWith(getByName("zhuyin"))
            applicationIdSuffix = ".pinyin"
            matchingFallbacks += listOf("debug", "release")
            buildConfigField("boolean", "PINYIN", "true")
            buildConfigField("String", "APP_LABEL", "\"拼音鍵盤\"")
            buildConfigField("String", "UPDATE_URLS", "\"https://github.com/JJptt1980/pinyin-keyboard/releases/latest/download/update.json\"")
            buildConfigField("String", "BUILD_GIT_REPO", "\"https://github.com/JJptt1980/pinyin-keyboard\"")
            buildConfigField("String", "BUILD_VERSION_NAME", "\"$pinyinVersion\"")
            resValue("string", "trime_app_name", "拼音鍵盤")
        }
        all {
            // remove META-INF/version-control-info.textproto
            @Suppress("UnstableApiUsage")
            vcsInfo.include = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    testOptions {
        unitTests.all {
            it.useJUnitPlatform()
        }
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    packaging {
        // 12-15 離線語音：whisper-cli 以 lib*.so 放進 jniLibs，要解壓到 nativeLibraryDir 才能執行
        jniLibs {
            useLegacyPackaging = true
        }
        resources {
            excludes +=
                setOf(
                    "/META-INF/*.version",
                    "/META-INF/*.kotlin_module", // cannot be excluded actually
                    "/META-INF/androidx/**",
                    "/DebugProbesKt.bin",
                    "/kotlin-tooling-metadata.json",
                )
        }
    }
}

// 注音鍵盤用自己的代號和版本號，可以跟同文、舊的家人測試版並存
androidComponents {
    // App 內更新要的權限；連家裡網路的那個只給自己用的版本和家人版
    onVariants { v ->
        val own = v.buildType == "debug" || (v.buildType == "zhuyin" && project.hasProperty("family"))
        if (own || v.buildType == "zhuyin" || v.buildType == "pinyin") v.sources.manifests.addStaticManifestFile("src/selfupdate/AndroidManifest.xml")
        if (own) v.sources.manifests.addStaticManifestFile("src/selfupdate/lan/AndroidManifest.xml")
        // 公開版的語音只用 Breeze，沒用到的 Qwen 執行檔不放進去
        if (v.buildType == "pinyin" || (v.buildType == "zhuyin" && !own)) v.packaging.jniLibs.excludes.add("**/libqwencli*.so")
    }
    onVariants(selector().withBuildType("zhuyin")) { v ->
        // -Pfamily：家人手機上的舊代號（com.osfans.trime.zhuyin），直接更新、設定和模型都留著
        if (project.hasProperty("family")) return@onVariants
        v.applicationId.set("com.jjptt.zhuyin")
        v.outputs.forEach {
            it.versionName.set(zhuyinVersion)
            it.versionCode.set(zhuyinVersionCode)
        }
    }
}

androidComponents.onVariants(androidComponents.selector().withBuildType("pinyin")) { v ->
    v.applicationId.set("com.jjptt.pinyin")
    v.sources.manifests.addStaticManifestFile("src/zhuyin/AndroidManifest.xml") // 權限規矩跟注音鍵盤同一份
    v.outputs.forEach {
        it.versionName.set(pinyinVersion)
        it.versionCode.set(pinyinVersionCode)
    }
}

// 注音版的檔案清單每次打包重做，主程式新增的資料檔才會解到手機上
val zhuyinChecksums = tasks.register<Exec>("zhuyinChecksums") {
    dependsOn("generateDataChecksums")
    commandLine("python3", rootProject.file("tools/zhuyin-assets.py").path, "--list-only")
    outputs.file("src/zhuyin/assets/checksums.json") // 沒登記的話 Gradle 會拿舊的去打包
    outputs.upToDateWhen { false }
}
tasks.matching { it.name != "zhuyinChecksums" && ("ZhuyinAssets" in it.name || "ZhuyinLint" in it.name || "lintVitalAnalyzeZhuyin" in it.name) }
    .configureEach { dependsOn(zhuyinChecksums) }

val pinyinChecksums = tasks.register<Exec>("pinyinChecksums") {
    dependsOn("generateDataChecksums")
    commandLine("python3", rootProject.file("tools/zhuyin-assets.py").path, "--pinyin", "--list-only")
    outputs.file("src/pinyin/assets/checksums.json")
    outputs.upToDateWhen { false }
}
tasks.matching { it.name != "pinyinChecksums" && ("PinyinAssets" in it.name || "PinyinLint" in it.name || "lintVitalAnalyzePinyin" in it.name) }
    .configureEach { dependsOn(pinyinChecksums) }

aboutLibraries {
    collect {
        configPath.set(file("licenses").takeIf { it.exists() })
        fetchRemoteLicense.set(false)
        fetchRemoteFunding.set(false)
        includePlatform.set(false)
    }
    export {
        excludeFields.set(
            setOf("generated", "developers", "organization", "scm", "funding", "content"),
        )
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    ksp(project(":codegen"))
    implementation(libs.kotlinx.coroutines)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.activity)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.autofill)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.navigation.fragment)
    implementation(libs.androidx.navigation.ui)
    implementation(libs.androidx.paging.runtime.ktx)
    implementation(libs.androidx.preference)
    implementation(libs.androidx.recyclerview)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.androidx.room.paging)
    implementation(libs.androidx.viewpager2)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.flexbox)
    implementation(libs.bravh)
    implementation(libs.timber)
    implementation(libs.xxpermissions)
    implementation(libs.kodein.di)
    implementation(libs.kaml)
    implementation(libs.storageaccess)
    implementation(libs.splitties.bitflags)
    implementation(libs.splitties.systemservices)
    implementation(libs.splitties.views.dsl)
    implementation(libs.splitties.views.dsl.constraintlayout)
    implementation(libs.splitties.views.dsl.coordinatorlayout)
    implementation(libs.splitties.views.dsl.recyclerview)
    implementation(libs.splitties.views.recyclerview)
    implementation(libs.aboutlibraries.core)
    implementation(libs.iconics.core)
    implementation(libs.community.material.typeface) {
        artifact { type = "aar" }
    }

    // Testing
    testImplementation(libs.junit)
    testImplementation(libs.kotest.runner.junit5)
    testImplementation(libs.kotest.assertions.core)
    androidTestImplementation(libs.junit)
}

configurations {
    all {
        // remove Baseline Profile Installer or whatever it is...
        exclude(group = "androidx.profileinstaller", module = "profileinstaller")
    }
}
