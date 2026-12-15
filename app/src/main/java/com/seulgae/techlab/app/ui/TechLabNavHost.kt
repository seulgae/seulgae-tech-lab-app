package com.seulgae.techlab.app.ui

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.seulgae.techlab.app.post.ui.HomeScreen
import com.seulgae.techlab.app.post.ui.PostDetailScreen
import com.seulgae.techlab.app.post.ui.WriteScreen
import com.seulgae.techlab.app.search.ui.SearchScreen

/** 화면 경로 */
object Routes {
    const val HOME = "home"
    const val POST = "post/{slug}"
    const val WRITE = "write"
    const val EDIT = "write/{slug}"
    const val SEARCH = "search"

    fun post(slug: String) = "post/${Uri.encode(slug)}"

    fun edit(slug: String) = "write/${Uri.encode(slug)}"
}

/**
 * 홈·글 상세·글쓰기·검색을 잇는 내비게이션.
 *
 * @author 길태형
 * @version 1.0, 로컬 글 화면
 */
@Composable
fun TechLabNavHost(navController: NavHostController = rememberNavController()) {
    val slugArg = listOf(navArgument("slug") { type = NavType.StringType })
    NavHost(navController, startDestination = Routes.HOME) {
        composable(Routes.HOME) {
            HomeScreen(
                onOpenPost = { navController.navigate(Routes.post(it)) },
                onWrite = { navController.navigate(Routes.WRITE) },
                onSearch = { navController.navigate(Routes.SEARCH) },
            )
        }
        composable(Routes.POST, arguments = slugArg) { entry ->
            val slug = entry.arguments?.getString("slug").orEmpty()
            PostDetailScreen(
                slug,
                onBack = { navController.popBackStack() },
                onEdit = { navController.navigate(Routes.edit(it)) },
                onOpenPost = { navController.navigate(Routes.post(it)) },
            )
        }
        composable(Routes.WRITE) {
            WriteScreen(null, onBack = { navController.popBackStack() }, onSaved = { slug ->
                /* 새 글을 저장하면 글쓰기 화면 대신 상세로 */
                navController.navigate(Routes.post(slug)) { popUpTo(Routes.WRITE) { inclusive = true } }
            })
        }
        composable(Routes.EDIT, arguments = slugArg) { entry ->
            val slug = entry.arguments?.getString("slug").orEmpty()
            WriteScreen(slug, onBack = { navController.popBackStack() }, onSaved = { navController.popBackStack() })
        }
        composable(Routes.SEARCH) {
            SearchScreen(onBack = { navController.popBackStack() }, onOpenPost = { navController.navigate(Routes.post(it)) })
        }
    }
}
