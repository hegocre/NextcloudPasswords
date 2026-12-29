package com.hegocre.nextcloudpasswords.data.folder

import android.content.Context
import android.util.Log
import androidx.room.withTransaction
import com.hegocre.nextcloudpasswords.api.ApiController
import com.hegocre.nextcloudpasswords.data.user.UserController
import com.hegocre.nextcloudpasswords.databases.AppDatabase
import com.hegocre.nextcloudpasswords.utils.common.Result
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * Class used to manage the folders cache and make requests to the [ApiController] folder methods.
 * This is a Singleton class and will have only one instance.
 *
 * @param context Context of the application
 */
class FolderController private constructor(context: Context) {
    private val folderDatabase = AppDatabase.getInstance(context)
    private val apiController = ApiController.getInstance(context)
    private val userController = UserController.getInstance(context)

    /**
     * Sync the folders obtained from the [ApiController] with the cached ones. They are discarded if
     * the active account changes in the meantime.
     *
     */
    suspend fun syncFolders() {
        withContext(Dispatchers.IO) {
            val accountGeneration = userController.accountGeneration
            val result = apiController.listFolders()
            if (result is Result.Success) {
                userController.runIfAccountUnchanged(accountGeneration) {
                    updateCache(result.data)
                }
            } else if (result is Result.Error) {
                Log.e("FolderController", "Error listing folders, code ${result.code}")
            }
        }
    }

    private suspend fun updateCache(folders: List<Folder>) {
        folderDatabase.withTransaction {
            val savedFoldersSet = folderDatabase.folderDao.fetchAllFoldersId().toHashSet()
            for (folder in folders) {
                val oldRevision = folderDatabase.folderDao.getFolderRevision(folder.id)
                if (oldRevision == null || oldRevision != folder.revision) {
                    folderDatabase.folderDao.insertFolder(folder)
                }
                savedFoldersSet.remove(folder.id)
            }
            for (id in savedFoldersSet) {
                folderDatabase.folderDao.deleteFolder(id)
            }
        }
    }

    fun getFolders(): Flow<List<Folder>> =
        folderDatabase.folderDao.fetchAllFolders()

    companion object {
        private var instance: FolderController? = null

        /**
         * Get the instance of the [FolderController], and create it if null.
         *
         * @param context Context of the application.
         * @return The instance of the controller.
         */
        fun getInstance(context: Context): FolderController {
            synchronized(this) {
                var tempInstance = instance

                if (tempInstance == null) {
                    tempInstance = FolderController(context)
                    instance = tempInstance
                }

                return tempInstance
            }
        }
    }
}