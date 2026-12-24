package com.expnso.core

object Budgets {
    /** Percent of a budget at which an alert is sent. */
    val ALERT_LEVELS = listOf(70, 80, 100)

    fun percent(spentPaise: Long, budgetPaise: Long): Int =
        if (budgetPaise <= 0) 0 else (spentPaise * 100 / budgetPaise).toInt()

    /** The highest alert level reached, or 0. */
    fun level(spentPaise: Long, budgetPaise: Long): Int =
        percent(spentPaise, budgetPaise).let { p -> ALERT_LEVELS.lastOrNull { p >= it } ?: 0 }
}
