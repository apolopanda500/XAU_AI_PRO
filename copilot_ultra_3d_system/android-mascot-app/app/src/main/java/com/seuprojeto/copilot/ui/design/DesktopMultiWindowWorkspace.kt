package com.seuprojeto.copilot.ui.design

import android.content.Context
import android.content.Intent
import android.os.Build
import com.seuprojeto.copilot.MainActivity

/** DesktopMultiWindowWorkspace: segunda janela simultanea estilo PC (split/adjacent). */
object DesktopMultiWindowWorkspace {

    fun abrirSegundaJanelaSimultanea(context: Context, abaInicial: Int = 3) {
        val intent = Intent(context, MainActivity::class.java).apply {
            putExtra("aba_inicial_forcada", abaInicial)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) addFlags(Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT)
        }
        context.startActivity(intent)
    }
}
