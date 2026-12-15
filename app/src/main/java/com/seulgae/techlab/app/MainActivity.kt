package com.seulgae.techlab.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.seulgae.techlab.app.ui.TechLabNavHost
import com.seulgae.techlab.app.ui.theme.TechLabTheme

/**
 * 화면 하나짜리 액티비티. 화면 이동은 Compose 내비게이션이 맡는다.
 * 화면에 보일 때마다(앱 시작·다른 앱에서 돌아옴) 한 번 동기화하고, 15분 주기 동기화를 걸어 둔다.
 *
 * @author 길태형
 * @version 1.2, 자동 동기화
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val scheduler = (application as TechLabApp).container.syncScheduler
        scheduler.schedulePeriodic()
        lifecycle.addObserver(LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_START) scheduler.requestNow() })
        setContent {
            TechLabTheme {
                TechLabNavHost()
            }
        }
    }
}
