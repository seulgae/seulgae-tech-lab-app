package com.seulgae.techlab.app.post.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.seulgae.techlab.app.TechLabApp
import com.seulgae.techlab.app.post.PostStatus
import com.seulgae.techlab.app.ui.theme.TechLabTokens

/**
 * 글쓰기·수정. 저장 안 하고 나가려 하면 확인한다. 수정 중에는 주소(slug)를 바꿀 수 없다.
 *
 * @author 길태형
 * @version 1.0, 로컬 글 화면
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WriteScreen(editSlug: String?, onBack: () -> Unit, onSaved: (String) -> Unit) {
    val container = (LocalContext.current.applicationContext as TechLabApp).container
    val vm: WriteViewModel = viewModel(key = "write-${editSlug.orEmpty()}", factory = WriteViewModel.factory(container, editSlug))
    val form by vm.form.collectAsStateWithLifecycle()
    val dirty by vm.dirty.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val saving by vm.saving.collectAsStateWithLifecycle()
    val saved by vm.saved.collectAsStateWithLifecycle()
    val labels by vm.categoryLabels.collectAsStateWithLifecycle()
    var confirmLeave by remember { mutableStateOf(false) }

    LaunchedEffect(saved) {
        saved?.let {
            vm.clearSaved()
            onSaved(it)
        }
    }
    val tryLeave = { if (dirty) confirmLeave = true else onBack() }
    BackHandler(onBack = tryLeave)

    Scaffold(
        containerColor = TechLabTokens.paper,
        topBar = {
            TopAppBar(
                title = { Text(if (vm.isEdit) "글 수정" else "글쓰기", style = MaterialTheme.typography.titleMedium) },
                navigationIcon = {
                    IconButton(onClick = tryLeave) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "뒤로") }
                },
                actions = { TextButton(onClick = vm::save, enabled = !saving) { Text("저장") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = TechLabTokens.paper),
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            error?.let { Text(it, color = TechLabTokens.danger, style = MaterialTheme.typography.bodyMedium) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(PostStatus.DRAFT, PostStatus.DONE).forEach { s ->
                    FilterChip(selected = form.status == s, onClick = { vm.change(form.copy(status = s)) }, label = { Text(s.label) })
                }
            }
            OutlinedTextField(
                value = form.slug,
                onValueChange = { vm.change(form.copy(slug = it)) },
                label = { Text("주소(slug)") },
                supportingText = { Text(if (vm.isEdit) "주소는 바꿀 수 없습니다." else "영문 소문자·숫자·하이픈, 예: spring-transaction") },
                enabled = !vm.isEdit,
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    keyboardType = KeyboardType.Ascii,
                    autoCorrectEnabled = false,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                form.title, { vm.change(form.copy(title = it)) },
                label = { Text("제목") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(form.summary, { vm.change(form.copy(summary = it)) }, label = { Text("요약") }, modifier = Modifier.fillMaxWidth())
            CategoryField(form.categoryName, labels) { vm.change(form.copy(categoryName = it)) }
            OutlinedTextField(
                form.tagsText, { vm.change(form.copy(tagsText = it)) },
                label = { Text("태그") }, supportingText = { Text("쉼표로 나눠 입력") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                form.bodyMd, { vm.change(form.copy(bodyMd = it)) },
                label = { Text("본문(마크다운)") },
                modifier = Modifier.fillMaxWidth().heightIn(min = 320.dp),
            )
        }
    }

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text("저장하지 않고 나갈까요?") },
            text = { Text("고친 내용이 사라집니다.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmLeave = false
                    onBack()
                }) { Text("나가기", color = TechLabTokens.danger) }
            },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("계속 쓰기") } },
        )
    }
}

/* 카테고리: 직접 입력하거나 기존 이름 중에서 고른다(새 이름이면 저장할 때 만들어진다). */
@Composable
private fun CategoryField(value: String, labels: List<String>, onChange: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val matches = labels.filter { it.contains(value.trim(), ignoreCase = true) && it != value }
    val show = expanded && matches.isNotEmpty()
    Box {
        OutlinedTextField(
            value = value,
            onValueChange = {
                onChange(it)
                expanded = true
            },
            label = { Text("카테고리") },
            supportingText = { Text("새 이름이면 저장할 때 만들어집니다.") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        /* 입력하면서 고를 수 있게 포커스를 뺏지 않는 메뉴 */
        DropdownMenu(expanded = show, onDismissRequest = { expanded = false }, properties = PopupProperties(focusable = false)) {
            matches.forEach { label ->
                DropdownMenuItem(text = { Text(label) }, onClick = {
                    onChange(label)
                    expanded = false
                })
            }
        }
    }
}
