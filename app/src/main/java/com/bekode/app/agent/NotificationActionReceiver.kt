package com.bekode.app.agent

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.bekode.app.AgentService
import com.bekode.app.RuntimeNotifier

class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_CANCEL) {
            RuntimeNotifier.requestCancel()
            AgentService.stop(context)
        }
    }

    companion object {
        const val ACTION_CANCEL = "com.bekode.app.ACTION_CANCEL_WORK"
    }
}
