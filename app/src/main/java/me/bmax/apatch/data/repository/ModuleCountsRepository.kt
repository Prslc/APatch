package me.bmax.apatch.data.repository

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transform
import me.bmax.apatch.Natives

data class ModuleCounts(
    val apmCount: Int = 0,
    val kpmCount: Int = 0,
    val suCount: Int = 0,
)

object ModuleCountsRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refreshRequests = Channel<Unit>(Channel.CONFLATED)

    val counts = refreshRequests.receiveAsFlow()
        .onStart { requestRefresh() }
        .transform {
            val counts = try {
                ModuleCounts(
                    apmCount = ApModuleRepositoryImpl.getModuleCount().coerceAtLeast(0),
                    kpmCount = KPModuleRepositoryImpl.getModuleCount().coerceAtLeast(0),
                    suCount = Natives.suUids().size,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("ModuleCountsRepository", "Failed to refresh counts", e)
                return@transform
            }
            emit(counts)
        }
        .stateIn(scope, SharingStarted.WhileSubscribed(), ModuleCounts())

    fun requestRefresh() {
        refreshRequests.trySend(Unit)
    }
}
