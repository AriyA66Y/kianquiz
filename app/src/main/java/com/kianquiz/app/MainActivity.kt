package com.kianquiz.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.kianquiz.app.domain.FontScale
import com.kianquiz.app.domain.ThemeMode
import com.kianquiz.app.ui.AppViewModel
import com.kianquiz.app.ui.bank.BankScreen
import com.kianquiz.app.ui.exam.ExamScreen
import com.kianquiz.app.ui.profiles.ProfilesScreen
import com.kianquiz.app.ui.settings.SettingsScreen
import com.kianquiz.app.ui.study.StudyScreen
import com.kianquiz.app.ui.theme.KianQuizTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as KianQuizApp).container
        setContent {
            val appVm: AppViewModel = viewModel(factory = AppViewModel.factory(container))
            val active by appVm.activeProfile.collectAsStateWithLifecycle()
            val profiles by appVm.profiles.collectAsStateWithLifecycle()
            val theme = active?.settings?.theme ?: ThemeMode.SYSTEM.name
            val dark = when (theme) {
                ThemeMode.DARK.name -> true
                ThemeMode.LIGHT.name -> false
                else -> androidx.compose.foundation.isSystemInDarkTheme()
            }
            val fontScale = FontScale.factor(active?.settings?.fontScale ?: FontScale.DEFAULT)
            KianQuizTheme(darkTheme = dark, fontScale = fontScale) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    KianQuizApp(appVm, container, profiles, active?.profile?.id, active?.profile?.name, active?.profile?.bankTitle)
                }
            }
        }
    }
}

private data class Tab(val route: String, val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KianQuizApp(
    appVm: AppViewModel,
    container: AppContainer,
    profiles: List<com.kianquiz.app.data.local.ProfileEntity>,
    activeId: String?,
    activeName: String?,
    bankTitle: String?
) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val tabs = listOf(
        Tab("study", "مطالعه", Icons.AutoMirrored.Filled.MenuBook),
        Tab("bank", "بانک سوال", Icons.Filled.CollectionsBookmark),
        Tab("exam", "آزمون", Icons.Filled.Quiz),
        Tab("settings", "تنظیمات", Icons.Filled.Settings)
    )
    val active = appVm.activeProfile.collectAsStateWithLifecycle().value
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = bankTitle ?: "کیان‌کوییز",
                        maxLines = 1
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { nav.navigate("profiles") }) {
                        Icon(Icons.Filled.Person, contentDescription = "پروفایل‌ها")
                    }
                },
                actions = {
                    IconButton(onClick = { appVm.toggleTheme() }) {
                        val dark = active?.settings?.theme == ThemeMode.DARK.name
                        Icon(
                            if (dark) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                            contentDescription = if (dark) "تم روشن" else "تم تاریک"
                        )
                    }
                }
            )
        },
        bottomBar = {
            if (route != "profiles") {
                NavigationBar {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = route == tab.route,
                            onClick = {
                                if (route != tab.route) nav.navigate(tab.route) {
                                    popUpTo("study") { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = "study",
            modifier = Modifier.padding(padding)
        ) {
            composable("profiles") {
                ProfilesScreen(vm = appVm, profiles = profiles, activeId = activeId, onBack = { nav.popBackStack() })
            }
            composable("bank") {
                BankScreen(container = container, appVm = appVm, activeId = activeId, onNeedProfile = { nav.navigate("profiles") })
            }
            composable("study") {
                StudyScreen(container = container, appVm = appVm, activeId = activeId, onNeedProfile = { nav.navigate("profiles") })
            }
            composable("exam") {
                ExamScreen(container = container, appVm = appVm, activeId = activeId, onNeedProfile = { nav.navigate("profiles") })
            }
            composable("settings") {
                SettingsScreen(container = container, appVm = appVm, activeId = activeId, onNeedProfile = { nav.navigate("profiles") })
            }
        }
    }
}
