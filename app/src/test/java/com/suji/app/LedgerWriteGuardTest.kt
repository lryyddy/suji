package com.suji.app

import com.suji.app.data.db.LedgerWriteGuard
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class LedgerWriteGuardTest {
    private val guard = LedgerWriteGuard()
    private val ledger = mutableListOf("A", "B", "C")

    @Test
    fun saveDuringSnapshotCancelsOverwriteAndKeepsNewRecord() = runBlocking {
        withTimeout(5_000) {
            val finishSnapshot = CompletableDeferred<Unit>()
            var snapshot = emptyList<String>()
            val restore = async(start = CoroutineStart.UNDISPATCHED) {
                runCatching {
                    guard.overwrite(guard.revision, saveSnapshot = {
                        snapshot = ledger.toList()
                        finishSnapshot.await()
                    }) { ledger.clear() }
                }
            }
            guard.write { ledger.add("D") }
            finishSnapshot.complete(Unit)
            assertTrue(restore.await().exceptionOrNull() is IllegalStateException)
            assertEquals(listOf("A", "B", "C"), snapshot)
            assertEquals(listOf("A", "B", "C", "D"), ledger)
        }
    }

    @Test
    fun sameCountEditAfterPreviewRejectsStaleRestoreBeforeWritingSnapshot() = runBlocking {
        val preview = guard.revision
        guard.write { ledger[0] = "edited" }
        val result = runCatching {
            guard.overwrite(preview, saveSnapshot = { throw AssertionError("stale preview") }) {
                ledger.clear()
            }
        }
        assertTrue(result.exceptionOrNull() is IllegalStateException)
        assertEquals("edited", ledger.first())
    }

    @Test
    fun saveArrivingDuringReplacementCommitsToRestoredLedger() = runBlocking {
        withTimeout(5_000) {
            val finishReplace = CompletableDeferred<Unit>()
            val restore = async(start = CoroutineStart.UNDISPATCHED) {
                guard.overwrite(guard.revision, saveSnapshot = {}) {
                    finishReplace.await()
                    ledger.clear()
                    ledger.add("restored")
                }
            }
            val save = async(start = CoroutineStart.UNDISPATCHED) {
                guard.write { ledger.add("D") }
            }
            assertFalse(save.isCompleted)
            finishReplace.complete(Unit)
            restore.await()
            save.await()
            assertEquals(listOf("restored", "D"), ledger)
        }
    }

    @Test
    fun failedSnapshotDoesNotReplaceOrBlockSubsequentWritesAndRestores() = runBlocking {
        withTimeout(5_000) {
            val failure = runCatching {
                guard.overwrite(guard.revision, saveSnapshot = { throw IOException() }) {
                    ledger.clear()
                }
            }
            assertTrue(failure.exceptionOrNull() is IOException)
            guard.write { ledger.add("D") }
            guard.overwrite(guard.revision, saveSnapshot = {
                assertEquals(listOf("A", "B", "C", "D"), ledger)
            }) { ledger.retainAll(listOf("A")) }
            assertEquals(listOf("A"), ledger)
        }
    }
}
