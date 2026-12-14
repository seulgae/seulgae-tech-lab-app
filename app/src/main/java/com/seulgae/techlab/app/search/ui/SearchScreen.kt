package com.seulgae.techlab.app.search.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.seulgae.techlab.app.TechLabApp
import com.seulgae.techlab.app.ui.PostRow
import com.seulgae.techlab.app.ui.theme.TechLabTokens

/**
 * 검색 화면(웹 `/search` 와 같은 흐름): 뒤로·검색창, 검색 전엔 최근 검색어(지우기·전체 삭제·끄기), 검색하면 결과.
 *
 * @author 길태형
 * @version 1.0, 로컬 글 화면
 */
@Composable
fun SearchScreen(onBack: () -> Unit, onOpenPost: (String) -> Unit) {
    val container = (LocalContext.current.applicationContext as TechLabApp).container
    val vm: SearchViewModel = viewModel(factory = SearchViewModel.factory(container))
    val results by vm.results.collectAsStateWithLifecycle()
    val submitted by vm.submitted.collectAsStateWithLifecycle()
    val recent by vm.recent.collectAsStateWithLifecycle()
    val off by vm.recentOff.collectAsStateWithLifecycle()
    var input by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(Unit) { if (vm.results.value == null) focus.requestFocus() }
    val search = { q: String ->
        input = q
        vm.submit(q)
        focusManager.clearFocus()
    }

    Scaffold(containerColor = TechLabTokens.paper) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            item {
                Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "뒤로") }
                    OutlinedTextField(
                        value = input,
                        onValueChange = {
                            input = it
                            if (it.isBlank()) vm.clearResults()
                        },
                        placeholder = { Text("이 블로그에서 검색") },
                        singleLine = true,
                        shape = RoundedCornerShape(24.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { search(input) }),
                        modifier = Modifier.weight(1f).focusRequester(focus),
                    )
                }
            }
            val found = results
            if (found != null) {
                item {
                    Text(
                        "'$submitted' 검색 결과 ${found.size}건",
                        style = MaterialTheme.typography.labelMedium,
                        color = TechLabTokens.ink2,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    )
                }
                if (found.isEmpty()) {
                    item { Text("검색 결과가 없습니다.", color = TechLabTokens.ink2, modifier = Modifier.padding(20.dp)) }
                }
                items(found, key = { it.uid }) { post -> PostRow(post) { onOpenPost(post.slug) } }
            } else {
                item {
                    Text("최근 검색어", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
                }
                if (recent.isEmpty()) {
                    item {
                        Text(
                            if (off) "최근 검색어 저장 기능이 꺼져 있습니다." else "최근 검색어 내역이 없습니다.",
                            color = TechLabTokens.ink2,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                        )
                    }
                }
                items(recent, key = { it }) { term ->
                    Row(
                        Modifier.fillMaxWidth().clickable { search(term) }.padding(start = 20.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(term, modifier = Modifier.weight(1f))
                        IconButton(onClick = { vm.removeRecent(term) }) {
                            Icon(Icons.Filled.Close, contentDescription = "$term 지우기", tint = TechLabTokens.ink2)
                        }
                    }
                }
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        TextButton(onClick = { vm.clearRecent() }, enabled = recent.isNotEmpty()) { Text("전체 삭제") }
                        TextButton(onClick = { vm.toggleRecentOff() }) { Text(if (off) "최근 검색어 켜기" else "최근 검색어 끄기") }
                    }
                }
            }
        }
    }
}
