package com.seuprojeto.copilot.automation.engine

import android.content.Context
import com.seuprojeto.copilot.data.memory.CategoriaEvento
import com.seuprojeto.copilot.data.memory.CentralEventHub
import com.seuprojeto.copilot.ui.design.CantoTelaMascote
import com.seuprojeto.copilot.ui.design.MascotCornerAnchorController
import com.seuprojeto.copilot.ui.design.MestreUnificadoToggleCard
import java.io.File
import java.util.Locale

object ZeroConfigAutoBootstrap {

    private const val PREFS_BOOT = "copilot_zero_config_factory_v12"

    fun inicializarDeFabrica(context: Context) {
        val appCtx = context.applicationContext
        val spBoot = appCtx.getSharedPreferences(PREFS_BOOT, Context.MODE_PRIVATE)
        val primeiraVez = !spBoot.getBoolean("suite_completa_v12_3_ativa", false)

        listOf("plugins", "mods", "scripts", "canvas", "anexos", "midia", "extraidos").forEach { sub ->
            runCatching { File(appCtx.filesDir, "copilot_workspace/$sub").mkdirs() }
        }

        val spModels = appCtx.getSharedPreferences("copilot_free_models_2026", Context.MODE_PRIVATE)
        if (spModels.getString("modelo_ativo_id", "").isNullOrBlank()) {
            spModels.edit()
                .putString("modelo_ativo_id", "pollinations/openai-coder")
                .putString("modelo_ativo_nome", "Pollinations Coder (Zero-Key)")
                .putBoolean("modo_zero_key_ativo", true)
                .apply()
        }

        val spPrefs = appCtx.getSharedPreferences("copilot_prefs", Context.MODE_PRIVATE)
        if (spPrefs.getString("hub_url", "").isNullOrBlank()) {
            spPrefs.edit().putString("hub_url", UnifiedEcosystemRouter.URL_HUB_PRODUCAO).apply()
        }

        if (primeiraVez) {
            spPrefs.edit()
                .putString("gear_roupa_id", spPrefs.getString("gear_roupa_id", "CYBER_ARMOR"))
                .putString("gear_cabeca_id", spPrefs.getString("gear_cabeca_id", "VISOR"))
                .putString("gear_costas_id", spPrefs.getString("gear_costas_id", "ASAS"))
                .putString("classe_mascote_ativa", spPrefs.getString("classe_mascote_ativa", "Estrategista"))
                .putBoolean("auto_resume_opencode_ativo", true)
                .putBoolean("skills_esportes_web_ativos", true)
                .putBoolean("modo_mestre_unificado_ativo", true)
                .apply()

            runCatching { MascotCornerAnchorController.salvarCanto(appCtx, CantoTelaMascote.INFERIOR_DIREITO) }
            runCatching { MestreUnificadoToggleCard.aplicarModoCompletoUnificado(appCtx, true) }

            spBoot.edit()
                .putBoolean("suite_completa_v12_3_ativa", true)
                .putLong("instalado_em_ms", System.currentTimeMillis())
                .apply()

            runCatching {
                CentralEventHub.registrar(
                    CategoriaEvento.SISTEMA,
                    "Suíte Completa Ativada",
                    "Auto-Resume, Skills, Esportes, Pesquisa Web, MCP, Plugins, Canvas e Arsenal 3D ligados."
                )
            }
        } else if (!spPrefs.contains("modo_mestre_unificado_ativo")) {
            spPrefs.edit().putBoolean("modo_mestre_unificado_ativo", true).apply()
        }

        runCatching { RealtimeNotificationCommandCenter.garantirCanal(appCtx) }
    }

    fun configurarChaveOpcionalUsuario(context: Context, provedorRaw: String, chaveRaw: String): String {
        val appCtx = context.applicationContext
        val prov = provedorRaw.lowercase(Locale.ROOT).trim().replace(Regex("[^a-z0-9_-]"), "")
        val chave = chaveRaw.trim()
        if (prov.isEmpty() || (chave.isEmpty() && prov !in setOf("limpar", "reset"))) {
            return "⚠️ Informe a chave. Exemplo: /key gemini SUA_CHAVE"
        }

        val sp = appCtx.getSharedPreferences("copilot_free_models_2026", Context.MODE_PRIVATE).edit()
        return when (prov) {
            "limpar", "reset" -> {
                sp.remove("key_gemini").remove("key_groq").remove("key_openrouter")
                    .remove("key_openai").remove("key_anthropic").remove("key_xai")
                    .remove("key_opencode").remove("key_cline").remove("key_github")
                    .remove("key_github_classic").remove("key_odds").remove("key_cerebras").remove("key_mistral")
                    .putString("modelo_ativo_id", "pollinations/openai-coder")
                    .putString("modelo_ativo_nome", "Pollinations Coder (Zero-Key)")
                    .putBoolean("modo_zero_key_ativo", true)
                    .apply()
                "🔄 Chaves opcionais removidas. Copilot voltou ao modo automático Zero-Key."
            }
            "odds", "sports", "theodds" -> {
                sp.putString("key_odds", chave).apply()
                "✅ Chave odds salva e ativada."
            }
            "github" -> {
                sp.putString("key_github", chave).apply()
                "✅ Chave GitHub configurada."
            }
            "cerebras" -> {
                sp.putString("key_cerebras", chave).putBoolean("modo_zero_key_ativo", false).apply()
                "✅ Chave Cerebras configurada."
            }
            "mistral" -> {
                sp.putString("key_mistral", chave).putBoolean("modo_zero_key_ativo", false).apply()
                "✅ Chave Mistral configurada."
            }
            "openai", "gpt", "anthropic", "claude", "xai", "grok",
            "gemini", "google", "groq", "openrouter", "or", "opencode", "cline", "custom" -> {
                sp.putBoolean("modo_zero_key_ativo", false).apply()
                UniversalAiProviderHub.salvarChaveProvedor(appCtx, prov, chave)
            }
            else -> {
                sp.putString("key_$prov", chave).apply()
                "✅ Chave '$prov' salva."
            }
        }
    }
}
