package com.seuprojeto.copilot

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate

/**
 * Application do Copilot.
 *
 * O app é desenhado do zero com a paleta escura do tema "Cyber", mas os widgets
 * nativos (AlertDialog, EditText de seleção, menus) herdam o tema DayNight do
 * sistema. Em aparelho configurado no modo claro isso gerava caixas brancas no
 * meio da interface escura (ex.: "Editor de Scripts").
 *
 * Fixar o modo noturno no AppCompat garante que diálogos e widgets nativos
 * nasçam escuros, independentemente do tema do sistema.
 */
class CopilotApplication : Application() {
    override fun onCreate() {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
        super.onCreate()
    }
}
