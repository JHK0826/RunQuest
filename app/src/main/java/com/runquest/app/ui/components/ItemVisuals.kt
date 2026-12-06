package com.runquest.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.runquest.app.R
import com.runquest.app.domain.EquipmentSlot
import com.runquest.app.domain.Item
import com.runquest.app.domain.ItemTemplate
import com.runquest.app.domain.ItemTiers
import com.runquest.app.domain.Rarity
import com.runquest.app.ui.theme.AppTheme

/** 등급 색 (현재 테마의 라이트·다크 값) */
val Rarity.color: Color
    @Composable @ReadOnlyComposable get() = AppTheme.colors.rarity(this)

/**
 * 아이템 아이콘 (직접 그린 16×16 픽셀 아트, 임시). 모양은 무기 6종과 부위 5종, 재질은 착용 레벨 구간([ItemTiers])을 따른다.
 * - 무기: 나무 → 구리 → 사철 → 철 → 강철 / 방어구·신발·장갑: 나무 → 가죽 → 사슬 → 철 → 판금
 * - 목걸이·귀고리: 나무 → 구리 → 철 → 은 → 금
 * 생성: tools/pixel_sprites.py → res/drawable-nodpi/pixel_item_{모양}_{재질}.png
 */
object ItemIcons {
    private val sword = listOf(
        R.drawable.pixel_item_sword_wood, R.drawable.pixel_item_sword_copper, R.drawable.pixel_item_sword_ironsand, R.drawable.pixel_item_sword_iron, R.drawable.pixel_item_sword_steel,
    )
    private val axe = listOf(
        R.drawable.pixel_item_axe_wood, R.drawable.pixel_item_axe_copper, R.drawable.pixel_item_axe_ironsand, R.drawable.pixel_item_axe_iron, R.drawable.pixel_item_axe_steel,
    )
    private val dagger = listOf(
        R.drawable.pixel_item_dagger_wood, R.drawable.pixel_item_dagger_copper, R.drawable.pixel_item_dagger_ironsand, R.drawable.pixel_item_dagger_iron, R.drawable.pixel_item_dagger_steel,
    )
    private val staff = listOf(
        R.drawable.pixel_item_staff_wood, R.drawable.pixel_item_staff_copper, R.drawable.pixel_item_staff_ironsand, R.drawable.pixel_item_staff_iron, R.drawable.pixel_item_staff_steel,
    )
    private val bow = listOf(
        R.drawable.pixel_item_bow_wood, R.drawable.pixel_item_bow_copper, R.drawable.pixel_item_bow_ironsand, R.drawable.pixel_item_bow_iron, R.drawable.pixel_item_bow_steel,
    )
    private val mace = listOf(
        R.drawable.pixel_item_mace_wood, R.drawable.pixel_item_mace_copper, R.drawable.pixel_item_mace_ironsand, R.drawable.pixel_item_mace_iron, R.drawable.pixel_item_mace_steel,
    )
    private val armor = listOf(
        R.drawable.pixel_item_armor_wood, R.drawable.pixel_item_armor_leather, R.drawable.pixel_item_armor_chain, R.drawable.pixel_item_armor_iron, R.drawable.pixel_item_armor_plate,
    )
    private val shoes = listOf(
        R.drawable.pixel_item_shoes_wood, R.drawable.pixel_item_shoes_leather, R.drawable.pixel_item_shoes_chain, R.drawable.pixel_item_shoes_iron, R.drawable.pixel_item_shoes_plate,
    )
    private val gloves = listOf(
        R.drawable.pixel_item_gloves_wood, R.drawable.pixel_item_gloves_leather, R.drawable.pixel_item_gloves_chain, R.drawable.pixel_item_gloves_iron, R.drawable.pixel_item_gloves_plate,
    )
    private val necklace = listOf(
        R.drawable.pixel_item_necklace_wood, R.drawable.pixel_item_necklace_copper, R.drawable.pixel_item_necklace_iron, R.drawable.pixel_item_necklace_silver, R.drawable.pixel_item_necklace_gold,
    )
    private val earring = listOf(
        R.drawable.pixel_item_earring_wood, R.drawable.pixel_item_earring_copper, R.drawable.pixel_item_earring_iron, R.drawable.pixel_item_earring_silver, R.drawable.pixel_item_earring_gold,
    )

