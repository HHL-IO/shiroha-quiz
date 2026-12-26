package com.yiqiu.shirohaquiz.state

import android.content.Context
import android.content.SharedPreferences

/**
 * Stores a single undo snapshot of a bank before applying an AI organization plan.
 * Serialized via QuizRepository's existing bank JSON format so all fields stay lossless.
 */
internal object BankOrganizerDrafts {
    private const val PREFS_NAME = "bank_organizer_undo"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveUndoSnapshot(context: Context, bankId: String, bankJson: String): Boolean {
        if (bankId.isBlank() || bankJson.isBlank()) return false
        return prefs(context).edit().putString(bankId, bankJson).commit()
    }

    fun loadUndoSnapshot(context: Context, bankId: String): String? =
        prefs(context).getString(bankId, null)?.takeIf { it.isNotBlank() }

    fun hasUndoSnapshot(context: Context, bankId: String): Boolean =
        loadUndoSnapshot(context, bankId) != null

    fun clearUndoSnapshot(context: Context, bankId: String): Boolean =
        prefs(context).edit().remove(bankId).commit()
}
