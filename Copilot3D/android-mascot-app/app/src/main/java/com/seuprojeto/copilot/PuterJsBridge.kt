/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Puter.js Bridge para Android — 10/10)
 * ============================================================================
 */

package com.seuprojeto.copilot

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebView
import org.json.JSONObject

class PuterJsBridge(
    context: Context,
    private val onImagemGerada: (String) -> Unit,
    private val onAudioGerado: (String) -> Unit,
    private val onErro: (String) -> Unit,
) {
    @Suppress("unused")
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun imagemGerada(url: String?) {
        val limpo = url?.trim().orEmpty()
        if (limpo.isEmpty()) return
        mainHandler.post { onImagemGerada(limpo) }
    }

    @JavascriptInterface
    fun audioGerado(url: String?) {
        val limpo = url?.trim().orEmpty()
        if (limpo.isEmpty()) return
        mainHandler.post { onAudioGerado(limpo) }
    }

    @JavascriptInterface
    fun erro(mensagem: String?) {
        val limpo = mensagem?.trim().orEmpty().ifEmpty { "Erro desconhecido no Puter.js" }
        mainHandler.post { onErro(limpo) }
    }
}

fun htmlPuterJs(): String {
    return """
    <!DOCTYPE html>
    <html>
    <head><meta charset="UTF-8"><title>Puter Bridge</title></head>
    <body>
    <script src="https://js.puter.com/v2/"></script>
    <script>
    window.puterBridge = {
      gerarImagem: function(prompt, modelo, largura, altura) {
        if (typeof puter === "undefined" || !puter.ai) {
          AndroidBridge.erro("Puter.js ainda não carregado");
          return;
        }
        return puter.ai.txt2img(prompt, {
          model: modelo || "stabilityai/stable-diffusion-xl-base-1.0",
          width: largura || 512,
          height: altura || 512
        }).then(function(img) {
          var src = (img && img.src) ? img.src : String(img || "");
          AndroidBridge.imagemGerada(src);
          return src;
        }).catch(function(err) {
          AndroidBridge.erro("Imagem: " + (err && err.message ? err.message : err));
        });
      },
      gerarAudio: function(texto, voz, engine, provider) {
        if (typeof puter === "undefined" || !puter.ai) {
          AndroidBridge.erro("Puter.js ainda não carregado");
          return;
        }
        return puter.ai.txt2speech(texto, {
          voice: voz || "nova",
          engine: engine || "polly",
          provider: provider || "polly"
        }).then(function(audio) {
          var src = (audio && audio.src) ? audio.src : String(audio || "");
          AndroidBridge.audioGerado(src);
          return src;
        }).catch(function(err) {
          AndroidBridge.erro("Audio: " + (err && err.message ? err.message : err));
        });
      }
    };
    </script>
    </body>
    </html>
    """.trimIndent()
}

@SuppressLint("SetJavaScriptEnabled")
fun configurarWebViewPuter(
    webView: WebView,
    bridge: PuterJsBridge,
) {
    webView.settings.apply {
        javaScriptEnabled = true
        domStorageEnabled = true
        allowFileAccess = false
        allowContentAccess = false
    }
    webView.removeJavascriptInterface("AndroidBridge")
    webView.addJavascriptInterface(bridge, "AndroidBridge")
    webView.loadDataWithBaseURL("https://puter.com", htmlPuterJs(), "text/html", "UTF-8", null)
}

fun chamarGerarImagemPuter(
    webView: WebView,
    prompt: String,
    modelo: String = "stabilityai/stable-diffusion-xl-base-1.0",
    largura: Int = 512,
    altura: Int = 512,
) {
    val pJs = JSONObject.quote(prompt)
    val mJs = JSONObject.quote(modelo)
    val w = largura.coerceIn(128, 2048)
    val h = altura.coerceIn(128, 2048)
    webView.evaluateJavascript(
        "window.puterBridge && window.puterBridge.gerarImagem($pJs, $mJs, $w, $h);",
        null
    )
}

fun chamarGerarAudioPuter(
    webView: WebView,
    texto: String,
    voz: String = "nova",
    engine: String = "polly",
    provider: String = "polly",
) {
    val tJs = JSONObject.quote(texto)
    val vJs = JSONObject.quote(voz)
    val eJs = JSONObject.quote(engine)
    val prJs = JSONObject.quote(provider)
    webView.evaluateJavascript(
        "window.puterBridge && window.puterBridge.gerarAudio($tJs, $vJs, $eJs, $prJs);",
        null
    )
}
