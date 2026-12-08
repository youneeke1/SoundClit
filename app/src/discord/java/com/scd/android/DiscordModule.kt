package com.scd.android

import android.content.Context
import android.os.Build
import android.os.Process
import dalvik.system.DexClassLoader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File

internal sealed interface PresenceTransfer {
    data object Idle : PresenceTransfer
    data object Checking : PresenceTransfer
    data class Downloading(val percent: Int) : PresenceTransfer
    data object Ready : PresenceTransfer
    data object Failed : PresenceTransfer
    data object Unsupported : PresenceTransfer
}

/**
 * Модуль Rich Presence лежит в APK готовым архивом на каждый ABI: assets/discord/<abi>.zip.
 * Никаких сетевых загрузок и чужих реестров — первый запуск не зависит от связи.
 */
internal object DiscordModule {
    val transfer = MutableStateFlow<PresenceTransfer>(PresenceTransfer.Idle)
    private var moduleLoader: DexClassLoader? = null
    @Volatile private var loaded: PresenceEngine? = null

    suspend fun prepare(context: Context): PresenceEngine? {
        loaded?.let {
            transfer.value = PresenceTransfer.Ready
            return it
        }
        transfer.value = PresenceTransfer.Checking
        return try {
            withContext(Dispatchers.IO) {
                val catalog = context.assets.open("discord-presence.json").bufferedReader().use {
                    Json.decodeFromString<PresenceCatalog>(it.readText())
                }
                val compatible = if (Process.is64Bit()) Build.SUPPORTED_64_BIT_ABIS else Build.SUPPORTED_32_BIT_ABIS
                val abi = compatible.firstOrNull { it in catalog.abis }
                val pack = abi?.let(catalog.abis::get)
                if (pack == null) {
                    transfer.value = PresenceTransfer.Unsupported
                    return@withContext null
                }
                val local = PresenceFiles(File(context.noBackupFilesDir, "discord-presence"), pack)
                local.prune()
                if (!local.ready()) install(context, abi, pack, local)
                val loader = moduleLoader ?: DexClassLoader(File(local.directory, "presence.jar").absolutePath, context.codeCacheDir.absolutePath,
                    local.directory.absolutePath, context.classLoader).also { moduleLoader = it }
                loader.loadClass("com.scd.android.DiscordRpc").asSubclass(PresenceEngine::class.java)
                    .getDeclaredConstructor().newInstance().also { loaded = it }
            }?.also {
                transfer.value = PresenceTransfer.Ready
            }
        } catch (e: CancellationException) {
            transfer.value = PresenceTransfer.Idle
            throw e
        } catch (e: LinkageError) {
            failed(e)
        } catch (e: Exception) {
            failed(e)
        }
    }

    private fun failed(error: Throwable): PresenceEngine? {
        Logs.add("discord", "module: " + (error.cause ?: error).javaClass.simpleName + " · " + (error.cause ?: error).message.orEmpty().take(120))
        transfer.value = PresenceTransfer.Failed
        return null
    }

    private fun install(context: Context, abi: String, pack: PresencePackage, files: PresenceFiles) {
        transfer.value = PresenceTransfer.Downloading(0)
        context.assets.open("discord/$abi.zip").use { input ->
            PresenceRange(0, pack.size, pack.size).install(200, null, pack.size, input, files,
                { percent -> transfer.value = PresenceTransfer.Downloading(percent) },
                { transfer.value = PresenceTransfer.Checking })
        }
    }
}
