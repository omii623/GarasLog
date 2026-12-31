package io.github.omii623.garaslog.data.repository

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.data.remote.RateApi
import io.github.omii623.garaslog.ui.reconcile.ReconcileTestBase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/** Az árfolyamok csendes frissítése: az app indulása és a widget háttérfeladata egyszerre is kérheti. */
@RunWith(AndroidJUnit4::class)
class ExchangeRateRefreshTest : ReconcileTestBase() {
    @Test fun `egyszerre két kérésből egy letöltés lesz`() = runBlocking {
        ServerSocket(0, 5, InetAddress.getLoopbackAddress()).use { server ->
            val downloads = AtomicInteger()
            thread(isDaemon = true) {
                runCatching {
                    while (true) server.accept().use { socket ->
                        downloads.incrementAndGet()
                        val request = socket.getInputStream().bufferedReader()
                        while (!request.readLine().isNullOrEmpty()) Unit
                        val response = listOf("HTTP/1.1 200 OK", "Content-Length: 2", "Connection: close", "", "{}").joinToString("\r\n")
                        socket.getOutputStream().write(response.toByteArray())
                    }
                }
            }
            val api = RateApi(listOf(RateApi.Source("http://127.0.0.1:${server.localPort}/") { mapOf("HUF" to 399.0) }))
            val repository = ExchangeRateRepository(db.exchangeRateDao(), db.currencyDao(), api)
            @Suppress("InjectDispatcher") // valódi, egyszerre futó hívások kellenek
            List(2) { launch(Dispatchers.IO) { repository.refreshIfStale() } }.joinAll()
            assertEquals(1, downloads.get())
            assertNotNull(repository.observeLastFetchedAt().first())
        }
    }
}
