package com.shilapi.xcertplay.aa

import android.app.Activity
import android.os.Bundle
import android.widget.TextView

/** Phone-side placeholder so the app has a launcher entry. The real UI is the car surface. */
class AaTestActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(TextView(this).apply {
            setPadding(48, 96, 48, 48)
            textSize = 18f
            setText(R.string.aa_phone_hint)
        })
    }
}
