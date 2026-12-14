package com.seulgae.techlab.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.seulgae.techlab.app.ui.theme.TechLabTheme

/**
 * 화면 하나짜리 액티비티. 화면 이동은 Compose 내비게이션이 맡는다.
 *
 * @author 길태형
 * @version 1.0, 앱 뼈대
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TechLabTheme {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("슬개 연구소") }
            }
        }
    }
}
