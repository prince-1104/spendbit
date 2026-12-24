package com.expnso.app.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _overallBudget = MutableStateFlow(prefs.getLong("overallBudget", 0))
    /** Monthly budget across all categories in paise, 0 = none. */
    val overallBudget: StateFlow<Long> = _overallBudget.asStateFlow()
    fun setOverallBudget(paise: Long) {
        prefs.edit { putLong("overallBudget", paise) }
        _overallBudget.value = paise
    }

    private val _frontCategories = MutableStateFlow(
        prefs.getString("frontCategories", null)?.split(',')?.mapNotNull { it.toLongOrNull() },
    )
    /** Ids of the categories offered first, in order. Null until the user chooses, see [frontOf]. */
    val frontCategories: StateFlow<List<Long>?> = _frontCategories.asStateFlow()
    fun setFrontCategories(ids: List<Long>?) {
        prefs.edit { if (ids == null) remove("frontCategories") else putString("frontCategories", ids.joinToString(",")) }
        _frontCategories.value = ids
    }

    private val _autoFile = MutableStateFlow(prefs.getBoolean("autoFile", false))
    /** When on, merchants with a known category are filed without asking. */
    val autoFile: StateFlow<Boolean> = _autoFile.asStateFlow()
    fun setAutoFile(on: Boolean) {
        prefs.edit { putBoolean("autoFile", on) }
        _autoFile.value = on
    }
}
