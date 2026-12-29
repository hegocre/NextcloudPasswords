package com.hegocre.nextcloudpasswords.databases.sharedatabase

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.hegocre.nextcloudpasswords.data.share.Share
import kotlinx.coroutines.flow.Flow

@Dao
interface ShareDatabaseDao {
    @Query("SELECT * FROM shares")
    fun fetchAllShares(): Flow<List<Share>>

    @Query("SELECT id FROM shares")
    suspend fun fetchAllSharesId(): List<String>

    @Query("SELECT * FROM shares WHERE id = :id")
    suspend fun getShare(id: String): Share?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertShare(share: Share)

    @Delete
    suspend fun deleteShare(share: Share)

    @Query("DELETE FROM shares WHERE id = :id")
    suspend fun deleteShare(id: String)

    @Query("DELETE FROM shares")
    suspend fun deleteDatabase()
}