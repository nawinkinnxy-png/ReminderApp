
package com.example.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import org.json.JSONArray
import org.json.JSONObject

data class Reminder(val id: Long, val msg: String, var at: Long, val rep: Boolean)

object Store {
    fun load(c: Context): MutableList<Reminder> {
        val a = JSONArray(c.getSharedPreferences("reminders", 0).getString("list", "[]"))
        return MutableList(a.length()) { i ->
            a.getJSONObject(i).let {
                Reminder(it.getLong("id"), it.getString("msg"), it.getLong("at"), it.getBoolean("rep"))
            }
        }
    }

    fun save(c: Context, list: List<Reminder>) {
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("id", it.id).put("msg", it.msg).put("at", it.at).put("rep", it.rep)) }
        c.getSharedPreferences("reminders", 0).edit().putString("list", a.toString()).apply()
    }

    private fun pi(c: Context, id: Long) = PendingIntent.getBroadcast(
        c,
        (id and 0x7fffffff).toInt(),
        Intent(c, AlarmReceiver::class.java).putExtra("id", id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    fun schedule(c: Context, r: Reminder) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val open = PendingIntent.getActivity(
            c, 0, Intent(c, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val t = maxOf(r.at, System.currentTimeMillis() + 3000)
        am.setAlarmClock(AlarmManager.AlarmClockInfo(t, open), pi(c, r.id))
    }

    fun cancel(c: Context, id: Long) {
        (c.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pi(c, id))
    }

    fun scheduleAll(c: Context) = load(c).forEach { schedule(c, it) }
}