    /** 무기는 템플릿(아이콘 키)마다, 나머지는 부위마다 모양이 하나 */
    private val weapons = mapOf(
        "broadsword" to sword, "battle_axe" to axe, "plain_dagger" to dagger,
        "wizard_staff" to staff, "bow_arrow" to bow, "spiked_mace" to mace,
    )
    private val slots = mapOf(
        EquipmentSlot.WEAPON to sword, EquipmentSlot.ARMOR to armor, EquipmentSlot.SHOES to shoes,
        EquipmentSlot.GLOVES to gloves, EquipmentSlot.NECKLACE to necklace, EquipmentSlot.EARRING to earring,
    )

    /** 착용 레벨 구간 순서의 아이콘 5장. 모르는 템플릿이면 null */
    fun tiers(template: ItemTemplate?): List<Int>? = when {
        template == null -> null
        template.slot == EquipmentSlot.WEAPON -> weapons[template.iconKey] ?: sword
        else -> slots.getValue(template.slot)
    }

    /** [level] = 아이템이 떨어질 때의 레벨 */
    @DrawableRes
    fun res(template: ItemTemplate?, level: Int): Int = tiers(template)?.get(ItemTiers.index(level)) ?: PixelSprites.chest

    /** 빈 장착 칸에 흐리게 보여 줄 부위 대표 아이콘 */
    @DrawableRes
    fun forSlot(slot: EquipmentSlot): Int = slots.getValue(slot).first()
}

/** 아이템 아이콘: 등급 색 테두리·옅은 배경 위에, 착용 레벨 구간의 재질로 그린 픽셀 아이콘 */
@Composable
fun RarityIcon(template: ItemTemplate?, rarity: Rarity, level: Int, size: Dp, modifier: Modifier = Modifier) {
    RarityBox(rarity, size, modifier) {
        PixelImage(ItemIcons.res(template, level), contentDescription = null, size = size * 0.7f)
    }
}

/** 등급 색 테두리·옅은 배경 칸 (아이템·펫 아이콘) */
@Composable
internal fun RarityBox(rarity: Rarity, size: Dp, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val c = rarity.color
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(size / 5))
            .background(c.copy(alpha = 0.15f))
            .border(2.dp, c, RoundedCornerShape(size / 5)),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/** 아이템 칸: 등급 색 아이콘 + 강화 "+N" 배지 + 장착 "E" 배지 */
@Composable
fun ItemIcon(item: Item, size: Dp = 56.dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size)) {
        RarityIcon(item.template, item.rarity, item.level, size)
        if (item.enhanceLevel > 0) {
            Badge("+${item.enhanceLevel}", AppTheme.colors.overlay, AppTheme.colors.onOverlay, Modifier.align(Alignment.TopEnd))
        }
        if (item.equipped) {
            Badge("E", MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary, Modifier.align(Alignment.BottomStart))
        }
        if (item.locked) {
            Icon(
                Icons.Default.Lock,
                contentDescription = "잠김",
                tint = AppTheme.colors.onOverlay,
                modifier = Modifier.align(Alignment.BottomEnd).padding(2.dp)
                    .background(AppTheme.colors.overlay, RoundedCornerShape(4.dp)).padding(2.dp).size(size / 6),
            )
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
        PixelImage(
            ItemIcons.forSlot(slot),
            contentDescription = slot.label,
            size = size * 0.6f,
            alpha = 0.35f,
            colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }),
        )
    }
}

/** 아이콘 모서리의 작은 글자 배지 (강화 "+N", 장착 "E", 동행 등) */
@Composable
internal fun Badge(text: String, bg: Color, fg: Color, modifier: Modifier) {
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

/** 골드 아이콘 (픽셀 코인) */
@Composable
fun GoldIcon(size: Dp = 18.dp, modifier: Modifier = Modifier) {
    PixelImage(PixelSprites.coin, contentDescription = "골드", size = size, modifier = modifier)
}
