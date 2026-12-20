package com.momentum.app.vault

import com.momentum.app.data.vault.sync.VaultSyncOutcome
import com.momentum.app.data.vault.sync.vaultSyncErrorMessage
import com.momentum.app.data.vault.sync.vaultSyncOutcomeFor
import java.io.IOException
import java.net.SocketTimeoutException
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class VaultSyncWorkerTest {
    private fun http(code: Int) = HttpException(Response.error<Any>(code, "".toResponseBody()))

    @Test
    fun `network errors and server errors are retried`() {
        assertEquals(VaultSyncOutcome.RETRY, vaultSyncOutcomeFor(IOException("offline")))
        assertEquals(VaultSyncOutcome.RETRY, vaultSyncOutcomeFor(SocketTimeoutException()))
        assertEquals(VaultSyncOutcome.RETRY, vaultSyncOutcomeFor(http(500)))
        assertEquals(VaultSyncOutcome.RETRY, vaultSyncOutcomeFor(http(503)))
        assertEquals(VaultSyncOutcome.RETRY, vaultSyncOutcomeFor(http(429)))
    }

    @Test
    fun `success and client errors are not retried`() {
        assertEquals(VaultSyncOutcome.DONE, vaultSyncOutcomeFor(null))
        assertEquals(VaultSyncOutcome.DONE, vaultSyncOutcomeFor(http(400)))
        assertEquals(VaultSyncOutcome.DONE, vaultSyncOutcomeFor(http(401)))
        assertEquals(VaultSyncOutcome.DONE, vaultSyncOutcomeFor(IllegalStateException()))
    }

    @Test
    fun `status messages say what will happen`() {
        assertEquals("Couldn't reach Momentum. Will retry.", vaultSyncErrorMessage(IOException()))
        assertEquals("Sign in again to sync passwords.", vaultSyncErrorMessage(http(401)))
    }
}
