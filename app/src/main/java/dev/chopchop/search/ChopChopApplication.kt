package dev.chopchop.search

import android.app.Application
import android.content.Context
import dev.chopchop.search.data.DataStoreSettingsRepository
import dev.chopchop.search.diagnostics.DiagnosticsLogger
import dev.chopchop.search.gesture.MotionSession
import dev.chopchop.search.onboarding.AndroidDeviceReadinessReader
import dev.chopchop.search.onboarding.DeviceReadinessReader
import dev.chopchop.search.search.AndroidSearchCatalog
import dev.chopchop.search.search.SearchCatalog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import java.io.Closeable

class AppContainer(
    context: Context,
) : Closeable {
    private val appContext: Context = context.applicationContext ?: context
    val applicationScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val ioScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val settingsRepository: DataStoreSettingsRepository = DataStoreSettingsRepository.getInstance(appContext, ioScope)
    val searchCatalog: SearchCatalog = AndroidSearchCatalog.getInstance(appContext, applicationScope, ioScope)
    val motionSession: MotionSession = MotionSession.default
    val readinessReader: DeviceReadinessReader = AndroidDeviceReadinessReader(appContext)

    override fun close() {
        searchCatalog.close()
        applicationScope.cancel()
        ioScope.cancel()
    }
}

class ChopChopApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        DiagnosticsLogger.init(this)
        container = AppContainer(this)
    }

    override fun onTerminate() {
        container.close()
        super.onTerminate()
    }
}

fun Context.appContainer(): AppContainer =
    (applicationContext as? ChopChopApplication)?.container
        ?: synchronized(FallbackAppContainerHolder) {
            FallbackAppContainerHolder.getOrCreate(applicationContext ?: this)
        }

private object FallbackAppContainerHolder {
    private var instance: AppContainer? = null

    fun getOrCreate(context: Context): AppContainer = instance ?: AppContainer(context).also { instance = it }
}
