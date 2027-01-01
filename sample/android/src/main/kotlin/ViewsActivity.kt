package io.github.muhrafitriandi.sample

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Bundle
import android.view.MotionEvent
import android.widget.Button

/** An XML screen in a plain `Activity`, without Compose or androidx. */
class ViewsActivity : Activity() {
    /** The flags of the last touch on the button: a test reads whether it was marked as obscured. */
    var touchFlags = 0
        private set

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.views)
        findViewById<Button>(R.id.pay).apply {
            setOnTouchListener { _, event ->
                if (event.actionMasked == MotionEvent.ACTION_DOWN) touchFlags = event.flags
                false
            }
            setOnClickListener { setText(R.string.paid) }
        }
    }
}
