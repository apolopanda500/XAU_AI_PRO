package com.seuprojeto.copilot.automation.engine

import android.content.Context
import android.os.Environment
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import com.seuprojeto.copilot.data.memory.SafeReadingGuard
import com.seuprojeto.copilot.domain.rpg.MasterProgressionSystem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Forja pesada hibrida: operacoes de engenharia que o celular nao consegue fazer sozinho
 * (clone via API do GitHub, build APK na nuvem), plus audio WAV real e auto-ajuste de texto/codigo.
 *
 * NUNCA imprime/loga tokens. O token do GitHub, quando existe, fica apenas em
 * SharedPreferences privadas (`copilot_free_models_2026` / `key_github`) e e enviado
 * somente no cabecalho HTTPS da API oficial.
 */
object HeavyEngineeringAndMediaForge {

    private const val PREFS_MODELOS = "copilot_free_models_2026"
    private const val CHAVE_GITHUB = "key_github"
    private const val LIMITE_ARQUIVOS = 45
    private const val LIMITE_BYTES_ARQUIVO = 150_000

    private fun tokenGithub(context: Context): String {
        val sp = context.applicationContext.getSharedPreferences(PREFS_MODELOS, Context.MODE_PRIVATE)
        return sp.getString(CHAVE_GITHUB, "")?.trim().orEmpty()
            .ifEmpty { sp.getString("key_github_classic", "")?.trim().orEmpty() }
    }

    private fun normalizarOwnerRepo(ownerRepo: String): String =
        ownerRepo.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removePrefix("git@github.com:")
            .removeSuffix(".git")
            .trim('/')

    private fun codificarSegmento(s: String): String =
        URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    private fun codificarCaminho(caminho: String): String =
        caminho.split('/').joinToString("/") { codificarSegmento(it) }

