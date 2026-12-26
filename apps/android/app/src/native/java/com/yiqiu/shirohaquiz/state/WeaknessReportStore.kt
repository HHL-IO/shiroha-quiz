package com.yiqiu.shirohaquiz.state

import android.content.Context
import android.content.SharedPreferences
import com.yiqiu.shirohaquiz.ai.diagnosis.WeaknessDiagnosisReport
import org.json.JSONArray

internal object WeaknessReportStore {
    private const val PREFS_NAME = "weakness_diagnosis_reports"
    private const val KEY_REPORTS = "reports_json"
    private const val MAX_REPORTS = 10

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadAll(context: Context): List<WeaknessDiagnosisReport> {
        val raw = prefs(context).getString(KEY_REPORTS, null) ?: return emptyList()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                WeaknessDiagnosisReport.fromJson(obj)?.let(::add)
            }
        }.sortedByDescending { it.createdAt }
    }

    fun save(context: Context, report: WeaknessDiagnosisReport): List<WeaknessDiagnosisReport> {
        val updated = (listOf(report) + loadAll(context).filterNot { it.id == report.id })
            .sortedByDescending { it.createdAt }
            .take(MAX_REPORTS)
        writeAll(context, updated)
        return updated
    }

    fun delete(context: Context, reportId: String): List<WeaknessDiagnosisReport> {
        val updated = loadAll(context).filterNot { it.id == reportId }
        writeAll(context, updated)
        return updated
    }

    private fun writeAll(context: Context, reports: List<WeaknessDiagnosisReport>) {
        val arr = JSONArray()
        reports.forEach { arr.put(it.toJson()) }
        prefs(context).edit().putString(KEY_REPORTS, arr.toString()).commit()
    }
}
