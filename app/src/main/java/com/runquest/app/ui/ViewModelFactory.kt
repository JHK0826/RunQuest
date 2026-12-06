package com.runquest.app.ui

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.runquest.app.AppContainer
import com.runquest.app.RunQuestApplication
import com.runquest.app.ui.account.AccountViewModel
import com.runquest.app.ui.account.SessionViewModel
import com.runquest.app.ui.character.CharacterViewModel
import com.runquest.app.ui.character.HeroViewModel
import com.runquest.app.ui.settings.SettingsViewModel
import com.runquest.app.ui.social.LeaderboardViewModel
import com.runquest.app.ui.history.HistoryViewModel
import com.runquest.app.ui.inventory.InventoryViewModel
import com.runquest.app.ui.inventory.PetSynthesisViewModel
import com.runquest.app.ui.inventory.PetViewModel
import com.runquest.app.ui.inventory.SynthesisViewModel
import com.runquest.app.ui.quest.QuestViewModel
import com.runquest.app.ui.quest.RaidViewModel
import com.runquest.app.ui.quest.DungeonViewModel
import com.runquest.app.ui.quest.WorldBossSource
import com.runquest.app.ui.run.RunViewModel

private fun CreationExtras.container(): AppContainer = (this[APPLICATION_KEY] as RunQuestApplication).container

/** 모든 ViewModel 을 AppContainer 의 의존성으로 생성한다. */
object AppViewModelFactory {
    val instance: ViewModelProvider.Factory = viewModelFactory {
        initializer {
            val c = container()
            RunViewModel(
                c.trackingController, c.locationClient, c.runRepository, c.characterRepository, c.appSettings, c.appScope,
                stopRepository = c.stopRepository, petRepository = c.petRepository,
            )
        }
        initializer { HistoryViewModel(container().runRepository, container().itemRepository) }
        initializer {
            val c = container()
            CharacterViewModel(c.characterRepository, c.runRepository, c.itemRepository, c.appSettings, c.petRepository)
        }
        initializer { InventoryViewModel(container().itemRepository, container().characterRepository, container().petRepository) }
        initializer { SynthesisViewModel(container().itemRepository) }
        initializer { PetViewModel(container().petRepository, container().characterRepository, container().itemRepository) }
        initializer { PetSynthesisViewModel(container().petRepository) }
        initializer {
            val c = container()
            SessionViewModel(c.authRepository, c.firebase, c.localDataStore, c.appSettings)
        }
        initializer {
            val c = container()
            AccountViewModel(c.authRepository, c.firebase, c.accountPrefs, c.localDataStore)
        }
        initializer { LeaderboardViewModel(container().authRepository, container().firebase, container().appSettings, container().characterRepository) }
        initializer {
            val app = this[APPLICATION_KEY] as RunQuestApplication
            val c = app.container
            SettingsViewModel(app, c.appSettings, c.stepCounter, c.firebase, c.authRepository, c.characterRepository)
        }
        initializer { QuestViewModel(container().characterRepository, container().runRepository) }
        initializer {
            val c = container()
            DungeonViewModel(c.characterRepository, c.runRepository, c.itemRepository, c.dungeonRepository, petRepository = c.petRepository)
        }
        initializer {
            val c = container()
            val fb = c.firebase
            val uid = c.authRepository.currentUser.value?.uid
            val source = if (fb != null && uid != null) {
                object : WorldBossSource {
                    override suspend fun top(weekKey: String) = fb.socialRepository.worldBossTop(weekKey)
                    override suspend fun me(weekKey: String) = fb.socialRepository.worldBossMe(uid, weekKey)
                    override suspend fun totals(weekKey: String) = fb.socialRepository.worldBossTotals(weekKey)
                }
            } else {
                null
            }
            RaidViewModel(
                c.characterRepository, c.runRepository, c.itemRepository, c.raidRewardRepository, source,
                optedOut = { !c.appSettings.settings.value.joinLeaderboard },
                petRepository = c.petRepository,
            )
        }
        initializer { HeroViewModel(container().characterRepository, container().trackingController, container().appSettings) }
    }
}
