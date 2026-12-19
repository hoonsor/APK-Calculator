package tw.hoonsor.calculator.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import tw.hoonsor.calculator.Graph
import tw.hoonsor.calculator.widget.CalcWidget
import tw.hoonsor.log.HLog
import java.util.concurrent.TimeUnit

/** 背景工作：每天更新匯率（F06）、連上網補送待送出的帳（F12） */
object Jobs {
    private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    fun ensure(ctx: Context) {
        val wm = WorkManager.getInstance(ctx)
        wm.enqueueUniquePeriodicWork(
            "fx_daily", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<FxWorker>(6, TimeUnit.HOURS).setConstraints(online).build(),
        )
        if (Graph.ledger.pending().isNotEmpty()) flushWhenOnline(ctx)
    }

    fun flushWhenOnline(ctx: Context) {
        WorkManager.getInstance(ctx).enqueueUniqueWork(
            "ledger_flush", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<FlushWorker>().setConstraints(online)
                .setBackoffCriteria(androidx.work.BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES).build(),
        )
    }
}

class FxWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        Graph.init(applicationContext)
        val ok = Graph.fx.refresh(Graph.settings.fxCurrencies)
        runCatching { CalcWidget.renderAllPartial(applicationContext) }
        HLog.i("Job", "匯率更新 ${if (ok) "成功" else "部分失敗"}")
        return Result.success()
    }
}

class FlushWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        Graph.init(applicationContext)
        val sent = runCatching { Graph.ledger.flush() }.getOrDefault(0)
        runCatching { Graph.ledger.refreshRecent() }
        runCatching { CalcWidget.renderAll(applicationContext) }
        val left = Graph.ledger.pending().count { it.error == null }
        HLog.i("Job", "補送 $sent 筆，剩 $left 筆")
        return if (left > 0 && Graph.ledger.isLoggedIn()) Result.retry() else Result.success()
    }
}
