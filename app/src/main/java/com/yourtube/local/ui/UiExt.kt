package com.yourtube.local.ui

import android.content.Context
import android.view.View
import android.widget.Toast
import androidx.annotation.StringRes

fun Context.toast(message: String) {
    Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}

fun Context.toast(@StringRes message: Int) {
    Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}

fun View.dp(value: Int): Int = (resources.displayMetrics.density * value).toInt()
