package com.seulgae.techlab.app.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.seulgae.techlab.app.TechLabApp
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * 자동 동기화 예약(설계 5.4-2): 15분마다 한 번(WorkManager, 네트워크 있을 때), 그리고 앱 시작·화면 복귀·풀이 끝·수동 버튼에 한 번씩.
 * 서버가 꺼져 있으면 조용히 "오프라인"으로 끝난다. 화면은 기다리지 않는다.
 *
 * @author 길태형
 * @version 1.0, 동기화
 */
class SyncScheduler(private val context: Context, private val scope: CoroutineScope, private val engine: SyncEngine) {
    private val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    /** 15분 주기 동기화를 걸어 둔다(이미 걸려 있으면 그대로). */
    fun schedulePeriodic() {
        val request = PeriodicWorkRequestBuilder<SyncWorker>(PERIOD_MINUTES, TimeUnit.MINUTES).setConstraints(constraints).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    /** 지금 한 번 동기화한다(앱이 떠 있는 동안). 이미 돌고 있으면 건너뛴다. */
    fun requestNow() {
        if (engine.running.value) return
        scope.launch { engine.run() }
    }

    companion object {
        const val PERIOD_MINUTES = 15L
        const val PERIODIC = "sync-periodic"
    }
}

/**
 * WorkManager 가 부르는 동기화 일. 결과는 설정 화면의 "마지막 동기화"에 남고, 실패해도 다음 주기에 다시 한다.
 *
 * @author 길태형
 * @version 1.0, 동기화
 */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? TechLabApp ?: return Result.success()
        app.container.syncEngine.run()
        return Result.success()
    }
}
