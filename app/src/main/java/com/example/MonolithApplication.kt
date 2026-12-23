package com.example

import android.app.Application
import com.example.core.data.MonolithRepository
import com.example.core.database.MonolithDatabase
import com.example.core.network.AuthRepository
import com.example.core.network.ContentCacheManager
import com.example.core.network.ContentRepository
import com.example.core.network.MojangDownloadRepository
import com.example.core.network.NetworkModule
import com.example.core.security.TokenVault

class MonolithApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        NetworkModule.initHttpCache(this)
    }

    val database: MonolithDatabase by lazy { MonolithDatabase.getInstance(this) }
    val tokenVault: TokenVault by lazy { TokenVault(this) }
    val contentCacheManager: ContentCacheManager by lazy {
        ContentCacheManager(database.apiCacheDao())
    }
    val contentRepository: ContentRepository by lazy {
        ContentRepository(contentCacheManager)
    }
    val mojangDownloadRepository: MojangDownloadRepository by lazy {
        MojangDownloadRepository(this)
    }
    val authRepository: AuthRepository by lazy { AuthRepository(tokenVault) }
    val repository: MonolithRepository by lazy {
        MonolithRepository(
            db = database,
            mojangRepo = mojangDownloadRepository,
            authRepo = authRepository,
            contentRepo = contentRepository
        )
    }
}
