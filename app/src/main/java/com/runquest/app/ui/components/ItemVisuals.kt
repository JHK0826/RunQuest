package com.runquest.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.runquest.app.R
import com.runquest.app.domain.EquipmentSlot
import com.runquest.app.domain.Item
import com.runquest.app.domain.Rarity
import com.runquest.app.ui.theme.AppTheme

/** 등급 색 (현재 테마의 라이트·다크 값) */
val Rarity.color: Color
    @Composable @ReadOnlyComposable get() = AppTheme.colors.rarity(this)

/** 아이콘 키(템플릿 id) → game-icons.net 에서 변환한 VectorDrawable */
@DrawableRes
fun itemIconRes(iconKey: String?): Int = when (iconKey) {
    "broadsword" -> R.drawable.item_broadsword
    "battle_axe" -> R.drawable.item_battle_axe
    "plain_dagger" -> R.drawable.item_plain_dagger
    "wizard_staff" -> R.drawable.item_wizard_staff
    "bow_arrow" -> R.drawable.item_bow_arrow
    "spiked_mace" -> R.drawable.item_spiked_mace
    "breastplate" -> R.drawable.item_breastplate
    "leather_armor" -> R.drawable.item_leather_armor
    "scale_mail" -> R.drawable.item_scale_mail
    "running_shoe" -> R.drawable.item_running_shoe
    "boots" -> R.drawable.item_boots
    "gloves" -> R.drawable.item_gloves
    "winter_gloves" -> R.drawable.item_winter_gloves
    "gauntlet" -> R.drawable.item_gauntlet
    "primitive_necklace" -> R.drawable.item_primitive_necklace
    "heart_necklace" -> R.drawable.item_heart_necklace
    "gem_pendant" -> R.drawable.item_gem_pendant
    "gem_necklace" -> R.drawable.item_gem_necklace
    "earrings" -> R.drawable.item_earrings
    "drop_earrings" -> R.drawable.item_drop_earrings
    "pearl_earring" -> R.drawable.item_pearl_earring
    "crystal_earrings" -> R.drawable.item_crystal_earrings
    else -> R.drawable.ic_loot_chest
}

/** 빈 장착 칸에 흐리게 보여줄 부위 대표 아이콘 */
@DrawableRes
fun slotIconRes(slot: EquipmentSlot): Int = when (slot) {
    EquipmentSlot.WEAPON -> R.drawable.item_broadsword
    EquipmentSlot.ARMOR -> R.drawable.item_breastplate
    EquipmentSlot.SHOES -> R.drawable.item_running_shoe
    EquipmentSlot.GLOVES -> R.drawable.item_gloves
    EquipmentSlot.NECKLACE -> R.drawable.item_gem_pendant
    EquipmentSlot.EARRING -> R.drawable.item_earrings
}

/** 등급 색 아이콘 (테두리·배경도 등급 색) */
@Composable
fun RarityIcon(iconKey: String?, rarity: Rarity, size: Dp, modifier: Modifier = Modifier) {
    val c = rarity.color
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(size / 5))
            .background(c.copy(alpha = 0.15f))
            .border(2.dp, c, RoundedCornerShape(size / 5)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(itemIconRes(iconKey)), contentDescription = null, tint = c, modifier = Modifier.size(size * 0.7f))
    }
}

/** 아이템 칸: 등급 색 아이콘 + 강화 "+N" 배지 + 장착 "E" 배지 */
@Composable
fun ItemIcon(item: Item, size: Dp = 56.dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size)) {
        RarityIcon(item.template?.iconKey, item.rarity, size)
        if (item.enhanceLevel > 0) {
            Badge("+${item.enhanceLevel}", AppTheme.colors.overlay, AppTheme.colors.onOverlay, Modifier.align(Alignment.TopEnd))
        }
        if (item.equipped) {
            Badge("E", MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary, Modifier.align(Alignment.BottomStart))
        }
    }
}

/** 빈 장착 칸 */
@Composable
fun EmptySlotIcon(slot: EquipmentSlot, size: Dp = 56.dp, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(size / 5))
            .border(2.dp, c, RoundedCornerShape(size / 5)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(slotIconRes(slot)), contentDescription = slot.label, tint = c, modifier = Modifier.size(size * 0.6f))
    }
}

@Composable
private fun Badge(text: String, bg: Color, fg: Color, modifier: Modifier) {
    Text(
        text,
        modifier = modifier
            .padding(2.dp)
            .background(bg, RoundedCornerShape(4.dp))
            .padding(horizontal = 4.dp),
        color = fg,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
    )
}

/** 골드 아이콘 + 숫자 */
@Composable
fun GoldIcon(size: Dp = 18.dp, modifier: Modifier = Modifier) {
    Icon(painterResource(R.drawable.ic_gold), contentDescription = "골드", tint = AppTheme.colors.reward, modifier = modifier.size(size))
}
