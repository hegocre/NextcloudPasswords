package com.hegocre.nextcloudpasswords.data.password

import com.hegocre.nextcloudpasswords.data.password.OfflineChange.Action
import com.hegocre.nextcloudpasswords.data.password.OfflineChange.Operation
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class OfflinePasswordTest {
    private val draft = OfflineChange.create(NewPassword(
        "synthetic", "Test", "a", "https://login.example.co.uk/account",
        "", "[]", "", "none", "", "root", 1, hidden = false, favorite = false
    ))
    private val row = draft.value.copy(id = "server", revision = "r1")

    @Test fun allStrengthsRespectCharacterOptions() {
        for (level in 0..4) for (numbers in listOf(true, false)) for (symbols in listOf(true, false)) {
            val values = List(25) { LocalPasswordGenerator.generate(level, numbers, symbols) }
            assertEquals(25, values.toSet().size)
            for (p in values) {
                assertEquals(listOf(12, 16, 20, 24, 32)[level], p.length)
                assertTrue(p.any(Char::isLowerCase) && p.any(Char::isUpperCase))
                assertEquals(numbers, p.any(Char::isDigit))
                assertEquals(symbols, p.any { !it.isLetterOrDigit() })
            }
        }
    }

    @Test fun editsOfDraftCoalesceAndSurviveSerialization() {
        val edited = OfflineChange.edit(draft, draft.value, draft.updateBody().copy(label = "Edited"))
        assertEquals(Operation.CREATE, edited.op)
        assertEquals("Edited", edited.createBody().label)
        val restored = Json.decodeFromString<OfflineChange>(Json.encodeToString(edited))
        assertEquals(edited, restored)
        assertEquals(Action.SEND, restored.next(emptyList()))
        assertEquals(Action.REVIEW, restored.copy(attempted = true).next(emptyList()))
        assertEquals(Action.APPLIED, restored.copy(attempted = true).next(listOf(edited.value.copy(id = "remote"))))
    }

    @Test fun replayProtectsConcurrentChangesAndLostAcknowledgements() {
        val edit = OfflineChange(Operation.UPDATE, row.copy(label = "Mine"))
        assertEquals(Action.SEND, edit.next(listOf(row)))
        assertEquals(Action.REVIEW, edit.next(listOf(row.copy(revision = "r2"))))
        assertEquals(Action.REVIEW, edit.next(emptyList()))
        assertEquals(Action.APPLIED, edit.next(listOf(edit.value.copy(revision = "r2"))))
        assertEquals(Action.REVIEW, edit.next(listOf(row.copy(shared = true))))
        val deleted = OfflineChange(Operation.TRASH, row.copy(trashed = true))
        assertEquals(Action.APPLIED, deleted.next(listOf(deleted.value)))
        assertEquals(Action.REVIEW, deleted.next(listOf(row.copy(trashed = true, label = "Changed"))))
        assertEquals(Action.SEND, OfflineChange(Operation.RESTORE, row).next(listOf(deleted.value)))
    }

    @Test fun queuedEditsRetainTwentyLocalSnapshotsAndReadLegacyJournals() {
        var item = Json.decodeFromString<OfflineChange>(Json.encodeToString(draft))
        assertTrue(item.history.isEmpty())
        repeat(23) { i ->
            item = OfflineChange.edit(item, item.value, item.updateBody().copy(username = "user-$i"))
        }
        val restored = Json.decodeFromString<OfflineChange>(Json.encodeToString(item))
        assertEquals("user-22", restored.value.username)
        assertEquals(20, restored.history.size)
        assertEquals("user-21", restored.history.first().username)
        assertEquals("user-2", restored.history.last().username)
        assertEquals("user-22", restored.createBody().username)
        assertFalse(Json.encodeToString(restored.createBody()).contains("user-21"))
    }
}
