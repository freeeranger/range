package dev.freeranger.range.ui.update

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import dev.freeranger.range.ui.settings.RangeAppearance
import dev.freeranger.range.ui.settings.RangeAppearanceStore
import dev.freeranger.range.ui.theme.RangeTheme

/**
 * Opened from an update notification. Being on screen, it can open Android's install prompt:
 * it either hands over the prompt the installer asked for, or downloads and installs the update
 * while showing how far along it is.
 */
class UpdateActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        UpdateNotifications.cancel(this)
        val confirm = intent.intentExtra(EXTRA_CONFIRM)
        if (confirm != null) {
            startActivity(confirm)
            finish()
            return
        }
        if (savedInstanceState == null) RangeUpdates.updateNow(this)
        val appName = UpdateNotifications.appName(this)
        setContent {
            val appearance by remember { RangeAppearanceStore(this) }.appearance.collectAsState(RangeAppearance())
            val status by RangeUpdates.status.collectAsState()
            RangeTheme(accent = RangeUpdates.accent, appearance = appearance) {
                UpdateDialog(appName, status, onClose = ::finish)
            }
        }
    }

    companion object {
        private const val EXTRA_CONFIRM = "dev.freeranger.range.update.CONFIRM"

        fun intent(context: Context, confirm: Intent? = null): Intent =
            Intent(context, UpdateActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .apply { if (confirm != null) putExtra(EXTRA_CONFIRM, confirm) }
    }
}
