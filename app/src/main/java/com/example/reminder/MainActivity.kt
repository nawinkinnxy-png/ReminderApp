
package com.example.reminder

import android.Manifest
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {
    private lateinit var adapter: ArrayAdapter<String>
    private var items = mutableListOf<Reminder>()

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }

        val d = resources.displayMetrics.density
        val p = (16 * d).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(p, p, p, p)
            fitsSystemWindows = true
        }
        val msg = EditText(this).apply {
            hint = "ถึงเวลานั้นต้องทำอะไร เช่น กินยา"
            setSingleLine(true)
        }
        val hh = EditText(this).apply {
            hint = "ชั่วโมง"
            inputType = InputType.TYPE_CLASS_NUMBER
        }
        val mi = EditText(this).apply {
            hint = "นาที"
            inputType = InputType.TYPE_CLASS_NUMBER
        }
        val row = LinearLayout(this).apply {
            addView(hh, LinearLayout.LayoutParams(0, -2, 1f))
            addView(mi, LinearLayout.LayoutParams(0, -2, 1f))
        }
        val countdown = Button(this).apply { text = "ตั้งเตือนนับถอยหลัง" }
        val clock = Button(this).apply { text = "ตั้งตามเวลานาฬิกา" }
        val daily = CheckBox(this).apply { text = "เตือนซ้ำทุกวัน (ใช้กับแบบตามเวลา)" }
        val empty = TextView(this).apply {
            text = "ยังไม่มีรายการเตือน"
            gravity = Gravity.CENTER
        }
        val list = ListView(this)
        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, mutableListOf<String>())
        list.adapter = adapter
        list.emptyView = empty

        root.addView(TextView(this).apply {
            text = "เตือนความจำ"
            textSize = 24f
        })
        root.addView(msg)
        root.addView(row)
        root.addView(countdown)
        root.addView(clock)
        root.addView(daily)
        root.addView(list, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(empty)
        setContentView(root)

        fun add(at: Long, rep: Boolean) {
            val message = msg.text.toString().trim()
            if (message.isEmpty()) {
                msg.error = "พิมพ์ก่อนว่าต้องทำอะไร"
                return
            }
            val reminder = Reminder(System.currentTimeMillis(), message, at, rep)
            val all = Store.load(this)
            all.add(reminder)
            Store.save(this, all)
            Store.schedule(this, reminder)
            msg.text.clear()
            refresh()
            Toast.makeText(this, "ตั้งเตือนแล้ว", Toast.LENGTH_SHORT).show()
        }

        countdown.setOnClickListener {
            val mins = (hh.text.toString().toIntOrNull() ?: 0) * 60 +
                (mi.text.toString().toIntOrNull() ?: 0)
            if (mins <= 0) {
                mi.error = "ตั้งอย่างน้อย 1 นาที"
                return@setOnClickListener
            }
            add(System.currentTimeMillis() + mins * 60_000L, false)
        }
        clock.setOnClickListener {
            val now = Calendar.getInstance()
            TimePickerDialog(this, { _, hr, mn ->
                val calendar = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, hr)
                    set(Calendar.MINUTE, mn)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                if (calendar.timeInMillis <= System.currentTimeMillis()) {
                    calendar.add(Calendar.DAY_OF_YEAR, 1)
                }
                add(calendar.timeInMillis, daily.isChecked)
            }, now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE), true).show()
        }
        list.setOnItemClickListener { _, _, pos, _ ->
            val reminder = items[pos]
            AlertDialog.Builder(this)
                .setMessage("ลบ “${reminder.msg}” ใช่ไหม")
                .setPositiveButton("ลบ") { _, _ ->
                    Store.cancel(this, reminder.id)
                    val all = Store.load(this)
                    all.removeAll { it.id == reminder.id }
                    Store.save(this, all)
                    refresh()
                }
                .setNegativeButton("ยกเลิก", null)
                .show()
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        items = Store.load(this)
        items.sortBy { it.at }
        val format = SimpleDateFormat("EEE d MMM HH:mm", Locale("th", "TH"))
        adapter.clear()
        adapter.addAll(items.map {
            "${it.msg}\n${format.format(Date(it.at))}${if (it.rep) " · ทุกวัน" else ""}"
        })
    }
}
