package app.uncomplace.filter

import android.app.KeyguardManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import app.uncomplace.R

/**
 * The way past the veil when the config asks for the device lock.
 *
 * It is a windowless activity whose only job is to put Android's own device-credential prompt in
 * front of the user and, on success, take the veil down. A phone with no lock set has nothing to
 * ask, so the veil lifts there directly; that is the honest limit of this route.
 */
class VeilUnlockActivity : ComponentActivity() {

    private val confirm = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == RESULT_OK) FilterService.hideVeil(this)
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val keyguard = getSystemService(KeyguardManager::class.java)
        val prompt = runCatching {
            keyguard?.createConfirmDeviceCredentialIntent(
                getString(R.string.filter_unlock_title),
                getString(R.string.filter_unlock_body),
            )
        }.getOrNull()

        if (prompt == null) {
            FilterService.hideVeil(this)
            finish()
            return
        }
        confirm.launch(prompt)
    }
}
