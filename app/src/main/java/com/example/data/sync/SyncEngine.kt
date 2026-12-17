package com.example.data.sync

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class CloudSyncStatus(val label: String) {
  LOCAL_ONLY("Локальное хранилище"),
  READY_FOR_CLOUD("Готово к облачной синхронизации"),
  SYNCING("Синхронизация..."),
  SYNCED("Синхронизировано"),
}

data class SyncState(
  val status: CloudSyncStatus = CloudSyncStatus.LOCAL_ONLY,
  val pendingChangesCount: Int = 0,
  val lastLocalSaveMillis: Long? = null,
  val providerName: String = "Локальная БД Room (SQLite)",
)

/**
 * Cloud-sync-ready abstraction. The local version uses LocalOnlySyncEngine backed by Room;
 * a remote adapter (e.g., REST/WebSocket/Firestore) can implement this contract without UI changes.
 */
interface SyncEngine {
  val syncState: Flow<SyncState>
  suspend fun markLocalMutation(pendingCount: Int)
  suspend fun requestSync(): Result<Unit>
}

class LocalOnlySyncEngine : SyncEngine {
  private val _syncState = MutableStateFlow(SyncState())
  override val syncState: Flow<SyncState> = _syncState.asStateFlow()

  override suspend fun markLocalMutation(pendingCount: Int) {
    _syncState.value =
      _syncState.value.copy(
        status = CloudSyncStatus.LOCAL_ONLY,
        pendingChangesCount = pendingCount,
        lastLocalSaveMillis = System.currentTimeMillis(),
      )
  }

  override suspend fun requestSync(): Result<Unit> {
    return Result.failure(
      UnsupportedOperationException(
        "Облачная синхронизация пока не подключена. Данные надёжно сохраняются локально в SQLite; используйте JSON-резервную копию для переноса."
      )
    )
  }
}
