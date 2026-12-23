package com.example

import android.app.Application
import com.example.core.data.MonolithRepository
import com.example.core.database.MonolithDatabase
import com.example.core.network.AuthRepository
import com.example.core.network.MojangDownloadRepository
import com.example.core.security.TokenVault

class MonolithApplication : Application() {
    val database: MonolithDatabase by lazy { MonolithDatabase.getInstance(this) }
    val tokenVault: TokenVault by lazy { TokenVault(this) }
    val mojangDownloadRepository: MojangDownloadRepository by lazy {
        MojangDownloadRepository(this)
    }
    val authRepository: AuthRepository by lazy { AuthRepository(tokenVault) }
    val repository: MonolithRepository by lazy {
        MonolithRepository(
            db = database,
            mojangRepo = mojangDownloadRepository,
            authRepo = authRepository
        )
    }
}
