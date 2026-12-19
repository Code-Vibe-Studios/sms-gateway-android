package com.codevibe.smsgateway

import android.app.Application
import android.content.Context
import androidx.room.Room
import com.codevibe.smsgateway.core.DeviceInfo
import com.codevibe.smsgateway.core.ResultUploader
import com.codevibe.smsgateway.core.SendEngine
import com.codevibe.smsgateway.core.SimHelper
import com.codevibe.smsgateway.core.StatusRepository
import com.codevibe.smsgateway.core.TokenRegistrar
import com.codevibe.smsgateway.core.Watchdog
import com.codevibe.smsgateway.data.ConfigStore
import com.codevibe.smsgateway.data.GatewayDb
import com.codevibe.smsgateway.net.ApiProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Hand-wired dependencies, shared by the UI, services and receivers. */
class Graph(app: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val config = ConfigStore(app)
    val db: GatewayDb = Room.databaseBuilder(app, GatewayDb::class.java, "gateway.db").build()
    val apis = ApiProvider(config)
    val status = StatusRepository()
    val sim = SimHelper(app, config)
    val uploader = ResultUploader(app, apis, db.results())
    val engine = SendEngine(app, config, apis, db.jobs(), sim, uploader)
    val registrar = TokenRegistrar(config, apis, status)
    val device = DeviceInfo(app, sim)
}

class GatewayApp : Application() {
    lateinit var graph: Graph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = Graph(this)
        if (graph.config.isPaired) Watchdog.schedule(this)
    }
}

val Context.graph: Graph get() = (applicationContext as GatewayApp).graph
