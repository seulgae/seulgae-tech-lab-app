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
import com.seulgae.techlab.app.study.data.SolveMode
import com.seulgae.techlab.app.study.ui.QuestionGeneratorScreen
import com.seulgae.techlab.app.study.ui.SolveScreen
import com.seulgae.techlab.app.study.ui.StudyHomeScreen
import com.seulgae.techlab.app.study.ui.StudySetScreen
import com.seulgae.techlab.app.study.ui.WrongNoteScreen
import com.seulgae.techlab.app.sync.ui.SettingsScreen

/** 화면 경로 */
object Routes {
    const val HOME = "home"
    const val POST = "post/{slug}"
    const val WRITE = "write"
    const val EDIT = "write/{slug}"
    const val SEARCH = "search"
    const val STUDY = "study"
    const val SOLVE = "study/solve?mode={mode}&post={post}&category={category}"
    const val STUDY_SET = "study/set/{slug}"
    const val WRONG = "study/wrong"
    const val GENERATE = "study/generate/{slug}"
    const val SETTINGS = "settings"

    fun post(slug: String) = "post/${Uri.encode(slug)}"

    fun edit(slug: String) = "write/${Uri.encode(slug)}"

    fun solve(mode: SolveMode, postUid: String?, categoryUid: String?) =
        "study/solve?mode=${mode.code}" + (postUid?.let { "&post=${Uri.encode(it)}" } ?: "") + (categoryUid?.let { "&category=${Uri.encode(it)}" } ?: "")

    fun studySet(slug: String) = "study/set/${Uri.encode(slug)}"

    fun generate(slug: String) = "study/generate/${Uri.encode(slug)}"
}

/**
 * 홈·글 상세·글쓰기·검색·학습실(홈·풀이·문제집·오답 노트·문제 만들기)·설정을 잇는 내비게이션.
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
                onStudy = { navController.navigate(Routes.STUDY) },
                onSettings = { navController.navigate(Routes.SETTINGS) },
            )
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(onBack = { navController.popBackStack() })
        }
        composable(Routes.POST, arguments = slugArg) { entry ->
            val slug = entry.arguments?.getString("slug").orEmpty()
            PostDetailScreen(
                slug,
                onBack = { navController.popBackStack() },
                onEdit = { navController.navigate(Routes.edit(it)) },
                onOpenPost = { navController.navigate(Routes.post(it)) },
                onGenerate = { navController.navigate(Routes.generate(it)) },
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
        composable(Routes.STUDY) {
            StudyHomeScreen(
                onBack = { navController.popBackStack() },
                onSolve = { mode, post, category -> navController.navigate(Routes.solve(mode, post, category)) },
                onOpenSet = { navController.navigate(Routes.studySet(it)) },
                onWrongNote = { navController.navigate(Routes.WRONG) },
            )
        }
        composable(
            Routes.SOLVE,
            arguments = listOf("mode", "post", "category").map { name ->
                navArgument(name) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            },
        ) { entry ->
            val args = entry.arguments
            SolveScreen(
                mode = SolveMode.fromCode(args?.getString("mode")),
                postUid = args?.getString("post"),
                categoryUid = args?.getString("category"),
                onLeave = { navController.popBackStack() },
                onOpenPost = { navController.navigate(Routes.post(it)) },
            )
        }
        composable(Routes.STUDY_SET, arguments = slugArg) { entry ->
            StudySetScreen(
                slug = entry.arguments?.getString("slug").orEmpty(),
                onBack = { navController.popBackStack() },
                onOpenPost = { navController.navigate(Routes.post(it)) },
                onSolve = { navController.navigate(Routes.solve(SolveMode.POST, it, null)) },
                onGenerate = { navController.navigate(Routes.generate(it)) },
            )
        }
        composable(Routes.WRONG) {
            WrongNoteScreen(
                onBack = { navController.popBackStack() },
                onOpenSet = { navController.navigate(Routes.studySet(it)) },
                onSolveWrong = { navController.navigate(Routes.solve(SolveMode.WRONG, null, null)) },
            )
        }
        composable(Routes.GENERATE, arguments = slugArg) { entry ->
            QuestionGeneratorScreen(
                slug = entry.arguments?.getString("slug").orEmpty(),
                onBack = { navController.popBackStack() },
                onOpenSet = { navController.navigate(Routes.studySet(it)) { popUpTo(Routes.GENERATE) { inclusive = true } } },
            )
        }
        composable(Routes.SEARCH) {
            SearchScreen(onBack = { navController.popBackStack() }, onOpenPost = { navController.navigate(Routes.post(it)) })
        }
    }
}
