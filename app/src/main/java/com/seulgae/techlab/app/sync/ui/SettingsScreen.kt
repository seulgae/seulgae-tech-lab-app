package com.seulgae.techlab.app.sync.ui

import android.widget.Toast
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.seulgae.techlab.app.TechLabApp
import com.seulgae.techlab.app.study.ui.StudyTopBar
import com.seulgae.techlab.app.study.ui.copyText
import com.seulgae.techlab.app.sync.PushStatus
import com.seulgae.techlab.app.sync.SyncApplier
import com.seulgae.techlab.app.sync.data.SyncConflictEntity
import com.seulgae.techlab.app.ui.formatDate
import com.seulgae.techlab.app.ui.theme.TechLabTokens
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val TIME = DateTimeFormatter.ofPattern("MM.dd HH:mm")

/**
 * 설정 화면(설계 5.4·8장 5단계): 서버 주소, 로그인·로그아웃, 동기화 상태·지금 동기화, 충돌 기록.
 *
 * @author 길태형
 * @version 1.0, 동기화
 */
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val container = (LocalContext.current.applicationContext as TechLabApp).container
    val vm: SettingsViewModel = viewModel(factory = SettingsViewModel.factory(container))
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var url by rememberSaveable { mutableStateOf("") }
    var urlLoaded by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    LaunchedEffect(state.serverUrl) {
        /* 저장된 주소를 처음 한 번만 칸에 넣는다(입력 중에 덮지 않도록) */
        if (!urlLoaded && state.serverUrl.isNotEmpty()) {
            url = state.serverUrl
            urlLoaded = true
        }
    }

    Scaffold(containerColor = TechLabTokens.paper, topBar = { StudyTopBar("설정", onBack) }) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Section("서버") }
            item {
                OutlinedTextField(
                    url, { url = it },
                    label = { Text("서버 주소") },
                    supportingText = { Text("PC 서버 주소. 바꾸면 다시 로그인하고 처음부터 받습니다.") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                OutlinedButton(onClick = { vm.saveServerUrl(url) }, enabled = url.trim() != state.serverUrl.trim()) { Text("주소 저장") }
            }
            item { Section("로그인") }
            if (state.loggedIn) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("로그인됨", color = TechLabTokens.ok, modifier = Modifier.weight(1f))
                        OutlinedButton(onClick = vm::logout) { Text("로그아웃") }
                    }
                }
            } else {
                item {
                    OutlinedTextField(
                        password, { password = it },
                        label = { Text("블로그 비밀번호") },
                        supportingText = { Text("비밀번호는 저장하지 않고, 받은 앱 토큰만 암호화해 둡니다.") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                item {
                    Button(
                        onClick = {
                            vm.login(password)
                            password = ""
                        },
                        enabled = password.isNotEmpty() && !state.busy,
                        colors = ButtonDefaults.buttonColors(containerColor = TechLabTokens.accent, contentColor = TechLabTokens.accentInk),
                    ) { Text(if (state.busy) "로그인 중…" else "로그인") }
                }
            }
            state.error?.let { item { Text(it, color = TechLabTokens.danger, style = MaterialTheme.typography.bodyMedium) } }
            item { Section("동기화") }
            item { StatusBlock(state, onSync = vm::syncNow) }
            item { Section("충돌 기록 ${state.conflicts.size}") }
            if (state.conflicts.isEmpty()) {
                item { Text("충돌로 진 내용이 없습니다.", color = TechLabTokens.ink2, style = MaterialTheme.typography.bodyMedium) }
            }
            items(state.conflicts, key = { it.id }) { c ->
                ConflictRow(
                    c,
                    onCopy = {
                        val ok = copyText(context, c.dataJson)
                        Toast.makeText(context, if (ok) "복사했습니다." else "복사하지 못했습니다.", Toast.LENGTH_SHORT).show()
                    },
                    onRestore = { vm.restore(c) },
                    onDismiss = { vm.dismiss(c) },
                )
            }
            item { Text(" ") }
        }
    }
}

@Composable
private fun Section(title: String) {
    Column(Modifier.padding(top = 8.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = TechLabTokens.ink)
        HorizontalDivider(Modifier.padding(top = 4.dp), color = TechLabTokens.line)
    }
}

@Composable
private fun StatusBlock(state: SettingsState, onSync: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            when {
                state.running -> "동기화 중…"
                state.pending > 0 -> "올릴 변경 ${state.pending}개"
                else -> "올릴 변경 없음"
            },
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            "마지막 동기화: " + (state.lastSyncAt?.let { TIME.format(it.atZone(ZoneId.systemDefault())) } ?: "아직 없음"),
            color = TechLabTokens.ink2, style = MaterialTheme.typography.bodySmall,
        )
        state.lastMessage?.let { Text(it, color = TechLabTokens.ink2, style = MaterialTheme.typography.bodySmall) }
        Button(
            onClick = onSync,
            enabled = state.loggedIn && !state.running,
            colors = ButtonDefaults.buttonColors(containerColor = TechLabTokens.accent, contentColor = TechLabTokens.accentInk),
        ) { Text("지금 동기화") }
        Text(
            "앱을 열 때·돌아올 때·문제 풀이를 마칠 때, 그리고 15분마다 자동으로 합니다. 서버가 꺼져 있으면 폰에만 저장합니다.",
            color = TechLabTokens.ink2, style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun ConflictRow(c: SyncConflictEntity, onCopy: () -> Unit, onRestore: () -> Unit, onDismiss: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().border(1.dp, TechLabTokens.line, RoundedCornerShape(TechLabTokens.radius)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(c.title, style = MaterialTheme.typography.bodyLarge)
        Text(
            SyncApplier.typeLabel(c.type) + " · " +
                (if (c.kind == PushStatus.SERVER_WON) "서버 내용이 이겨 폰에서 고친 내용이 밀림" else "폰 내용이 이겨 서버의 이전 내용이 밀림") +
                " · " + formatDate(c.createdAt),
            color = TechLabTokens.ink2, style = MaterialTheme.typography.bodySmall,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = onRestore) { Text("되살리기") }
            TextButton(onClick = onCopy) { Text("복사") }
            TextButton(onClick = onDismiss) { Text("지우기", color = TechLabTokens.danger) }
        }
    }
}
