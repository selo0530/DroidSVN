package com.droidsvn.app

import android.app.Application
import com.droidsvn.app.core.svn.AuthPromptBroker
import com.droidsvn.app.core.svn.CredentialStore
import com.droidsvn.app.core.svn.SvnEngine
import com.droidsvn.app.core.svn.SvnKitEngine
import com.droidsvn.app.core.update.AppUpdateManager
import com.droidsvn.app.data.DroidSvnRepository
import com.droidsvn.app.data.EncryptedCredentialStore
import com.droidsvn.app.data.StorageManager

class AppContainer(application: Application) {
    val storageManager = StorageManager(application)
    val updateManager = AppUpdateManager(application)
    val credentialStore: CredentialStore = EncryptedCredentialStore(application)
    val authPromptBroker = AuthPromptBroker()
    val repository = DroidSvnRepository(application)
    val svnEngine: SvnEngine = SvnKitEngine(
        credentialStore = credentialStore,
        promptBroker = authPromptBroker,
        configDir = storageManager.svnConfigDir()
    )
}

class DroidSvnApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        SvnKitEngine.ensureInitialized()
        container = AppContainer(this)
    }
}
