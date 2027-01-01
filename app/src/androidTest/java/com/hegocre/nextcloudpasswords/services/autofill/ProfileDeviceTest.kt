package com.hegocre.nextcloudpasswords.services.autofill

import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry
import com.hegocre.nextcloudpasswords.services.autofill.ProfileAutofillField.*
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class ProfileDeviceTest {
    // Requires a freshly unlocked disposable emulator. Never seed an existing installation.
    @Test fun syntheticVaultAndDataset() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(Build.HARDWARE.startsWith("ranchu") && Build.SUPPORTED_ABIS.first() == "x86_64")
        val vault = ProfileVault(context)
        check(vault.read().isEmpty())
        val address = LocalProfile("address", "Test home", false, mapOf(
            GIVEN_NAME to "Kim", FAMILY_NAME to "Muster", ADDRESS_LINE_ONE to "Testweg 1",
            CITY to "Berlin", POSTAL_CODE to "10115", PHONE to "+4930000000", COUNTRY_CODE to "DE"))
        val card = LocalProfile("card", "Demo", true, mapOf(CARDHOLDER to "Kim Muster",
            CARD_NUMBER to "4242424242424242", CARD_MONTH to "09", CARD_YEAR to "2030"))
        vault.update("address", address)
        vault.update("card", card)
        val file = File(context.noBackupFilesDir, "local-profiles-v1")
        val bytes = file.readBytes()
        assertFalse(bytes.decodeToString().contains("42424242"))
        assertFalse(bytes.decodeToString().contains("Testweg"))
        assertEquals(2, ProfileVault(context).read().size)
        assertEquals("Kim Muster", vault.read().first().value(NAME))
        assertNull(vault.read().first().value(CARD_NUMBER))
        val id = android.view.View(context).autofillId
        val target = ProfileTarget(id, CARD_MONTH, 0, false, listOf("01", "09", "11"))
        assertEquals(1, target.resolve(card)!!.listValue)
        assertNull(target.resolve(address))
        val form = ProfileForm("example.org", listOf(target))
        assertNotNull(form.result(context, card))
        assertNotNull(form.suggestion(context, null))
        val handle = ProfileSave.enqueue(listOf(ProfileInput.from("test", false, listOf(CITY to "Ulm"))!!))
        assertEquals("Ulm", ProfileSave.consume(handle)!!.single().fields[CITY])
        assertNull(ProfileSave.consume(handle))
        val builder = android.service.autofill.FillResponse.Builder().addDataset(form.suggestion(context, null))
        ProfileSave.attach(context, builder, listOf(form))
        assertNotNull(builder.build())
        assertEquals(1, vault.update("card", null).size)
        vault.update("card", card)
        val saved = file.readBytes()
        val damaged = saved.clone()
        damaged[damaged.lastIndex] = (damaged.last().toInt() xor 1).toByte()
        try {
            file.writeBytes(damaged)
            assertTrue(runCatching { vault.read() }.isFailure)
        } finally { file.writeBytes(saved) }
    }
}
