package com.yiqiu.shirohaquiz.state

import android.content.Context
import com.yiqiu.shirohaquiz.ui.text.QuestionImageComparePrefs
import com.yiqiu.shirohaquiz.ui.text.QuestionImagePinMode

/**
 * 对照看图与灯箱外观偏好记忆（对应 Web localStorage 的 shiroha_plus_image_prefs_v1）。
 * 记忆白底托盘、反色护眼与偏好的对照模式；存于独立私有偏好文件，不进入题库备份与局域网同步负载。
 */
object QuestionImageComparePrefsStore {
    private const val PREFS_NAME = "shiroha_plus_image_prefs_v1"
    private const val KEY_WHITE_PLATE = "whitePlate"
    private const val KEY_INVERTED = "inverted"
    private const val KEY_MODE = "mode"

    fun load(context: Context): QuestionImageComparePrefs {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return QuestionImageComparePrefs(
            whitePlate = prefs.getBoolean(KEY_WHITE_PLATE, true),
            inverted = prefs.getBoolean(KEY_INVERTED, false),
            mode = QuestionImagePinMode.fromStorageKey(prefs.getString(KEY_MODE, null))
        )
    }

    fun save(context: Context, prefs: QuestionImageComparePrefs) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_WHITE_PLATE, prefs.whitePlate)
            .putBoolean(KEY_INVERTED, prefs.inverted)
            .putString(KEY_MODE, prefs.mode.storageKey)
            .apply()
    }

    fun update(
        context: Context,
        transform: (QuestionImageComparePrefs) -> QuestionImageComparePrefs
    ): QuestionImageComparePrefs {
        val next = transform(load(context))
        save(context, next)
        return next
    }

    fun saveAppearance(context: Context, whitePlate: Boolean, inverted: Boolean) {
        update(context) { it.copy(whitePlate = whitePlate, inverted = inverted) }
    }
}
