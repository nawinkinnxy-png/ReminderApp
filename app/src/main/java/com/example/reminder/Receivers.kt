
package com.example.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val s = Intent(c, AlarmService::class.java)
            .setAction(AlarmService.RING)
            .putExtra("id", i.getLongExtra("id", 0L))
        ContextCompat.startForegroundService(c, s)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        Store.scheduleAll(c)
    }
}
