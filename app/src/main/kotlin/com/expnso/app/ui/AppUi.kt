package com.expnso.app.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.expnso.app.R

enum class Tab(val label: String, val icon: ImageVector? = null, @param:DrawableRes val drawable: Int = 0) {
    HOME("Home", Icons.Default.Home),
    PAYMENTS("Payments", Icons.AutoMirrored.Filled.List),
    INSIGHTS("Insights", drawable = R.drawable.ic_insights),
    BUDGETS("Budgets", drawable = R.drawable.ic_budget),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppUi(model: MainViewModel) {
    val state by model.state.collectAsStateWithLifecycle()
    val editing by model.editing.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var inSettings by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(model) {
        model.notices.collect { notice ->
            val result = snackbar.showSnackbar(notice.text, actionLabel = notice.undo?.let { "Undo" }, withDismissAction = false)
            if (result == SnackbarResult.ActionPerformed) notice.undo?.invoke()
        }
    }

    editing?.let { current ->
        BackHandler { model.closeEditor() }
        key(current) { PaymentForm(current, model) }
        return
    }

    BackHandler(inSettings || tab != Tab.HOME) { if (inSettings) inSettings = false else tab = Tab.HOME }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(if (inSettings) "Settings" else if (tab == Tab.HOME) "SpendBit" else tab.label) },
                navigationIcon = {
                    if (inSettings) IconButton({ inSettings = false }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                actions = { if (!inSettings) IconButton({ inSettings = true }) { Icon(Icons.Default.Settings, "Settings") } },
            )
        },
        bottomBar = {
            if (!inSettings) NavigationBar {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = t == tab, onClick = { tab = t }, label = { Text(t.label, maxLines = 1, softWrap = false) },
                        icon = { if (t.icon != null) Icon(t.icon, null) else Icon(painterResource(t.drawable), null) },
                    )
                }
            }
        },
        floatingActionButton = {
            if (!inSettings && (tab == Tab.HOME || tab == Tab.PAYMENTS)) {
                ExtendedFloatingActionButton(onClick = { model.addPayment() }, icon = { Icon(Icons.Default.Add, "Add expense") }, text = { Text("Add expense") })
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val modifier = Modifier.padding(padding)
        when {
            state.loading -> Unit
            inSettings -> SettingsScreen(state, model, modifier)
            else -> when (tab) {
                Tab.HOME -> HomeScreen(state, model, modifier, onSetUp = { inSettings = true }, onSeeAll = { tab = Tab.PAYMENTS }, onBudgets = { tab = Tab.BUDGETS })
                Tab.PAYMENTS -> PaymentsScreen(state, modifier, onOpen = { model.editPayment(it.id) })
                Tab.INSIGHTS -> InsightsScreen(state, modifier)
                Tab.BUDGETS -> BudgetsScreen(state, model, modifier)
            }
        }
    }
}
