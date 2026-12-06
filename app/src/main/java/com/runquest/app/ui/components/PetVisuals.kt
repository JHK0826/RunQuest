package com.runquest.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.runquest.app.domain.Pet
import com.runquest.app.domain.Rarity
import com.runquest.app.ui.theme.AppTheme

/** 펫 칸: 등급 색 칸 위의 펫 그림 + 강화 "+N" 배지 + "동행" 배지 */
@Composable
fun PetIcon(pet: Pet, size: Dp = 56.dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size)) {
        RarityBox(pet.rarity, size) {
            PixelImage(PixelSprites.pet(pet.species), contentDescription = null, size = size * 0.75f)
        }
        if (pet.enhanceLevel > 0) {
            Badge("+${pet.enhanceLevel}", AppTheme.colors.overlay, AppTheme.colors.onOverlay, Modifier.align(Alignment.TopEnd))
        }
        if (pet.companion) {
            Badge("동행", MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary, Modifier.align(Alignment.BottomStart))
        }
    }
}

/** 알 (등급 색 무늬, 16×16) */
@Composable
fun EggIcon(rarity: Rarity, size: Dp, modifier: Modifier = Modifier, contentDescription: String? = "${rarity.label} 알") {
    PixelImage(PixelSprites.egg(rarity), contentDescription, size, modifier)
}
