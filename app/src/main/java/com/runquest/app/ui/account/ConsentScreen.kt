package com.runquest.app.ui.account

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.runquest.app.domain.ConsentItem
import com.runquest.app.domain.ConsentPolicy
import com.runquest.app.domain.ConsentRecord
import com.runquest.app.ui.components.SectionCard

/**
 * 처음 시작할 때(또는 동의 내용이 바뀌었을 때) 보여 주는 동의 화면.
 * 필수 항목(처리방침·위치정보·만 14세 이상)에 모두 동의해야 시작할 수 있고, 신체 정보는 선택이다.
 */
@Composable
fun ConsentScreen(
    onAgree: (ConsentRecord) -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    renewal: Boolean = false,
) {
    var checkedNames by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val checked = checkedNames.mapNotNull { n -> ConsentItem.entries.firstOrNull { it.name == n } }.toSet()
    var expandedName by rememberSaveable { mutableStateOf<String?>(null) }
    fun set(items: Set<ConsentItem>) { checkedNames = items.map { it.name } }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(if (renewal) "동의 내용이 바뀌었어요" else "RunQuest 시작하기", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            "달린 거리를 경험치로 바꾸려면 위치정보가 필요해요. 아래 내용을 확인하고 동의해 주세요.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        SectionCard {
            val all = checked.size == ConsentItem.entries.size
            CheckRow(
                text = "모두 동의합니다",
                checked = all,
                bold = true,
                onChange = { set(if (it) ConsentItem.entries.toSet() else emptySet()) },
            )
            Text(
                "선택 항목에 동의하지 않아도 앱을 쓸 수 있어요.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 48.dp),
            )
            HorizontalDivider()
            ConsentItem.entries.forEach { item ->
                val expanded = expandedName == item.name
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CheckRow(
                        text = (if (item.required) "[필수] " else "[선택] ") + item.title,
                        checked = item in checked,
                        onChange = { on -> set(if (on) checked + item else checked - item) },
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { expandedName = if (expanded) null else item.name }) { Text(if (expanded) "접기" else "보기") }
                }
                if (expanded) {
                    Text(
                        item.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 48.dp, end = 8.dp),
                    )
                    if (item == ConsentItem.PRIVACY_POLICY) {
                        Text(
                            "처리방침 전문 보기 ›",
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(start = 48.dp).clickable(onClick = onOpenPrivacyPolicy).padding(vertical = 6.dp),
                        )
                    }
                }
            }
        }

        val ok = ConsentPolicy.canProceed(checked)
        Button(
            onClick = { ConsentPolicy.agree(checked, System.currentTimeMillis())?.let(onAgree) },
            enabled = ok,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Text("동의하고 시작") }
        if (!ok) {
            Text(
                "필수 항목에 모두 동의해야 시작할 수 있어요.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun CheckRow(
    text: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    bold: Boolean = false,
) {
    Row(
        modifier.clickable(role = Role.Checkbox) { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null, modifier = Modifier.padding(12.dp))
        Text(text, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
    }
}
