package com.hegocre.nextcloudpasswords.database

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.hegocre.nextcloudpasswords.data.share.Share
import com.hegocre.nextcloudpasswords.data.share.ShareUser
import com.hegocre.nextcloudpasswords.databases.AppDatabase
import com.hegocre.nextcloudpasswords.databases.sharedatabase.ShareDatabaseDao
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestRule
import java.io.IOException

class ShareDatabaseTest {

    @get:Rule
    val instantExecutorRule: TestRule = InstantTaskExecutorRule()

    private lateinit var shareDatabaseDao: ShareDatabaseDao
    private lateinit var database: AppDatabase

    @Before
    fun createDb() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        shareDatabaseDao = database.shareDao
    }

    @After
    @Throws(IOException::class)
    fun closeDb() {
        database.close()
    }

    @Test
    fun fetchAllShares_emptyDatabase_returnsEmptyList() = runTest {
        val shares = shareDatabaseDao.fetchAllShares().first()
        assertTrue(shares.isEmpty())
    }

    @Test
    fun insertAndFetchShare_success() = runTest {
        val share = Share(
            id = "share-1",
            created = 1000,
            updated = 2000,
            expires = null,
            editable = true,
            shareable = false,
            updatePending = false,
            password = "pwd-id",
            owner = ShareUser("user1", "Owner User"),
            receiver = ShareUser("user2", "Receiver User"),
            client = "nextcloud"
        )

        shareDatabaseDao.insertShare(share)
        val shares = shareDatabaseDao.fetchAllShares().first()

        assertEquals(1, shares.size)
        assertEquals(share, shares[0])
    }

    @Test
    fun insertShare_conflictStrategyReplace_updatesExistingShare() = runTest {
        val shareInitial = Share(
            id = "share-1",
            created = 1000,
            updated = 2000,
            expires = null,
            editable = true,
            shareable = false,
            updatePending = false,
            password = "pwd-id",
            owner = ShareUser("user1", "Owner User"),
            receiver = ShareUser("user2", "Receiver User"),
            client = "nextcloud"
        )

        shareDatabaseDao.insertShare(shareInitial)

        val shareUpdated = shareInitial.copy(
            updated = 3000,
            editable = false
        )
        shareDatabaseDao.insertShare(shareUpdated)

        val shares = shareDatabaseDao.fetchAllShares().first()
        assertEquals(1, shares.size)
        assertEquals(false, shares[0].editable)
        assertEquals(3000, shares[0].updated)
    }

    @Test
    fun getShareUpdated_existingAndNonExistent_returnsCorrectTimestampOrNull() = runTest {
        val share = Share(
            id = "share-1",
            created = 1000,
            updated = 2500,
            expires = null,
            editable = true,
            shareable = true,
            updatePending = false,
            password = "pwd-id",
            owner = ShareUser("user1", "Owner"),
            receiver = ShareUser("user2", "Receiver"),
            client = "client"
        )

        shareDatabaseDao.insertShare(share)

        val updatedTime = shareDatabaseDao.getShareUpdated("share-1")
        assertEquals(2500, updatedTime)

        val nonExistentTime = shareDatabaseDao.getShareUpdated("non-existent")
        assertNull(nonExistentTime)
    }

    @Test
    fun fetchAllSharesId_returnsAllIds() = runTest {
        val share1 = Share(
            id = "share-1", created = 1, updated = 1, expires = null,
            editable = true, shareable = true, updatePending = false,
            password = "p1", owner = ShareUser("u1", "O1"), receiver = ShareUser("u2", "R1"), client = "c"
        )
        val share2 = Share(
            id = "share-2", created = 2, updated = 2, expires = null,
            editable = false, shareable = false, updatePending = false,
            password = "p2", owner = ShareUser("u3", "O2"), receiver = ShareUser("u4", "R2"), client = "c"
        )

        shareDatabaseDao.insertShare(share1)
        shareDatabaseDao.insertShare(share2)

        val ids = shareDatabaseDao.fetchAllSharesId()
        assertEquals(2, ids.size)
        assertTrue(ids.contains("share-1"))
        assertTrue(ids.contains("share-2"))
    }

    @Test
    fun deleteShare_byIdAndEntity_removesShare() = runTest {
        val share1 = Share(
            id = "share-1", created = 1, updated = 1, expires = null,
            editable = true, shareable = true, updatePending = false,
            password = "p1", owner = ShareUser("u1", "O1"), receiver = ShareUser("u2", "R1"), client = "c"
        )
        val share2 = Share(
            id = "share-2", created = 2, updated = 2, expires = null,
            editable = false, shareable = false, updatePending = false,
            password = "p2", owner = ShareUser("u3", "O2"), receiver = ShareUser("u4", "R2"), client = "c"
        )

        shareDatabaseDao.insertShare(share1)
        shareDatabaseDao.insertShare(share2)

        // Delete by ID
        shareDatabaseDao.deleteShare("share-1")
        var ids = shareDatabaseDao.fetchAllSharesId()
        assertEquals(listOf("share-2"), ids)

        // Delete by Entity
        shareDatabaseDao.deleteShare(share2)
        ids = shareDatabaseDao.fetchAllSharesId()
        assertTrue(ids.isEmpty())
    }
}
