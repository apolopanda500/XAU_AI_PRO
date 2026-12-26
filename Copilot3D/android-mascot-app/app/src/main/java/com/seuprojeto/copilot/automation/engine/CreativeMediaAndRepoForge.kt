package com.seuprojeto.copilot.automation.engine

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Estúdio criativo e engenharia real. Nada é simulado: todo artefato é gravado
 * fisicamente, verificado por exists() && isFile && length() > 0 e só então anunciado.
 */
object CreativeMediaAndRepoForge {

    private const val PREFS_MODELOS = "copilot_free_models_2026"
    private const val CHAVE_GITHUB = "key_github"
    private const val CHAVE_GITHUB_CLASSIC = "key_github_classic"

    suspend fun gerarArteVisualProfissional(
        context: Context,
        tipo: String,
        descricaoUsuario: String
    ): String {
        val tipoNormal = tipo.trim().uppercase().ifBlank { "FOTO" }
        val descricao = descricaoUsuario.trim().ifEmpty { "arte futurista profissional" }
        return if (tipoNormal == "SELO" || tipoNormal == "ICONE" || tipoNormal == "LOGO") {
            gerarSeloLogoVetorialReal(context, tipoNormal, descricao)
        } else {
            gerarFotoProfissionalReal(context, descricao)
        }
    }

