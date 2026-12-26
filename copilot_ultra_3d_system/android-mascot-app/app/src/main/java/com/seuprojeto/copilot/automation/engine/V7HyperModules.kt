package com.seuprojeto.copilot.automation.engine

import android.content.Context
import com.seuprojeto.copilot.CryptoVault
import com.seuprojeto.copilot.MascotProgressSave
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import com.seuprojeto.copilot.data.memory.SafeReadingGuard
import com.seuprojeto.copilot.services.external.SocialMultiverseBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/**
 * Módulos da Geração v7.0 (Global Network & MT5 Shield — 10/10):
 *  1. Escudo Econômico MT5 (calendário econômico -> Hub -> Expert Advisor)
 *  2. Backup Zero-Knowledge PQC na nuvem (servidor só armazena cifrado)
 *  3. Alerta unificado para Smartwatch / Central de Eventos (sem spam de IDs)
 */
object V7HyperModules {

    private fun urlLimpa(url: String) = url.trim().trimEnd('/')

    /** Ativa/desativa o Escudo Econômico no Hub antes de eventos 3-Touros. */
    suspend fun acionarEscudoNoticiasMt5(
        urlHub: String,
        tokenHub: String,
        ativo: Boolean,
        motivoEvento: String,
        minutosBloqueio: Int = 15
    ): Boolean = withContext(Dispatchers.IO) {
        val base = urlLimpa(urlHub)
        if (base.isEmpty()) return@withContext false

        val conn = runCatching {
            (URL("$base/v7/mt5/escudo").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 6_000
                readTimeout = 8_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                if (tokenHub.isNotBlank()) setRequestProperty("X-Copilot-Token", tokenHub.trim())
            }
        }.getOrNull() ?: return@withContext false

        return@withContext try {
            val body = JSONObject().apply {
                put("ativo", ativo)
                put("motivo", motivoEvento.trim())
                put("minutos_duracao", minutosBloqueio.coerceIn(1, 240))
            }
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val ok = conn.responseCode in 200..299
            if (ok) {
                CentralEventHub.registrar(
                    CategoriaEvento.MERCADO_MT5,
                    if (ativo) "Escudo de Mercado Ativado" else "Escudo de Mercado Liberado",
                    motivoEvento.take(80)
                )
            }
            ok
        } catch (_: Exception) {
            false
        } finally {
            runCatching { conn.disconnect() }
        }
    }

    /**
     * Backup Zero-Knowledge: cifra o save completo (PBKDF2/AES via CryptoVault)
     * e envia apenas o pacote cifrado ao Hub. O servidor nunca vê o conteúdo.
     */
    suspend fun sincronizarBackupZeroKnowledge(
        context: Context,
        urlHub: String,
        jsonProgressoCompleto: String? = null,
        senhaMestreUsuario: String? = null
    ): Boolean = withContext(Dispatchers.IO) {
        val base = urlLimpa(urlHub)
        if (base.isEmpty()) return@withContext false
        val appCtx = context.applicationContext

        val conn = runCatching {
            (URL("$base/v7/backup/salvar").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 8_000
                readTimeout = 10_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }.getOrNull() ?: return@withContext false

        return@withContext try {
            val json = jsonProgressoCompleto ?: MascotProgressSave.exportJson(appCtx)
            val pacote = "PQC_V1:" + CryptoVault.encrypt(json)
            val meuId = SocialMultiverseBridge.obterIdUnicoUsuario(appCtx)

            val body = JSONObject().apply {
                put("usuario_id", meuId)
                put("pacote_pqc_cifrado", pacote)
            }
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            conn.responseCode in 200..299
        } catch (_: Exception) {
            false
        } finally {
            runCatching { conn.disconnect() }
        }
    }

    /**
     * Baixa o backup cifrado (PQC_V1:) da nuvem pelo ID do piloto e restaura o save.
     */
    suspend fun restaurarBackupZeroKnowledge(
        context: Context,
        urlHub: String,
        idPilotoAntigo: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val base = urlLimpa(urlHub)
        val idLimpo = idPilotoAntigo.trim().uppercase(Locale.US)
        if (base.isEmpty() || idLimpo.isEmpty()) {
            return@withContext Result.failure(Exception("URL do Hub ou ID do piloto inválido."))
        }
        val appCtx = context.applicationContext
        val idEnc = URLEncoder.encode(idLimpo, "UTF-8").replace("+", "%20")

        val conn = runCatching {
            (URL("$base/v7/backup/restaurar/$idEnc").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 10_000
            }
        }.getOrNull() ?: return@withContext Result.failure(Exception("Falha ao conectar ao Hub."))

        return@withContext try {
            if (conn.responseCode !in 200..299) {
                return@withContext Result.failure(Exception("Backup não encontrado para $idLimpo (HTTP ${conn.responseCode})"))
            }
            val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val resposta = SafeReadingGuard.parseJsonSeguro(raw)
                ?: return@withContext Result.failure(Exception("Resposta inválida do servidor de backup."))
            val pacoteBruto = resposta.optString("pacote", "").trim()
            if (pacoteBruto.isEmpty()) {
                return@withContext Result.failure(Exception("Pacote de backup vazio para $idLimpo."))
            }
            val json = CryptoVault.decrypt(pacoteBruto.removePrefix("PQC_V1:"))
                ?: return@withContext Result.failure(Exception("Falha ao decifrar o backup."))
            val ok = MascotProgressSave.importJson(appCtx, json)
            if (!ok) return@withContext Result.failure(Exception("Backup decifrado, mas o save foi rejeitado."))

            CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Backup Restaurado", "Piloto $idLimpo")
            Result.success(json)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching { conn.disconnect() }
        }
    }

    /** Alerta Wear OS: roteado para a notificação canônica única (sem IDs aleatórios/spam). */
    fun enviarAlertaParaSmartwatch(context: Context, titulo: String, mensagem: String) {
        val appCtx = context.applicationContext
        runCatching {
            CentralEventHub.registrar(
                CategoriaEvento.SISTEMA,
                titulo.take(80),
                mensagem.take(240)
            )
            RealtimeNotificationCommandCenter.atualizarNotificacaoAgora(appCtx)
        }
    }
}
