package com.suji.app.data.db

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** 同一账本的所有写入口共享。预览仅在当前进程内有效，无需持久化版本。 */
class LedgerWriteGuard {
    private val writes = Mutex()
    private val restores = Mutex()

    @Volatile
    var revision = 0L
        private set

    suspend fun <T> write(block: suspend () -> T): T = commit(null, block)

    private suspend fun <T> commit(expectedRevision: Long?, block: suspend () -> T): T = writes.withLock {
        // 最后一次检查和替换必须持有同一把锁，避免检查后又写入新账。
        if (expectedRevision != null) checkUnchanged(expectedRevision)
        try {
            block()
        } finally {
            // 即使提交后协程被取消，也不能再用之前的预览覆盖当前账本。
            revision++
        }
    }

    suspend fun <T> overwrite(
        expectedRevision: Long,
        saveSnapshot: suspend () -> Unit,
        replace: suspend () -> T
    ): T = restores.withLock {
        // 恢复点共用一个文件。写文件时允许正常记账，发生冲突则取消覆盖。
        checkUnchanged(expectedRevision)
        saveSnapshot()
        commit(expectedRevision, replace)
    }

    private fun checkUnchanged(expectedRevision: Long) {
        check(revision == expectedRevision) { "账本已发生变动，已取消覆盖，请重新预览备份" }
    }
}
