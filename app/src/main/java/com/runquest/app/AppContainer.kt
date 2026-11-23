package com.runquest.app

import android.content.Context
import com.runquest.app.data.db.AppDatabase
import com.runquest.app.data.location.LocationClient
import com.runquest.app.data.repository.CharacterRepository
import com.runquest.app.data.repository.ItemRepository
import com.runquest.app.data.repository.RunRepository
import com.runquest.app.domain.FilterConfig
import com.runquest.app.domain.RandomLootRoller
import com.runquest.app.service.TrackingController
import com.runquest.app.service.TrackingManager

/** 간단한 수동 의존성 주입 컨테이너. 앱 전체에서 하나만 존재한다. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: AppDatabase by lazy { AppDatabase.create(appContext) }
    val locationClient: LocationClient by lazy { LocationClient(appContext) }
    val runRepository: RunRepository by lazy { RunRepository(database) }
    val characterRepository: CharacterRepository by lazy { CharacterRepository(database) }
    val itemRepository: ItemRepository by lazy { ItemRepository(database) }

    val trackingManager: TrackingManager by lazy {
        TrackingManager(FilterConfig(allowMock = BuildConfig.ALLOW_MOCK_LOCATION), RandomLootRoller())
    }
    val trackingController: TrackingController by lazy { TrackingController(appContext, trackingManager) }
}
