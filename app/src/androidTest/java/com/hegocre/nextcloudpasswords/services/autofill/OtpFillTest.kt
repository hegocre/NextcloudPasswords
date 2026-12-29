package com.hegocre.nextcloudpasswords.services.autofill

import android.widget.EditText
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.filters.SdkSuppress
import org.junit.Assert.*
import org.junit.Test

@SdkSuppress(minSdkVersion = 30)
class OtpFillTest {
    @Test fun lockedVaultRequiresOptedInFreshBiometric() {
        assertTrue(otpAccessAllowed(true, true, true, 0L))
        assertTrue(otpAccessAllowed(true, true, true, 59_999L))
        assertFalse(otpAccessAllowed(true, true, true, 60_000L))
        assertFalse(otpAccessAllowed(true, true, true, -1L))
        assertFalse(otpAccessAllowed(true, true, true, null))
        assertFalse(otpAccessAllowed(true, true, false, 1L))
        assertFalse(otpAccessAllowed(false, true, true, 1L))
        assertTrue(otpAccessAllowed(true, false, false, null))
        assertFalse(otpAccessAllowed(false, false, false, null))
    }

    @Test fun offerSurvivesAndroidParcelRoundTrip() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val context = instrumentation.targetContext
            val id = EditText(context).autofillId
            val offer = OtpFillActivity.offer(context, "com.example.test", id, null)
            val parcel = android.os.Parcel.obtain()
            try {
                offer.writeToParcel(parcel, 0)
                parcel.setDataPosition(0)
                assertNotNull(android.service.autofill.FillResponse.CREATOR.createFromParcel(parcel))
            } finally { parcel.recycle() }
        }
    }
}