    /** 1. Clona a arvore de arquivos via GitHub Trees + Raw Content API. */
    suspend fun clonarRepositorioGitHub(
        context: Context,
        ownerRepo: String,
        branch: String = "main",
        onProgresso: (String) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        try {
            val limpo = normalizarOwnerRepo(ownerRepo)
            if (limpo.isBlank() || limpo.count { it == '/' } != 1) {
                return@withContext Result.failure(Exception("Informe o repositório como usuario/repositorio."))
            }
            val token = tokenGithub(appCtx)
            val nomePasta = codificarSegmento(limpo.substringAfterLast('/'))
            val destino = File(appCtx.filesDir, "copilot_workspace/$nomePasta").apply { mkdirs() }
            val raizDestino = destino.canonicalPath

            onProgresso("Lendo árvore de $limpo ($branch)...")
            val treeUrl = URL("https://api.github.com/repos/$limpo/git/trees/${codificarSegmento(branch)}?recursive=1")
            val conn = (treeUrl.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12_000
                readTimeout = 15_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                setRequestProperty("User-Agent", "CopilotUltra3D-Forge/12.0")
                if (token.isNotBlank()) setRequestProperty("Authorization", "Bearer $token")
            }

            val jsonTree: JSONObject
            try {
                val codigo = conn.responseCode
                if (codigo !in 200..299) {
                    return@withContext Result.failure(Exception("GitHub Trees API respondeu HTTP $codigo."))
                }
                val rawStr = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                jsonTree = SafeReadingGuard.parseJsonSeguro(rawStr)
                    ?: return@withContext Result.failure(Exception("Resposta inválida da API de árvore do GitHub."))
            } finally {
                conn.disconnect()
            }

            if (jsonTree.optBoolean("truncated", false)) {
                onProgresso("Árvore extensa: serão baixados os primeiros $LIMITE_ARQUIVOS arquivos.")
            }

            val tree = jsonTree.optJSONArray("tree") ?: JSONArray()
            var baixados = 0
            var ignorados = 0

            for (i in 0 until tree.length()) {
                if (baixados >= LIMITE_ARQUIVOS) break
                val item = tree.optJSONObject(i) ?: continue
                if (item.optString("type") != "blob") continue

                val path = item.optString("path")
                if (path.isBlank() || path.startsWith("/") || path.split('/').any { it == ".." }) {
                    ignorados++
                    continue
                }
                val size = item.optInt("size", 0)
                if (size > LIMITE_BYTES_ARQUIVO) {
                    ignorados++
                    continue
                }

                val rawUrl = URL("https://raw.githubusercontent.com/$limpo/${codificarSegmento(branch)}/${codificarCaminho(path)}")
                val rawConn = (rawUrl.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8_000
                    readTimeout = 10_000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "CopilotUltra3D-Forge/12.0")
                    if (token.isNotBlank()) setRequestProperty("Authorization", "Bearer $token")
                }

                try {
                    if (rawConn.responseCode !in 200..299) {
                        ignorados++
                        continue
                    }
                    val conteudo = rawConn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val alvo = File(destino, path)
                    if (!alvo.canonicalPath.startsWith(raizDestino + File.separator)) {
                        ignorados++
                        continue
                    }
                    alvo.parentFile?.mkdirs()
                    alvo.writeText(conteudo, Charsets.UTF_8)
                    baixados++
                    if (baixados % 10 == 0) onProgresso("Baixados $baixados arquivos...")
                } catch (_: Exception) {
                    ignorados++
                } finally {
                    rawConn.disconnect()
                }
            }

            registrarAprendizadoTecnico(appCtx, "Clone via GitHub Trees API: $limpo ($baixados arquivos).")
            Result.success("✅ Repositório '$limpo' clonado em copilot_workspace/${destino.name} ($baixados arquivos, $ignorados ignorados).")
        } catch (e: Exception) {
            Result.failure(Exception("Falha no clone: ${e.message.orEmpty().take(200)}"))
        }
    }
    /** 2. Dispara workflow de build de APK na nuvem (GitHub Actions). */
    suspend fun dispararBuildApkNaNuvem(
        context: Context,
        ownerRepo: String = "apolopanda500/copilot-ultra-3d-system",
        workflowFile: String = "build_android_apk.yml",
        branch: String = "main"
    ): Result<String> = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val token = tokenGithub(appCtx)
        if (token.isBlank()) {
            return@withContext Result.failure(Exception("Conecte sua conta GitHub (/key github <token>) para disparar builds remotos."))
        }

        val limpo = normalizarOwnerRepo(ownerRepo)
        val url = URL("https://api.github.com/repos/$limpo/actions/workflows/${codificarSegmento(workflowFile)}/dispatches")
        val conn = runCatching {
            (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 12_000
                readTimeout = 15_000
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                setRequestProperty("User-Agent", "CopilotUltra3D-Forge/12.0")
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }.getOrNull() ?: return@withContext Result.failure(Exception("Falha ao conectar ao GitHub Actions."))

        return@withContext try {
            conn.outputStream.use { it.write(JSONObject().put("ref", branch).toString().toByteArray(Charsets.UTF_8)) }
            val codigo = conn.responseCode
            if (codigo !in 200..299) {
                val err = conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                val erro = runCatching { SafeReadingGuard.parseJsonSeguro(err)?.optString("message", "").orEmpty() }.getOrDefault("")
                Result.failure(Exception("Falha ao disparar workflow (HTTP $codigo): ${(erro.ifBlank { err }).take(160)}"))
            } else {
                CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Build APK Disparado", "$limpo ($branch) via $workflowFile")
                registrarAprendizadoTecnico(appCtx, "Build APK na nuvem disparado: $limpo ($branch).")
                Result.success("🚀 Build na nuvem iniciado em $limpo ($branch). Acompanhe a aba Actions do GitHub.")
            }
        } catch (e: Exception) {
            Result.failure(Exception("Falha no build remoto: ${e.message.orEmpty().take(200)}"))
        } finally {
            conn.disconnect()
        }
    }
    /** 3. Sintetiza um arquivo WAV real (pasta Music/CopilotAudio do app, sem pedir permissao de storage). */
    suspend fun gerarArquivoAudioReal(
        context: Context,
        textoParaFalar: String,
        nomeArquivo: String = "Copilot_Audio"
    ): Result<File> = withContext(Dispatchers.Main) {
        val textoLimpo = textoParaFalar.trim()
        if (textoParaFalar.isBlank() || textoLimpo.isEmpty()) {
            return@withContext Result.failure(Exception("Informe o texto que deve ser convertido em áudio."))
        }
        val appCtx = context.applicationContext
        val base = appCtx.getExternalFilesDir(Environment.DIRECTORY_MUSIC)
            ?: File(appCtx.filesDir, "Music")
        val pastaAudio = File(base, "CopilotAudio").apply { mkdirs() }
        val nomeSeguro = nomeArquivo.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(40).ifEmpty { "Copilot_Audio" }
        val destino = File(pastaAudio, "${nomeSeguro}_${System.currentTimeMillis() / 1000}.wav")

        suspendCancellableCoroutine { cont ->
            var tts: TextToSpeech? = null
            fun finalizar(resultado: Result<File>) {
                try { tts?.shutdown() } catch (_: Exception) {}
                if (cont.isActive) cont.resume(resultado)
            }
            tts = TextToSpeech(appCtx) { status ->
                if (status != TextToSpeech.SUCCESS) {
                    finalizar(Result.failure(Exception("Motor de síntese de áudio indisponível.")))
                    return@TextToSpeech
                }
                val motor = tts ?: run {
                    finalizar(Result.failure(Exception("Motor de áudio não inicializado.")))
                    return@TextToSpeech
                }
                try { motor.language = Locale("pt", "BR") } catch (_: Exception) {}
                val utteranceId = "forge_audio_${System.currentTimeMillis()}"
                motor.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {}
                    override fun onDone(id: String?) {
                        CoroutineScope(Dispatchers.IO).launch {
                            val finalFile = runCatching {
                                if (destino.exists() && destino.length() > 0L) {
                                    UniversalFilePersistenceManager.salvarLocalmente(
                                        appCtx, destino.readBytes(), destino.name, UniversalFilePersistenceManager.TipoArquivo.AUDIO
                                    ) ?: destino
                                } else destino
                            }.getOrDefault(destino)
                            CentralEventHub.registrar(CategoriaEvento.IA_VOZ, "Áudio Gerado", finalFile.absolutePath)
                            registrarAprendizadoTecnico(appCtx, "Áudio WAV sintetizado: ${finalFile.name}")
                            finalizar(Result.success(finalFile))
                        }
                    }
                    override fun onError(id: String?) {
                        finalizar(Result.failure(Exception("Erro ao gravar arquivo de áudio.")))
                    }
                    override fun onStop(id: String?, interrupted: Boolean) {
                        if (interrupted) finalizar(Result.failure(Exception("Síntese interrompida.")))
                    }
                })
                try {
                    motor.synthesizeToFile(textoLimpo.take(1500), null, destino, utteranceId)
                } catch (e: Exception) {
                    finalizar(Result.failure(Exception("Falha ao sintetizar: ${e.message.orEmpty().take(120)}")))
                }
            }
            cont.invokeOnCancellation { try { tts?.shutdown() } catch (_: Exception) {} }
        }
    }
    /** Vídeo MP4 animado real, usando o motor nativo verificado. */
    suspend fun gerarVideoAnimadoMp4Real(context: Context, temaVideo: String, duracaoSegundos: Int = 4): Result<File> =
        MultimodalStudioCreatorEngine.gerarVideoMp4Real(context.applicationContext, temaVideo, duracaoSegundos)

    /** 4. Correcao automatica de redacao/codigo usando o roteador de modelos ja existente. */
    suspend fun corrigirEAjustarEscrita(context: Context, textoOuCodigo: String): String {
        val entrada = textoOuCodigo.trim()
        if (textoOuCodigo.isBlank() || entrada.isEmpty()) return "Informe o texto ou código que deseja revisar."
        val systemPrompt = """
            Voce e o revisor inteligente do Copilot.
            Se o texto for portugues/redacao: corrija ortografia, acentuacao, clareza e devolva a versao pronta.
            Se for codigo-fonte: corrija erros de sintaxe, imports e bugs mantendo a logica original.
            Responda direto com o resultado corrigido, sem comentarios extras.
        """.trimIndent()
        val corrigido = try {
            FreeModels2026Router.gerarCodigoOuResposta(context.applicationContext, systemPrompt, entrada)
        } catch (e: Exception) {
            return "Nao foi possivel corrigir agora: ${e.message.orEmpty().take(160)}"
        }
        val final = corrigido.ifBlank { entrada }
        registrarAprendizadoTecnico(context.applicationContext, "Auto-ajuste de escrita/codigo aplicado.")
        return final
    }

    /** 5. Registro de aprendizado tecnico contínuo (sem duplicar XP artificial). */
    fun registrarAprendizadoTecnico(context: Context, habilidadeAprendida: String) {
        try {
            BackgroundLivingAndXpEngine.registrarAprendizadoDiarioReal(context.applicationContext, habilidadeAprendida)
        } catch (_: Exception) {}
        try {
            MasterProgressionSystem.registrarEvento(context.applicationContext, MasterProgressionSystem.EventoReal.MISSAO_CONCLUIDA)
        } catch (_: Exception) {}
    }
}
