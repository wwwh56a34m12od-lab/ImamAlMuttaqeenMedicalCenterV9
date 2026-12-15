package com.imam.muttaqeen.v9

import android.app.Application
import com.imam.muttaqeen.v9.core.security.PasswordHasher
import com.imam.muttaqeen.v9.data.local.AppDatabase
import com.imam.muttaqeen.v9.data.local.AppContainer
import com.imam.muttaqeen.v9.data.repository.RepositoryFactory
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Application entry point. Dependency creation is explicit and does not use Hilt.
 * Authentication waits until database initialization has completed successfully.
 */
class ImamMedicalApp : Application() {
    lateinit var container: AppContainer
        private set

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val initialization = CompletableDeferred<Unit>()

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        ServiceLocator.init(this)
        applicationScope.launch {
            try {
                container.seedDefaults()
                initialization.complete(Unit)
            } catch (failure: Exception) {
                initialization.completeExceptionally(failure)
            }
        }
    }

    /** Wait until default accounts and the starter dictionary are safely seeded. */
    suspend fun awaitReady() {
        initialization.await()
    }
}

object ServiceLocator {
    @Volatile
    private var initializedApp: ImamMedicalApp? = null

    val app: ImamMedicalApp
        get() = checkNotNull(initializedApp) {
            "ServiceLocator must be initialized from ImamMedicalApp.onCreate()"
        }

    fun init(app: ImamMedicalApp) {
        initializedApp = app
    }

    val database: AppDatabase
        get() = app.container.database

    val repositories: RepositoryFactory
        get() = app.container.repositories

    val passwordHasher: PasswordHasher
        get() = PasswordHasher
}
