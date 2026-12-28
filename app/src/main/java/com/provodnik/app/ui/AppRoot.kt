package com.provodnik.app.ui

import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.provodnik.app.ProvodnikApp
import com.provodnik.app.data.CategoryType
import com.provodnik.app.data.StartScreen
import com.provodnik.app.data.ThemeMode
import com.provodnik.app.ui.components.LocalContainer
import com.provodnik.app.ui.components.LocalOpenTransfers
import com.provodnik.app.ui.components.TransfersDialog
import com.provodnik.app.ui.files.CategoryScreen
import com.provodnik.app.ui.files.FilesScreen
import com.provodnik.app.ui.files.LocalBrowserScreen
import com.provodnik.app.ui.files.SearchScreen
import com.provodnik.app.ui.home.HomeScreen
import com.provodnik.app.ui.network.NetworkScreen
import com.provodnik.app.ui.network.PcBrowserScreen
import com.provodnik.app.ui.network.QrScannerScreen
import com.provodnik.app.ui.network.SmbBrowserScreen
import com.provodnik.app.ui.settings.SettingsScreen
import com.provodnik.app.ui.theme.ProvodnikTheme
import kotlin.math.abs

@Composable
fun AppRoot() {
    val context = LocalContext.current
    val container = remember { (context.applicationContext as ProvodnikApp).container }
    var themeMode by remember { mutableStateOf(container.store.themeMode) }
    var startScreen by remember { mutableStateOf(container.store.startScreen) }
    val startDestination = remember { container.store.startScreen.route }
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    ProvodnikTheme(darkTheme = darkTheme) {
        CompositionLocalProvider(LocalContainer provides container) {
            val navController = rememberNavController()
            var showTransfers by remember { mutableStateOf(false) }
            val openTransfers: () -> Unit = remember { { showTransfers = true } }
            val tabRoutes = remember { listOf("home", "files", "network", "settings") }

            LaunchedEffect(Unit) {
                container.messenger.messages.collect { message ->
                    Toast.makeText(context.applicationContext, message, Toast.LENGTH_LONG).show()
                }
            }

            val navigateTab: (String) -> Unit = { route ->
                navController.navigate(route) {
                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
            val openLocal: (String) -> Unit = { path ->
                navController.navigate("local?path=${Uri.encode(path)}")
            }
            val backStackEntry by navController.currentBackStackEntryAsState()
            val currentRoute = backStackEntry?.destination?.route

            val density = LocalDensity.current
            val edgePx = with(density) { 36.dp.toPx() }
            val swipeThreshold = with(density) { 90.dp.toPx() }
            val swipeModifier = Modifier.pointerInput(currentRoute, showTransfers, edgePx, swipeThreshold) {
                if (showTransfers) return@pointerInput
                val route = currentRoute ?: return@pointerInput
                val index = tabRoutes.indexOf(route)
                if (index < 0) return@pointerInput
                var totalDrag = 0f
                var blockedBySystemEdge = false
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        // Не перехватываем свайпы у самых краёв экрана: там живёт системный
                        // жест «Назад» на телефонах с безграничным экраном и управлением жестами.
                        blockedBySystemEdge = offset.x < edgePx || offset.x > size.width - edgePx
                        totalDrag = 0f
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        if (!blockedBySystemEdge) {
                            change.consume()
                            totalDrag += dragAmount
                        }
                    },
                    onDragEnd = {
                        if (!blockedBySystemEdge && abs(totalDrag) > swipeThreshold) {
                            val delta = if (totalDrag < 0f) 1 else -1
                            val next = tabRoutes.getOrNull(index + delta)
                            if (next != null) navigateTab(next)
                        }
                        totalDrag = 0f
                        blockedBySystemEdge = false
                    },
                    onDragCancel = {
                        totalDrag = 0f
                        blockedBySystemEdge = false
                    },
                )
            }

            CompositionLocalProvider(LocalOpenTransfers provides openTransfers) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .then(swipeModifier),
                ) {
                    NavHost(navController = navController, startDestination = startDestination) {
                        composable("home") {
                            HomeScreen(
                                onNavigateTab = navigateTab,
                                onOpenLocal = openLocal,
                                onOpenCategory = { type -> navController.navigate("category/${type.name}") },
                                onOpenSearch = { navController.navigate("search") },
                                onOpenNetwork = { navigateTab("network") },
                            )
                        }
                        composable("files") {
                            FilesScreen(
                                onNavigateTab = navigateTab,
                                onOpenLocal = openLocal,
                                onOpenCategory = { type -> navController.navigate("category/${type.name}") },
                                onOpenSearch = { navController.navigate("search") },
                                onOpenNetwork = { navigateTab("network") },
                            )
                        }
                        composable("network") {
                            NetworkScreen(
                                onNavigateTab = navigateTab,
                                onOpenPc = { id -> navController.navigate("pc/$id") },
                                onOpenSmb = { id -> navController.navigate("smb/$id") },
                                onOpenQr = { navController.navigate("qr") },
                            )
                        }
                        composable("settings") {
                            SettingsScreen(
                                onNavigateTab = navigateTab,
                                themeMode = themeMode,
                                onThemeModeChange = { mode ->
                                    themeMode = mode
                                    container.store.themeMode = mode
                                },
                                startScreen = startScreen,
                                onStartScreenChange = { screen ->
                                    startScreen = screen
                                    container.store.startScreen = screen
                                },
                            )
                        }
                        composable(
                            route = "local?path={path}",
                            arguments = listOf(
                                navArgument("path") {
                                    type = NavType.StringType
                                    defaultValue = ""
                                },
                            ),
                        ) { entry ->
                            val path = entry.arguments?.getString("path").orEmpty()
                            LocalBrowserScreen(initialPath = path, onBack = { navController.popBackStack() })
                        }
                        composable(
                            route = "category/{type}",
                            arguments = listOf(navArgument("type") { type = NavType.StringType }),
                        ) { entry ->
                            val type = runCatching {
                                CategoryType.valueOf(entry.arguments?.getString("type").orEmpty())
                            }.getOrDefault(CategoryType.RECENT)
                            CategoryScreen(
                                type = type,
                                onBack = { navController.popBackStack() },
                                onOpenLocalFolder = openLocal,
                            )
                        }
                        composable("search") {
                            SearchScreen(
                                onBack = { navController.popBackStack() },
                                onOpenFolder = openLocal,
                            )
                        }
                        composable(
                            route = "smb/{id}",
                            arguments = listOf(navArgument("id") { type = NavType.StringType }),
                        ) { entry ->
                            val id = entry.arguments?.getString("id").orEmpty()
                            SmbBrowserScreen(connectionId = id, onBack = { navController.popBackStack() })
                        }
                        composable(
                            route = "pc/{id}",
                            arguments = listOf(navArgument("id") { type = NavType.StringType }),
                        ) { entry ->
                            val id = entry.arguments?.getString("id").orEmpty()
                            PcBrowserScreen(connectionId = id, onBack = { navController.popBackStack() })
                        }
                        composable("qr") {
                            QrScannerScreen(
                                onBack = { navController.popBackStack() },
                                onScanned = { value ->
                                    container.qrBus.publish(value)
                                    navController.popBackStack()
                                },
                            )
                        }
                    }
                    if (showTransfers) {
                        val items by container.transfers.items.collectAsState()
                        TransfersDialog(items = items, onDismiss = { showTransfers = false })
                    }
                }
            }
        }
    }
}