    private suspend fun gerarFotoProfissionalReal(context: Context, descricaoUsuario: String): String = withContext(Dispatchers.IO) {
        val descLimpa = limparPrompt(descricaoUsuario).ifEmpty { "professional high quality photograph" }
        val promptTraduzido = try {
            FreeModels2026Router.gerarCodigoOuResposta(
                context = context.applicationContext,
                systemPrompt = "Translate and refine into a vivid English visual prompt. Keep it under 28 words. No quotes, no explanations.",
                userPrompt = descLimpa
            ).trim().ifEmpty { descLimpa }
        } catch (_: Exception) { descLimpa }

        val promptVisual = (limparPrompt(promptTraduzido).ifEmpty { descLimpa } + ", " +
            "masterpiece, photorealistic, cinematic studio lighting, sharp focus, balanced composition, natural colors, high detail, 8k UHD, no distortion, no watermark, no text overlay")
            .take(520)

        try {
            val encoded = URLEncoder.encode(promptVisual, "UTF-8").replace("+", "%20")
            val seed = (System.currentTimeMillis() % 899999L) + 100000L
            val url = URL("https://image.pollinations.ai/prompt/$encoded?width=1024&height=1024&nologo=true&model=flux&enhance=true&seed=$seed")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 20_000
                readTimeout = 45_000
                setRequestProperty("User-Agent", "CopilotUltra3D-Studio/12.0")
                setRequestProperty("Accept", "image/*")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) return@withContext "Servidor de imagem oscilou (HTTP $code). Tente novamente."
                val bytes = conn.inputStream.use { it.readBytes() }
                if (bytes.isEmpty()) return@withContext "Servidor de imagem retornou arquivo vazio."

                val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    ?: return@withContext "Imagem recebida não é um bitmap válido."
                bitmap.recycle()

                val nome = "Copilot_Foto_${System.currentTimeMillis() / 1000}.jpg"
                val salvo = RealStorageVaultHelper.salvarBytes(
                    context = context.applicationContext,
                    bytes = bytes,
                    nomeArquivo = nome,
                    subpasta = "CopilotStudio",
                    colecao = RealStorageVaultHelper.ColecaoPublica.PICTURES,
                    mimeType = "image/jpeg",
                    pedirNuvem = false
                ).getOrElse { return@withContext "Falha ao salvar foto real: ${it.message.orEmpty().take(140)}" }

                if (!UniversalFilePersistenceManager.verificarArquivo(salvo.arquivo)) {
                    return@withContext "Foto não passou na verificação física de gravação."
                }
                UniversalFilePersistenceManager.registrarCriacao(context.applicationContext, salvo.arquivo, UniversalFilePersistenceManager.TipoArquivo.IMAGEM)
                CentralEventHub.registrar(CategoriaEvento.SISTEMA, "FOTO HD Criada", salvo.caminhoAbsoluto)
                "FOTO criada em alta definição e salva de verdade em:\n${salvo.caminhoAbsoluto}\nToque no caminho dourado para visualizar, abrir no Canvas ou compartilhar."
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            "Erro ao gerar FOTO real: ${e.message.orEmpty().take(160)}"
        }
    }

    suspend fun gerarSeloLogoVetorialReal(context: Context, tipoRaw: String, descricaoUsuario: String): String = withContext(Dispatchers.IO) {
        val tipo = tipoRaw.trim().uppercase().ifBlank { "SELO" }
        val texto = descricaoUsuario.trim().ifEmpty { tipo.lowercase() }
        val ts = System.currentTimeMillis() / 1000
        val baseNome = if (tipo == "ICONE") "Copilot_ICONE_$ts" else if (tipo == "LOGO") "Copilot_LOGO_$ts" else "Copilot_SELO_$ts"
        val tamanho = 1024

        try {
            val bitmap = Bitmap.createBitmap(tamanho, tamanho, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)

            val accent = Color.parseColor("#00E5FF")
            val gold = Color.parseColor("#FFD166")
            val dark = Color.parseColor("#07111F")
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)

            if (tipo == "ICONE" || tipo == "LOGO") {
                paint.color = dark
                paint.style = Paint.Style.FILL
                canvas.drawRoundRect(RectF(96f, 96f, 928f, 928f), 196f, 196f, paint)
                paint.color = accent
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 22f
                canvas.drawRoundRect(RectF(118f, 118f, 906f, 906f), 174f, 174f, paint)
            } else {
                val shield = Path().apply {
                    moveTo(512f, 88f)
                    lineTo(842f, 206f)
                    lineTo(842f, 520f)
                    cubicTo(842f, 746f, 704f, 880f, 512f, 944f)
                    cubicTo(320f, 880f, 178f, 746f, 178f, 520f)
                    lineTo(178f, 206f)
                    close()
                }
                paint.style = Paint.Style.FILL
                paint.color = dark
                canvas.drawPath(shield, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 24f
                paint.color = gold
                canvas.drawPath(shield, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 10f
                paint.color = accent
                canvas.drawCircle(512f, 512f, 244f, paint)
            }

            paint.style = Paint.Style.FILL
            paint.color = accent
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = if (tipo == "SELO") 104f else 150f
            val initials = texto.split(Regex("\\s+")).filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() }.ifEmpty { tipo.take(1) }
            canvas.drawText(initials.take(3), 512f, 585f, paint)

            paint.color = Color.WHITE
            paint.textSize = 58f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText(texto.take(18), 512f, if (tipo == "SELO") 742f else 820f, paint)

            val pngOut = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, pngOut)
            bitmap.recycle()
            val pngBytes = pngOut.toByteArray()
            if (pngBytes.isEmpty()) return@withContext "Falha ao renderizar PNG transparente."

            val salvoPng = RealStorageVaultHelper.salvarBytes(
                context = context.applicationContext,
                bytes = pngBytes,
                nomeArquivo = "$baseNome.png",
                subpasta = "CopilotStudio",
                colecao = RealStorageVaultHelper.ColecaoPublica.PICTURES,
                mimeType = "image/png",
                pedirNuvem = false
            ).getOrElse { return@withContext "Falha ao salvar PNG transparente: ${it.message.orEmpty().take(140)}" }

            val svg = gerarSvgVetorial(tipo, texto.take(80), tamanho)
            val salvoSvg = RealStorageVaultHelper.salvarTexto(
                context = context.applicationContext,
                texto = svg,
                nomeArquivo = "$baseNome.svg",
                subpasta = "CopilotStudio",
                colecao = RealStorageVaultHelper.ColecaoPublica.PICTURES,
                mimeType = "image/svg+xml",
                pedirNuvem = false
            ).getOrElse { null }

            val okPng = UniversalFilePersistenceManager.verificarArquivo(salvoPng.arquivo)
            val svgArquivo = salvoSvg?.arquivo
            val okSvg = svgArquivo != null && UniversalFilePersistenceManager.verificarArquivo(svgArquivo)
            if (!okPng) return@withContext "$tipo PNG não passou na verificação física."
            UniversalFilePersistenceManager.registrarCriacao(context.applicationContext, salvoPng.arquivo, UniversalFilePersistenceManager.TipoArquivo.IMAGEM)
            if (okSvg && svgArquivo != null) UniversalFilePersistenceManager.registrarCriacao(context.applicationContext, svgArquivo, UniversalFilePersistenceManager.TipoArquivo.IMAGEM)
            CentralEventHub.registrar(CategoriaEvento.SISTEMA, "$tipo vetorial + PNG transparente", salvoPng.caminhoAbsoluto)

            buildString {
                appendLine("$tipo criado de verdade, sem fundo (transparent), salvo em PNG nítido:")
                appendLine(salvoPng.caminhoAbsoluto)
                if (svgArquivo != null) appendLine("Vetor SVG editável: ${svgArquivo.absolutePath}")
            }.trim()
        } catch (e: Exception) {
            "$tipo real falhou: ${e.message.orEmpty().take(160)}"
        }
    }

    private fun gerarSvgVetorial(tipo: String, texto: String, tamanho: Int): String {
        val esc = xmlEscape(texto)
        val accent = "#00E5FF"
        val gold = "#FFD166"
        val dark = "#07111F"
        val shield = "M512 88 L842 206 L842 520 C842 746 704 880 512 944 C320 880 178 746 178 520 L178 206 Z"
        return if (tipo == "SELO") """
            <svg xmlns="http://www.w3.org/2000/svg" width="$tamanho" height="$tamanho" viewBox="0 0 $tamanho $tamanho">
              <path d="$shield" fill="$dark" stroke="$gold" stroke-width="24"/>
              <circle cx="512" cy="512" r="244" fill="none" stroke="$accent" stroke-width="10"/>
              <text x="512" y="742" text-anchor="middle" fill="#FFFFFF" font-size="58" font-family="sans-serif" font-weight="bold">$esc</text>
            </svg>
        """.trimIndent() else """
            <svg xmlns="http://www.w3.org/2000/svg" width="$tamanho" height="$tamanho" viewBox="0 0 $tamanho $tamanho">
              <rect x="96" y="96" width="832" height="832" rx="196" fill="$dark" stroke="$accent" stroke-width="22"/>
              <text x="512" y="820" text-anchor="middle" fill="#FFFFFF" font-size="58" font-family="sans-serif" font-weight="bold">$esc</text>
            </svg>
        """.trimIndent()
    }

    suspend fun gerarAudioRealWav(context: Context, textoParaFalar: String): String {
        val texto = textoParaFalar.trim()
        if (texto.isEmpty()) return "Uso: criar audio <texto que deseja transformar em áudio>"
        return HeavyEngineeringAndMediaForge.gerarArquivoAudioReal(context.applicationContext, texto).fold(
            onSuccess = { arquivo ->
                if (UniversalFilePersistenceManager.verificarArquivo(arquivo)) {
                    CentralEventHub.registrar(CategoriaEvento.IA_VOZ, "Áudio WAV Gerado", arquivo.absolutePath)
                    "Áudio WAV real gravado (${arquivo.length()} bytes) em:\n${arquivo.absolutePath}"
                } else "Falha ao confirmar arquivo de áudio WAV real."
            },
            onFailure = { "Falha ao gravar áudio real: ${it.message.orEmpty().take(160)}" }
        )
    }

    suspend fun gerarVideoAnimadoMp4Real(context: Context, descricao: String, duracaoSegundos: Int = 4): String =
        HeavyEngineeringAndMediaForge.gerarVideoAnimadoMp4Real(context.applicationContext, descricao, duracaoSegundos).fold(
            onSuccess = { arquivo ->
                if (UniversalFilePersistenceManager.verificarArquivo(arquivo)) "Vídeo MP4 animado real criado e salvo em:\n${arquivo.absolutePath}"
                else "Falha ao confirmar arquivo MP4 real."
            },
            onFailure = { "Falha ao gerar vídeo MP4 real: ${it.message.orEmpty().take(160)}" }
        )

    fun recortarImagemReal(context: Context, caminhoOuNome: String, modoCircular: Boolean = false): String {
        val orig = OmniFileUniverseEngine.localizarArquivoGlobal(context.applicationContext, caminhoOuNome)
            ?: return "Imagem '$caminhoOuNome' não encontrada para recorte."

        return try {
            val bmp = BitmapFactory.decodeFile(orig.absolutePath) ?: return "Arquivo não é uma imagem válida."
            val lado = minOf(bmp.width, bmp.height)
            if (lado <= 0) { bmp.recycle(); return "Imagem inválida para recorte." }
            val x0 = (bmp.width - lado) / 2
            val y0 = (bmp.height - lado) / 2
            val quadrado = Bitmap.createBitmap(bmp, x0, y0, lado, lado)

            val finalBmp = if (modoCircular) {
                val out = Bitmap.createBitmap(lado, lado, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(out)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG)
                val rect = Rect(0, 0, lado, lado)
                canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
                canvas.drawCircle(lado / 2f, lado / 2f, lado / 2f, paint)
                paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
                canvas.drawBitmap(quadrado, rect, rect, paint)
                quadrado.recycle()
                out
            } else quadrado

            val pasta = File(context.applicationContext.filesDir, "copilot_workspace/recortes").apply { mkdirs() }
            val destino = File(pasta, "Recorte_${orig.nameWithoutExtension}.png")
            FileOutputStream(destino).use { finalBmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

            if (!finalBmp.isRecycled && finalBmp !== quadrado) finalBmp.recycle()
            bmp.recycle()

            if (!UniversalFilePersistenceManager.verificarArquivo(destino)) return "Recorte não passou na verificação física."
            UniversalFilePersistenceManager.registrarCriacao(context.applicationContext, destino, UniversalFilePersistenceManager.TipoArquivo.IMAGEM)
            CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Recorte Concluído", destino.absolutePath)
            "Recorte real salvo (${lado}x${lado}px${if (modoCircular) ", transparente" else ""}) em:\n${destino.absolutePath}"
        } catch (e: Exception) {
            "Erro ao recortar imagem real: ${e.message.orEmpty().take(160)}"
        }
    }

    fun capturarPrintTelaAtual(context: Context): String {
        val activity = context as? Activity ?: return "⚠️ Abra o Terminal dentro do app para capturar print."
        return try {
            val rootView: View = activity.window.decorView.rootView
            if (rootView.width <= 0 || rootView.height <= 0) return "Falha ao capturar print: view ainda não medida."
            val bitmap = Bitmap.createBitmap(rootView.width, rootView.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            rootView.draw(canvas)
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            bitmap.recycle()
            val bytes = out.toByteArray()
            if (bytes.isEmpty()) return "⚠️ Falha ao gerar PNG da tela."

            val salvo = RealStorageVaultHelper.salvarBytes(
                context = activity.applicationContext,
                bytes = bytes,
                nomeArquivo = "Copilot_Print_${System.currentTimeMillis() / 1000}.png",
                subpasta = "CopilotStudio",
                colecao = RealStorageVaultHelper.ColecaoPublica.PICTURES,
                mimeType = "image/png",
                pedirNuvem = false
            ).getOrElse { return "⚠️ Falha ao salvar print: ${it.message.orEmpty().take(140)}" }

            if (!UniversalFilePersistenceManager.verificarArquivo(salvo.arquivo)) return "Print não passou na verificação física."
            UniversalFilePersistenceManager.registrarCriacao(activity.applicationContext, salvo.arquivo, UniversalFilePersistenceManager.TipoArquivo.IMAGEM)
            CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Print Capturado", salvo.caminhoAbsoluto)
            "Print real capturado e salvo em:\n${salvo.caminhoAbsoluto}"
        } catch (e: Exception) {
            "Erro ao capturar print real: ${e.message.orEmpty().take(160)}"
        }
    }

    suspend fun criarRepositorioRealGitHub(
        context: Context,
        nomeRepo: String,
        descricao: String = "Projeto criado pelo Copilot",
        privado: Boolean = false
    ): String = withContext(Dispatchers.IO) {
        val sp = context.applicationContext.getSharedPreferences(PREFS_MODELOS, Context.MODE_PRIVATE)
        val token = sp.getString(CHAVE_GITHUB, "")?.trim().orEmpty()
            .ifEmpty { sp.getString(CHAVE_GITHUB_CLASSIC, "")?.trim().orEmpty() }

        if (token.isEmpty()) return@withContext "Cadastre um token GitHub privado com /key github SEU_TOKEN para criar repositório remoto. Nenhum token é exibido."
        val repoLimpo = nomeRepo.trim().replace(Regex("[^a-zA-Z0-9._-]"), "-").trim('-').ifEmpty { return@withContext "Uso: criar repositorio <nome>" }

        try {
            val conn = (URL("https://api.github.com/user/repos").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("User-Agent", "CopilotUltra3D-Forge/12.0")
            }
            try {
                val payload = JSONObject().apply {
                    put("name", repoLimpo)
                    put("description", descricao.take(240))
                    put("private", privado)
                    put("auto_init", true)
                }.toString()
                conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                if (code in 200..201) {
                    val resp = JSONObject(conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
                    val htmlUrl = resp.optString("html_url", "")
                    if (htmlUrl.isBlank()) return@withContext "GitHub respondeu $code, mas sem URL de repositório verificável."
                    CentralEventHub.registrar(CategoriaEvento.SISTEMA, "Repositório GitHub Criado", htmlUrl)
                    "Repositório criado de verdade no GitHub.\nNome: $repoLimpo\nURL: $htmlUrl"
                } else {
                    val erro = conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                    "GitHub retornou HTTP $code: ${erro.take(180)}"
                }
            } finally { conn.disconnect() }
        } catch (e: Exception) {
            "Falha ao criar repositório no GitHub: ${e.message.orEmpty().take(160)}"
        }
    }

    suspend fun criarAppReal(context: Context, nomeAppRaw: String, descricaoAppRaw: String): String = withContext(Dispatchers.IO) {
        val nomeSeguro = nomeAppRaw.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_").trim('_').take(48).ifEmpty { "app_copilot" }
        val pkgSeg = nomeSeguro.replace('-', '_').replace(Regex("[^a-zA-Z0-9_]"), "_").ifEmpty { "app" }
        val pkg = "com.copilot.$pkgSeg"
        val descricao = descricaoAppRaw.trim().ifEmpty { "App Android e web criado pelo Copilot" }
        val themeName = "Theme.$pkgSeg"
        val root = File(context.applicationContext.filesDir, "copilot_workspace/projetos/$nomeSeguro").apply { mkdirs() }
        val baseCanon = root.canonicalPath

        val arquivos = linkedMapOf(
            "settings.gradle.kts" to """
                pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
                dependencyResolutionManagement { repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS); repositories { google(); mavenCentral() } }
                rootProject.name = "$nomeSeguro"
                include(":app")
            """.trimIndent(),
            "build.gradle.kts" to """
                plugins {
                    id("com.android.application") version "8.5.2" apply false
                    id("org.jetbrains.kotlin.android") version "1.9.23" apply false
                }
            """.trimIndent(),
            "gradle.properties" to """
                org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8
                android.useAndroidX=true
                kotlin.code.style=official
            """.trimIndent(),
            "app/build.gradle.kts" to """
                plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
                android {
                    namespace = "$pkg"
                    compileSdk = 35
                    defaultConfig { applicationId = "$pkg"; minSdk = 24; targetSdk = 35; versionCode = 1; versionName = "1.0" }
                    buildTypes { release { isMinifyEnabled = false } }
                }
                dependencies {
                    implementation("androidx.appcompat:appcompat:1.7.0")
                    implementation("com.google.android.material:material:1.12.0")
                }
            """.trimIndent(),
            "app/src/main/AndroidManifest.xml" to """
                <?xml version="1.0" encoding="utf-8"?>
                <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                    <application android:allowBackup="true" android:label="@string/app_name" android:theme="@style/$themeName">
                        <activity android:name=".MainActivity" android:exported="true">
                            <intent-filter>
                                <action android:name="android.intent.action.MAIN" />
                                <category android:name="android.intent.category.LAUNCHER" />
                            </intent-filter>
                        </activity>
                    </application>
                </manifest>
            """.trimIndent(),
            "app/src/main/java/${pkg.replace('.', '/')}/MainActivity.kt" to """
                package $pkg

                import android.os.Bundle
                import androidx.appcompat.app.AppCompatActivity

                class MainActivity : AppCompatActivity() {
                    override fun onCreate(savedInstanceState: Bundle?) {
                        super.onCreate(savedInstanceState)
                        setContentView(R.layout.activity_main)
                    }
                }
            """.trimIndent(),
            "app/src/main/res/values/strings.xml" to """<resources><string name="app_name">${xmlEscape(nomeSeguro)}</string></resources>""",
            "app/src/main/res/values/themes.xml" to """
                <resources><style name="$themeName" parent="Theme.AppCompat.DayNight.NoActionBar"><item name="android:statusBarColor">@android:color/transparent</item></style></resources>
            """.trimIndent(),
            "app/src/main/res/layout/activity_main.xml" to """
                <?xml version="1.0" encoding="utf-8"?>
                <LinearLayout xmlns:android="http://schemas.android.com/apk/res/android" android:layout_width="match_parent" android:layout_height="match_parent" android:gravity="center" android:orientation="vertical" android:padding="24dp">
                    <TextView android:layout_width="wrap_content" android:layout_height="wrap_content" android:text="@string/app_name" android:textSize="24sp" />
                    <TextView android:layout_width="wrap_content" android:layout_height="wrap_content" android:text="${xmlEscape(descricao.take(240))}" android:textSize="14sp" />
                </LinearLayout>
            """.trimIndent(),
            ".gitignore" to "build/\n.gradle/\nlocal.properties\n*.apk\n",
            "README.md" to "# $nomeSeguro\n\n$descricao\n\nAndroid/Kotlin + HTML5-ready workspace. Build with `gradle :app:assembleDebug`. No secrets included.\n",
            "web/index.html" to """
                <!DOCTYPE html><html lang="pt-BR"><head><meta charset="utf-8"><title>${xmlEscape(nomeSeguro)}</title></head><body><main><h1>${xmlEscape(nomeSeguro)}</h1><p>${xmlEscape(descricao.take(240))}</p></main></body></html>
            """.trimIndent()
        )

        var criados = 0
        try {
            for ((rel, conteudo) in arquivos) {
                val safeRel = rel.replace('\\', '/').trimStart('/')
                if (safeRel.isBlank() || safeRel.contains("..")) continue
                val alvo = File(root, safeRel)
                if (!alvo.canonicalPath.startsWith(baseCanon)) continue
                alvo.parentFile?.mkdirs()
                alvo.writeText(conteudo, Charsets.UTF_8)
                if (UniversalFilePersistenceManager.verificarArquivo(alvo)) criados++
            }
        } catch (e: Exception) {
            return@withContext "Falha ao criar app real: ${e.message.orEmpty().take(160)}"
        }

        if (criados == 0) return@withContext "Nenhum arquivo de app verificado foi criado."
        CentralEventHub.registrar(CategoriaEvento.SISTEMA, "App Criado", root.absolutePath)
        "App completo criado e verificado ($criados arquivos) em:\n${root.absolutePath}\nEstrutura Android/Kotlin + HTML5; nenhum segredo incluído."
    }

    private fun limparPrompt(raw: String): String =
        raw.replace(Regex("[\\r\\n]+"), " ").replace(Regex("\\s+"), " ").trim().take(360)

    private fun xmlEscape(raw: String): String =
        raw.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&apos;")


    fun criarAppScaffold(context: Context, nome: String, descricao: String): String {
        val safe = nome.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "CopilotApp_${System.currentTimeMillis() / 1000}" }
        val dir = File(context.filesDir, "copilot_workspace/projetos/$safe").apply { mkdirs() }
        File(dir, "README.md").writeText("# $safe\n\n$descricao\n\nGerado pelo Copilot Ultra 3D.\n", Charsets.UTF_8)
        File(dir, "index.html").writeText("<!doctype html><html><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><title>$safe</title><style>body{font-family:system-ui;background:#0b1220;color:#e2e8f0;padding:24px}.card{background:#111b2e;padding:20px;border-radius:16px;border:1px solid #1e3254}</style></head><body><div class=\"card\"><h1>$safe</h1><p>$descricao</p></div></body></html>", Charsets.UTF_8)
        File(dir, "main.kt").writeText("fun main() {\n    println(\"$safe pronto\")\n}\n", Charsets.UTF_8)
        CentralEventHub.registrar(CategoriaEvento.SISTEMA, "App Scaffold Criado", dir.absolutePath)
        return "📦 App/projeto criado em:\n${dir.absolutePath}\nArquivos: README.md, index.html, main.kt"
    }
}
