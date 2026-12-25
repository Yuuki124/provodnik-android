package com.provodnik.app.ui

import android.net.Uri
import android.widget.Toast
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
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.provodnik.app.ProvodnikApp
import com.provodnik.app.data.CategoryType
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
import com.provodnik.app.ui.theme.ProvodnikTheme

@Composable
fun AppRoot() {
    val context = LocalContext.current
    val container = remember { (context.applicationContext as ProvodnikApp).container }
    ProvodnikTheme {
        CompositionLocalProvider(LocalContainer provides container) {
            val navController = rememberNavController()
            var showTransfers by remember { mutableStateOf(false) }
            val openTransfers: () -> Unit = remember { { showTransfers = true } }

            LaunchedEffect(Unit) {
                container.messenger.messages.collect { message ->
                    Toast.makeText(context.applicationContext, message, Toast.LENGTH_LONG).show()
                }
            }

            val navigateTab: (String) -> Unit = { route ->
                navController.navigate(route) {
                    popUpTo("home") { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
            val openLocal: (String) -> Unit = { path ->
                navController.navigate("local?path=${Uri.encode(path)}")
            }

            CompositionLocalProvider(LocalOpenTransfers provides openTransfers) {
                Box(Modifier.fillMaxSize()) {
                    NavHost(navController = navController, startDestination = "home") {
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
