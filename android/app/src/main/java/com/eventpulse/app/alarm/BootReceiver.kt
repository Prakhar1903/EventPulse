package com.eventpulse.app.alarm

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.eventpulse.app.data.local.AppDatabase
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@EntryPoint
@InstallIn(SingletonComponent::class)
interface BootReceiverEntryPoint {
    fun database(): AppDatabase
}

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        val isExactAlarmStateChanged = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            action == AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED

        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == "android.intent.action.QUICKBOOT_POWERON" ||
            action == "com.htc.intent.action.QUICKBOOT_POWERON" ||
            isExactAlarmStateChanged
        ) {
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val db = EntryPointAccessors.fromApplication(
                        context.applicationContext,
                        BootReceiverEntryPoint::class.java
                    ).database()

                    val now = System.currentTimeMillis()
                    val activeEvents = db.eventDao().getActiveUpcomingEventsList(now)

                    for (event in activeEvents) {
                        if (event.isApplied) {
                            continue
                        }
                        val alarms = db.eventDao().getAlarmsForEvent(event.id)
                        for (alarm in alarms) {
                            if (!alarm.isDismissed && alarm.triggerTimestamp > now) {
                                AlarmScheduler.scheduleAlarm(context.applicationContext, event, alarm)
                            }
                        }
                        AlarmScheduler.schedulePostDeadlineReminder(context.applicationContext, event)
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}
