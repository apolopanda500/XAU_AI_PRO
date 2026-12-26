package com.seuprojeto.copilot.automation.engine

import android.content.Context
import android.net.Uri
import android.os.Environment
import java.io.File

object DocumentEditorEngine {

    fun lerDocumentoUri(context: Context, uri: Uri): String {
        return try {
            context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
        } catch (e: Exception) {
            "Erro ao ler documento: ${e.message}"
        }
    }

    fun salvarEdicaoDocumentoUri(context: Context, uri: Uri, conteudoAtualizado: String): Result<String> {
        return try {
            val anterior = lerDocumentoUri(context, uri)
            if (anterior.isNotEmpty() && !anterior.startsWith("Erro ao ler")) {
                val pastaBackup = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    "CopilotBackups"
                ).apply { mkdirs() }
                File(pastaBackup, "backup_doc_${System.currentTimeMillis() / 1000}.txt").writeText(anterior, Charsets.UTF_8)
            }
            context.contentResolver.openOutputStream(uri, "wt")?.bufferedWriter(Charsets.UTF_8)?.use {
                it.write(conteudoAtualizado)
            } ?: return Result.failure(Exception("Não foi possível abrir saída para URI."))
            Result.success("Documento salvo (backup em Downloads/CopilotBackups quando aplicável).")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun atualizarLinhaCsv(arquivoCsv: File, indiceLinha: Int, novaLinhaCsv: String): Boolean {
        if (!arquivoCsv.exists()) return false
        val linhas = arquivoCsv.readLines(Charsets.UTF_8).toMutableList()
        if (indiceLinha !in linhas.indices) return false
        linhas[indiceLinha] = novaLinhaCsv
        arquivoCsv.writeText(linhas.joinToString("\n"), Charsets.UTF_8)
        return true
    }
}
