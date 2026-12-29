package io.github.omii623.garaslog.data.settings

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Ennek a telepítésnek a véletlen azonosítója. A [file] a mentésből kihagyott mappában van, így új telefonon vagy
 * újratelepítés után új azonosító készül. Csak a widgetek beállításainak kulcsaiban szerepel.
 */
class InstallationId(private val file: File, private val dispatcher: CoroutineDispatcher = Dispatchers.IO) {
    private val mutex = Mutex()
    private var cached: String? = null

    suspend fun get(): String = mutex.withLock {
        cached ?: withContext(dispatcher) { read() ?: create() }.also { cached = it }
    }

    private fun read(): String? = if (file.exists()) file.readText().takeIf { it.isNotBlank() } else null

    private fun create(): String = UUID.randomUUID().toString().also {
        file.parentFile?.mkdirs()
        file.writeText(it)
    }
}
