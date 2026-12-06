package com.runquest.app

import android.app.Application
import kotlinx.coroutines.launch
import org.osmdroid.config.Configuration
import java.io.File

class RunQuestApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.startSettingsSync()
        container.startStopsSync()
        container.startRecovery()
        configureMapTiles()
    }

    private fun configureMapTiles() {
        val tileDir = File(cacheDir, "osmdroid")
        Configuration.getInstance().apply {
            load(this@RunQuestApplication, getSharedPreferences("osmdroid", MODE_PRIVATE))
            // OpenStreetMap 타일 서버 정책: User-Agent 에 앱 식별자를 넣어야 한다.
            userAgentValue = BuildConfig.APPLICATION_ID
            // 지도 타일은 캐시 폴더에 둔다. 기본 위치(앱 파일 폴더, 최대 600MB)는 기기 자동 백업에 들어가
            // 백업 용량(25MB)을 넘기므로 백업이 통째로 실패하고, 저장 공간이 부족해도 시스템이 지우지 못한다.
            osmdroidBasePath = tileDir
            osmdroidTileCache = File(tileDir, "tiles")
            tileFileSystemCacheMaxBytes = 100L * 1024 * 1024
            tileFileSystemCacheTrimBytes = 80L * 1024 * 1024
        }
        // v0.2.0 까지 쓰던 기본 위치의 타일 캐시를 지운다
        container.appScope.launch {
            listOfNotNull(getExternalFilesDir(null), filesDir)
                .map { File(it, "osmdroid") }
                .filter { it.isDirectory && it != tileDir }
                .forEach { it.deleteRecursively() }
        }
    }
}
