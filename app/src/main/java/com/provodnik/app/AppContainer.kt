package com.provodnik.app

import android.content.Context
import com.provodnik.app.data.AppUpdates
import com.provodnik.app.data.ClipboardStore
import com.provodnik.app.data.ConnectionStore
import com.provodnik.app.data.LocalRepository
import com.provodnik.app.data.QrBus
import com.provodnik.app.data.TransferManager
import com.provodnik.app.data.UiMessenger
import com.provodnik.app.data.UploadQueueStore
import com.provodnik.app.network.PcLinkService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val repo = LocalRepository(appContext)
    val store = ConnectionStore(appContext)
    val transfers = TransferManager()
    val clipboard = ClipboardStore()
    val messenger = UiMessenger()
    val qrBus = QrBus()
    val uploads = UploadQueueStore(appContext)
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val pcService = PcLinkService(store, messenger, scope, uploads, transfers)
    val updates = AppUpdates(appContext, scope)

    init {
        pcService.start()
        updates.check()
    }
}
