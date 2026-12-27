package com.walkalarm.app.timer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class TimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            TimerControl.ACTION_FIRE -> if (TimerControl.onFire(context)) TimerService.start(context)
            TimerControl.ACTION_PAUSE -> TimerControl.pause(context)
            TimerControl.ACTION_RESUME -> TimerControl.resume(context)
            TimerControl.ACTION_CANCEL -> TimerControl.cancel(context)
        }
    }
}
