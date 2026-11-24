package com.runquest.app

import android.app.Application
import org.osmdroid.config.Configuration

class RunQuestApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.startSettingsSync()
        container.startRecovery()

        // OpenStreetMap 타일 서버 정책: User-Agent 에 앱 식별자를 넣어야 한다.
        Configuration.getInstance().apply {
            load(this@RunQuestApplication, getSharedPreferences("osmdroid", MODE_PRIVATE))
            userAgentValue = BuildConfig.APPLICATION_ID
        }
    }
}
