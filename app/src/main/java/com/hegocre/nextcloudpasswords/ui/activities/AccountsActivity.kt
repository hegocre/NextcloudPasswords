package com.hegocre.nextcloudpasswords.ui.activities

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.hegocre.nextcloudpasswords.ui.components.NCPAccountsScreen
import com.hegocre.nextcloudpasswords.ui.components.NCPAppLockWrapper
import com.hegocre.nextcloudpasswords.utils.common.enableEdgeToEdgeWithoutNavigationBarScrim

class AccountsActivity : FragmentActivity()  {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdgeWithoutNavigationBarScrim()

        setContent {
            NCPAppLockWrapper {
                NCPAccountsScreen(
                    onBackPressed = this::finish,
                    onAccountSwitched = {
                        // Start over, as the existing screens hold data of the previous account
                        val intent = Intent("com.hegocre.nextcloudpasswords.action.main")
                            .setPackage(packageName)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                        startActivity(intent)
                    },
                    lifecycleScope = lifecycleScope
                )
            }
        }
    }
}