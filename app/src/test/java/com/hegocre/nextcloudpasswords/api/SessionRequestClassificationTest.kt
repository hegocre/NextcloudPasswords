package com.hegocre.nextcloudpasswords.api

import com.hegocre.nextcloudpasswords.api.SessionRequestOutcome.BAD_RESPONSE
import com.hegocre.nextcloudpasswords.api.SessionRequestOutcome.DEAUTHORIZED
import com.hegocre.nextcloudpasswords.api.SessionRequestOutcome.SUCCESS
import org.junit.Assert.assertEquals
import org.junit.Test

class SessionRequestClassificationTest {
    @Test
    fun okIsSuccess() {
        assertEquals(SUCCESS, classifySessionRequest(200, "{}"))
    }

    @Test
    fun rejectionByNextcloudDeauthorizes() {
        // Revoked app password or wrong login
        assertEquals(DEAUTHORIZED, classifySessionRequest(401, """{"message":""}"""))
        assertEquals(DEAUTHORIZED, classifySessionRequest(401, """{"message":"Current user is not logged in"}"""))
        // Lockout by the Passwords app
        assertEquals(DEAUTHORIZED, classifySessionRequest(403, """{"status":"error","id":1,"message":"Login not allowed"}"""))
    }

    @Test
    fun rejectionByAnythingElseKeepsTheClient() {
        for (code in listOf(401, 403)) {
            assertEquals(BAD_RESPONSE, classifySessionRequest(code, ""))
            assertEquals(BAD_RESPONSE, classifySessionRequest(code, "<html><body>Please log in to this Wi-Fi</body></html>"))
            assertEquals(BAD_RESPONSE, classifySessionRequest(code, "Unauthorized"))
            assertEquals(BAD_RESPONSE, classifySessionRequest(code, """["message"]"""))
            assertEquals(BAD_RESPONSE, classifySessionRequest(code, """{"error":"unauthorized"}"""))
        }
    }

    @Test
    fun otherCodesAreBadResponses() {
        for (code in listOf(302, 404, 429, 500, 503)) {
            assertEquals(BAD_RESPONSE, classifySessionRequest(code, """{"message":""}"""))
        }
    }
}
