package com.runquest.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.runquest.app.domain.BodyProfile
import com.runquest.app.domain.BodyProfileValidator
import com.runquest.app.domain.ProfileErrors
import com.runquest.app.domain.Sex
import com.runquest.app.ui.theme.Danger
import java.time.LocalDate

private fun Double.plain(): String = if (this % 1.0 == 0.0) toLong().toString() else toString()

/**
 * 키·몸무게·출생 연도·성별 입력 창. 첫 러닝 전과 캐릭터 화면에서 함께 쓴다.
 *
 * @param initial 기존 값 (없으면 빈 칸)
 * @param title 창 제목
 * @param message 제목 아래 안내 문구
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileDialog(
    initial: BodyProfile?,
    onSave: (BodyProfile) -> Unit,
    onDismiss: () -> Unit,
    title: String = "신체 정보",
    message: String? = null,
    confirmLabel: String = "저장",
) {
    var height by remember { mutableStateOf(initial?.heightCm?.plain() ?: "") }
    var weight by remember { mutableStateOf(initial?.weightKg?.plain() ?: "") }
    var birthYear by remember { mutableStateOf(initial?.birthYear?.toString() ?: "") }
    var sex by remember { mutableStateOf(initial?.sex) }
    var errors by remember { mutableStateOf(ProfileErrors()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                message?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                NumberField("키 (cm)", height, errors.height, KeyboardType.Decimal) { height = it }
                NumberField("몸무게 (kg)", weight, errors.weight, KeyboardType.Decimal) { weight = it }
                NumberField("출생 연도 (예: 2001)", birthYear, errors.birthYear, KeyboardType.Number) { birthYear = it }
                Text("성별", style = MaterialTheme.typography.labelLarge)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    Sex.entries.forEachIndexed { i, option ->
                        SegmentedButton(
                            selected = sex == option,
                            onClick = { sex = option },
                            shape = SegmentedButtonDefaults.itemShape(index = i, count = Sex.entries.size),
                        ) { Text(option.label) }
                    }
                }
                errors.sex?.let { Text(it, color = Danger, style = MaterialTheme.typography.bodySmall) }
                Text(
                    "몸무게는 칼로리 계산에, 키·나이·성별은 BMI와 기초대사량 계산에 쓰입니다. 정보는 기기 안에만 저장됩니다.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val (profile, e) = BodyProfileValidator.validate(height, weight, birthYear, sex, LocalDate.now())
                errors = e
                if (profile != null) onSave(profile)
            }) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}

@Composable
private fun NumberField(
    label: String,
    value: String,
    error: String?,
    keyboardType: KeyboardType,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { input -> onChange(input.filter { it.isDigit() || it == '.' }.take(6)) },
        label = { Text(label) },
        singleLine = true,
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Next),
        modifier = Modifier.fillMaxWidth(),
    )
}
