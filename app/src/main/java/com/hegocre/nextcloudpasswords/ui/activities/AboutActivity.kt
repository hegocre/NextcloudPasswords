package com.hegocre.nextcloudpasswords.ui.activities

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.fragment.app.FragmentActivity
import com.hegocre.nextcloudpasswords.BuildConfig
import com.hegocre.nextcloudpasswords.ui.components.NCPAboutScreen
import com.hegocre.nextcloudpasswords.ui.components.NCPAppLockWrapper
import com.hegocre.nextcloudpasswords.utils.common.LogHelper
import com.hegocre.nextcloudpasswords.utils.common.copyToClipboard
import com.hegocre.nextcloudpasswords.utils.common.enableEdgeToEdgeWithoutNavigationBarScrim

class AboutActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdgeWithoutNavigationBarScrim()
        setContent {
            NCPAppLockWrapper {
                NCPAboutScreen(
                    onBackPressed = {
                        finish()
                    },
                    onLogoLongPressed = {
                        if (BuildConfig.DEBUG) {
                            copyToClipboard(LogHelper.getInstance().appLog)
                            Toast.makeText(this, "Log copied!", Toast.LENGTH_LONG).show()
                        }
                    }
                )
            }
        }
    }
}