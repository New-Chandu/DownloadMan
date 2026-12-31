package com.chandyou.downloadman.ui.clipboard

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import com.chandyou.downloadman.R

class SendTextToClipboardActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent?.action == Intent.ACTION_SEND && intent.hasExtra(Intent.EXTRA_TEXT)) {
            val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.take(65_536)
            if (!text.isNullOrBlank()) {
                val clipboard = getSystemService(ClipboardManager::class.java)
                clipboard?.setPrimaryClip(ClipData.newPlainText("Shared text", text))
                Toast.makeText(applicationContext, R.string.text_copied_to_clipboard, Toast.LENGTH_SHORT).show()
            }
        }
        finish()
    }
}
