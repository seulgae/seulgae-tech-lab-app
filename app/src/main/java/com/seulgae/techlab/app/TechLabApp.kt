package com.seulgae.techlab.app

import android.app.Application

/**
 * 앱 진입점. 의존성은 [AppContainer]가 들고 있다.
 *
 * @author 길태형
 * @version 1.0, 앱 뼈대
 */
class TechLabApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
