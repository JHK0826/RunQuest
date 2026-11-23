package com.runquest.app.ui

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.runquest.app.AppContainer
import com.runquest.app.RunQuestApplication
import com.runquest.app.ui.character.CharacterViewModel
import com.runquest.app.ui.history.HistoryViewModel
import com.runquest.app.ui.quest.QuestViewModel
import com.runquest.app.ui.run.RunViewModel

private fun CreationExtras.container(): AppContainer = (this[APPLICATION_KEY] as RunQuestApplication).container

/** 모든 ViewModel 을 AppContainer 의 의존성으로 생성한다. */
object AppViewModelFactory {
    val instance: ViewModelProvider.Factory = viewModelFactory {
        initializer {
            val c = container()
            RunViewModel(c.trackingController, c.locationClient, c.runRepository, c.characterRepository)
        }
        initializer { HistoryViewModel(container().runRepository) }
        initializer { CharacterViewModel(container().characterRepository, container().runRepository) }
        initializer { QuestViewModel(container().characterRepository, container().runRepository) }
    }
}
