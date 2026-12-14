package com.seulgae.techlab.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.seulgae.techlab.app.ui.TechLabNavHost
import com.seulgae.techlab.app.ui.theme.TechLabTheme

/**
 * 화면 하나짜리 액티비티. 화면 이동은 Compose 내비게이션이 맡는다.
 *
 * @author 길태형
 * @version 1.1, 내비게이션 연결
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TechLabTheme {
                TechLabNavHost()
            }
        }
    }
}
