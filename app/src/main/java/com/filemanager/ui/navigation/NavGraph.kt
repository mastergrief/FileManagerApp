package com.filemanager.ui.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.filemanager.ui.screens.bookmarks.BookmarksScreen
import com.filemanager.ui.screens.files.FilesScreen
import com.filemanager.ui.screens.search.SearchScreen
import com.filemanager.ui.screens.terminal.TerminalScreen
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

sealed class Screen(val route: String) {
    object Files : Screen("files")
    object Terminal : Screen("terminal?directory={directory}") {
        fun createRoute(directory: String? = null): String {
            return if (directory != null) {
                val encoded = URLEncoder.encode(directory, StandardCharsets.UTF_8.toString())
                "terminal?directory=$encoded"
            } else {
                "terminal"
            }
        }
    }
    object Bookmarks : Screen("bookmarks")
    object Search : Screen("search?path={path}") {
        fun createRoute(path: String): String {
            val encoded = URLEncoder.encode(path, StandardCharsets.UTF_8.toString())
            return "search?path=$encoded"
        }
    }
}

@Composable
fun NavGraph(
    navController: NavHostController,
    startDestination: String = Screen.Files.route
) {
    NavHost(
        navController = navController,
        startDestination = startDestination
    ) {
        composable(Screen.Files.route) {
            FilesScreen(
                onOpenTerminal = { path ->
                    navController.navigate(Screen.Terminal.createRoute(path))
                }
            )
        }

        composable(
            route = Screen.Terminal.route,
            arguments = listOf(
                navArgument("directory") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val encodedDirectory = backStackEntry.arguments?.getString("directory")
            val directory = encodedDirectory?.let {
                URLDecoder.decode(it, StandardCharsets.UTF_8.toString())
            }
            TerminalScreen(initialDirectory = directory)
        }

        composable(Screen.Bookmarks.route) {
            BookmarksScreen(
                onBookmarkClick = { path ->
                    navController.navigate(Screen.Files.route) {
                        popUpTo(Screen.Files.route) { inclusive = true }
                    }
                }
            )
        }

        composable(
            route = Screen.Search.route,
            arguments = listOf(
                navArgument("path") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val encodedPath = backStackEntry.arguments?.getString("path")
            val path = encodedPath?.let {
                URLDecoder.decode(it, StandardCharsets.UTF_8.toString())
            }
            SearchScreen(
                initialPath = path,
                onFileClick = { filePath ->
                    navController.navigate(Screen.Files.route) {
                        popUpTo(Screen.Files.route) { inclusive = true }
                    }
                }
            )
        }
    }
}
