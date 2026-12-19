package tw.hoonsor.calculator

import android.app.Application
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** 單例：ContentProvider 比 Application.onCreate 早建立，所以 AgentProvider 也會呼叫 [init] */
object Graph {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Volatile private var ready = false
    lateinit var app: Context
        private set

    @Synchronized
    fun init(context: Context) {
        if (ready) return
        app = context.applicationContext
        initLog(app)
        ready = true
    }

    fun initLog(app: Context) {
        tw.hoonsor.log.HLog.init(app, if (app.packageName.endsWith(".lab")) "Calculator-LAB" else "Calculator")
        tw.hoonsor.backup.AutoBackup.logger = tw.hoonsor.backup.AutoBackup.Logger { msg -> tw.hoonsor.log.HLog.i("Backup", msg) }
    }
}

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Graph.initLog(this)
        Graph.init(this)
    }
}
