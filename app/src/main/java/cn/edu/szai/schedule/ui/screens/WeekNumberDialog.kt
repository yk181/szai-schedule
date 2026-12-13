package cn.edu.szai.schedule.ui.screens

import android.app.AlertDialog
import android.content.Context
import android.widget.NumberPicker

internal fun showWeekNumberDialog(
    context: Context,
    title: String,
    initial: Int,
    maximum: Int,
    format: (Int) -> String,
    onPicked: (Int) -> Unit
) {
    val picker = NumberPicker(context).apply {
        minValue = 1
        maxValue = maximum
        value = initial.coerceIn(1, maximum)
        wrapSelectorWheel = false
        setFormatter { format(it) }
    }
    AlertDialog.Builder(context).setTitle(title)
        .setView(picker).setNegativeButton("取消", null)
        .setPositiveButton("确定") { _, _ ->
            picker.clearFocus()
            onPicked(picker.value)
        }.show()
}
