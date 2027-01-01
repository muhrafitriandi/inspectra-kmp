package dev.host.android

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.widget.Button
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import dev.host.shared.App

class HostApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        startDevTools(this)
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { App() }
    }
}

/** A plain android.app.Activity with a button that refuses touches through another window (banking apps do this). */
class PlainActivity : Activity() {
    var flags = 0

    @SuppressLint("ClickableViewAccessibility", "SetTextI18n")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val button = Button(this).apply {
            text = "PAY"
            filterTouchesWhenObscured = true
            setOnTouchListener { _, event -> if (event.actionMasked == MotionEvent.ACTION_DOWN) flags = event.flags; false }
            setOnClickListener { text = "PAID" }
        }
        setContentView(FrameLayout(this).apply { addView(button, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER)) })
    }
}
