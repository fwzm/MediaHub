package com.mediahub.app.navigation

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mediahub.app.R
import com.mediahub.core.common.NavArgCodec
import com.mediahub.feature.detail.DetailRoute
import com.mediahub.feature.home.ContinueWatchingRoute
import com.mediahub.feature.home.HomeRoute
import com.mediahub.feature.library.FileBrowserRoute
import com.mediahub.feature.library.LibraryRoute
import com.mediahub.feature.library.favorites.FavoritesRoute
import com.mediahub.feature.player.PlayerRoute
import com.mediahub.feature.search.SearchRoute
import com.mediahub.feature.server.AddServerRoute
import com.mediahub.feature.server.ServerEditorRoute
import com.mediahub.feature.settings.SettingsRoute

/** 应用导航图（Phase 0 路由）。 */
@Composable
fun MediaHubNavHost() {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = Routes.HOME,
        // 主界面切换流畅度（条目 43）：轻量淡入 + 微位移，返回方向相反。
        enterTransition = {
            fadeIn(animationSpec = tween(220)) +
                slideInHorizontally(animationSpec = tween(220)) { it / 12 }
        },
        exitTransition = { fadeOut(animationSpec = tween(160)) },
        popEnterTransition = { fadeIn(animationSpec = tween(220)) },
        popExitTransition = {
            fadeOut(animationSpec = tween(160)) +
                slideOutHorizontally(animationSpec = tween(220)) { it / 12 }
        },
    ) {

        composable(Routes.HOME) {
            // 首页返回键：首次提示、2s 内再按一次退出（避免用户以为一次返回无响应）。
            val context = LocalContext.current
            val activity = remember(context) { context.findActivity() }
            val doubleBackExit = remember { DoubleBackExitController() }
            BackHandler {
                if (doubleBackExit.onBack()) {
                    activity?.finish()
                } else {
                    Toast.makeText(
                        context,
                        R.string.home_press_back_again_to_exit,
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
            val homeEntry = navController.currentBackStackEntry
            // re-login 成功后 Home 状态立即刷新：观察导航返回的 auth_changed_server_id（评审 FINAL PATCH 3）
            var forceRestoreId by remember { mutableStateOf<String?>(null) }
            LaunchedEffect(homeEntry) {
                homeEntry?.savedStateHandle?.getStateFlow<String?>("auth_changed_server_id", null)?.collect { id ->
                    if (id != null) {
                        forceRestoreId = id
                        homeEntry.savedStateHandle["auth_changed_server_id"] = null
                    }
                }
            }
            HomeRoute(
                onForceRestore = { forceRestoreId = null }, // 消费完成清空，避免重复 forceRestore
                onOpenServer = { server ->
                    navController.navigate("library/${server.id}/root?name=${Uri.encode(server.name)}")
                },
                onRelogin = { server ->
                    // Existing Server Re-login：复用原 serverId，进入添加页（reauthorizeId 模式）
                    navController.navigate(
                        "server/add?reauthorizeId=${Uri.encode(server.id)}"
                    )
                },
                onEditServer = { server ->
                    navController.navigate("server/edit/" + Uri.encode(server.id))
                },
                onAddServer = { navController.navigate(Routes.ADD_SERVER) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                onOpenSearch = { openSearch(navController) },
                onOpenItem = { progress ->
                    navController.navigate(
                        "detail/${progress.serverId}/${NavArgCodec.encode(progress.itemId)}" +
                            "?title=${Uri.encode(progress.itemTitle ?: "")}"
                    )
                },
                onOpenAllContinueWatching = { serverId, label ->
                    navController.navigate(
                        "continue?serverId=${Uri.encode(serverId)}&label=${Uri.encode(label)}"
                    )
                },
                forceRestoreId = forceRestoreId,
            )
        }

        composable(
            route = "continue?serverId={serverId}&label={label}",
            arguments = listOf(
                navArgument("serverId") { type = NavType.StringType; defaultValue = "" },
                navArgument("label") { type = NavType.StringType; defaultValue = "" },
            ),
        ) {
            ContinueWatchingRoute(
                onBack = { navController.popBackStack() },
                onOpenItem = { progress ->
                    navController.navigate(
                        "detail/${progress.serverId}/${NavArgCodec.encode(progress.itemId)}" +
                            "?title=${Uri.encode(progress.itemTitle ?: "")}"
                    )
                },
            )
        }

        composable(
            route = "server/add?reauthorizeId={reauthorizeId}",
            arguments = listOf(
                navArgument("reauthorizeId") {
                    type = NavType.StringType
                    defaultValue = ""
                },
            ),
        ) {
            AddServerRoute(
                onDone = { saved ->
                    // re-login 成功：通知 Home 强制刷新该服务器认证状态（评审 FINAL PATCH 3）
                    navController.previousBackStackEntry?.savedStateHandle
                        ?.set("auth_changed_server_id", saved.id)
                    navController.popBackStack()
                },
                onBack = { navController.popBackStack() },
            )
        }

        composable(Routes.ADD_SERVER) {
            AddServerRoute(
                onDone = { navController.popBackStack() },
                onBack = { navController.popBackStack() },
            )
        }

        composable(
            route = "server/edit/{serverId}",
            arguments = listOf(
                navArgument("serverId") { type = NavType.StringType },
            ),
        ) {
            ServerEditorRoute(
                onBack = { navController.popBackStack() },
                onRelogin = { server ->
                    navController.navigate("server/add?reauthorizeId=" + Uri.encode(server.id))
                },
                onDeleted = { navController.popBackStack() },
            )
        }

        composable(Routes.SETTINGS) {
            SettingsRoute(
                onBack = { navController.popBackStack() },
                onOpenBackup = { navController.navigate(Routes.BACKUP) },
                onOpenStats = { navController.navigate(Routes.STATS) },
                onOpenTraktCalendar = { navController.navigate(Routes.TRAKT_CALENDAR) },
            )
        }

        composable(Routes.STATS) {
            com.mediahub.feature.stats.StatsRoute(onBack = { navController.popBackStack() })
        }

        composable(Routes.TRAKT_CALENDAR) {
            com.mediahub.feature.stats.TraktCalendarRoute(
                onBack = { navController.popBackStack() },
            )
        }

        composable(Routes.BACKUP) {
            com.mediahub.feature.settings.backup.BackupRoute(onBack = { navController.popBackStack() })
        }

        composable(Routes.SEARCH) { entry ->
            val focusRequestToken by entry.savedStateHandle
                .getStateFlow(SEARCH_FOCUS_REQUEST_KEY, 0)
                .collectAsStateWithLifecycle()
            SearchRoute(
                onBack = { navController.popBackStack() },
                focusRequestToken = focusRequestToken,
                onOpenItem = { item ->
                    // 搜索命中统一进 DetailRoute：Movie/Episode → 详情播放；
                    // Series → Series Detail（季 chips + EpisodeRow，1B-3.1 页面的正式入口）
                    navController.navigate(
                        "detail/${item.serverId}/${NavArgCodec.encode(item.id)}?title=${Uri.encode(item.title)}"
                    )
                },
            )
        }

        composable(
            route = Routes.FAVORITES,
            arguments = listOf(
                navArgument("serverId") { type = NavType.StringType },
            ),
        ) { entry ->
            val favServerId = entry.arguments?.getString("serverId").orEmpty()
            FavoritesRoute(
                onBack = { navController.popBackStack() },
                onOpenItem = { item ->
                    navController.navigate(
                        "detail/" + favServerId + "/" + NavArgCodec.encode(item.id) +
                            "?title=" + Uri.encode(item.title)
                    )
                },
            )
        }

        composable(
            route = "library/{serverId}/{libraryId}?name={name}",
            arguments = listOf(
                navArgument("serverId") { type = NavType.StringType },
                navArgument("libraryId") { type = NavType.StringType },
                navArgument("name") { type = NavType.StringType; defaultValue = "" },
            ),
        ) { entry ->
            val serverId = entry.arguments?.getString("serverId").orEmpty()
            val reauthorized by entry.savedStateHandle.getStateFlow<String?>("auth_changed_server_id", null)
                .collectAsStateWithLifecycle()
            LibraryRoute(
                serverId = serverId,
                libraryId = entry.arguments?.getString("libraryId").orEmpty(),
                name = entry.arguments?.getString("name").orEmpty(),
                onBack = { navController.popBackStack() },
                onOpenLibrary = { library ->
                    // 进入具体媒体库：library/{serverId}/{library.id}
                    navController.navigate(
                        "library/$serverId/${Uri.encode(library.id)}?name=${Uri.encode(library.name)}"
                    )
                },
                onOpenItem = { item ->
                    navController.navigate(
                        "detail/$serverId/${NavArgCodec.encode(item.id)}?title=${Uri.encode(item.title)}"
                    )
                },
                onOpenFavorites = { navController.navigate("favorites/$serverId") },
                onReauthorizeDirectory = {
                    navController.navigate("server/add?reauthorizeId=${Uri.encode(serverId)}")
                },
                onOpenFileBrowser = {
                    val libraryId = entry.arguments?.getString("libraryId").orEmpty()
                    val name = entry.arguments?.getString("name").orEmpty()
                    navController.navigate(
                        "filebrowser/$serverId/${Uri.encode(libraryId)}?name=${Uri.encode(name)}"
                    )
                },
                reauthorizedSource = reauthorized,
                onReauthorizationConsumed = { entry.savedStateHandle["auth_changed_server_id"] = null },
            )
        }

        // 文件浏览器（条目 108/110）：独立页面骨架，复用同一目录数据源。
        composable(
            route = "filebrowser/{serverId}/{libraryId}?name={name}",
            arguments = listOf(
                navArgument("serverId") { type = NavType.StringType },
                navArgument("libraryId") { type = NavType.StringType },
                navArgument("name") { type = NavType.StringType; defaultValue = "" },
            ),
        ) { entry ->
            val serverId = entry.arguments?.getString("serverId").orEmpty()
            FileBrowserRoute(
                title = entry.arguments?.getString("name").orEmpty(),
                onBack = { navController.popBackStack() },
                onOpenItem = { item ->
                    navController.navigate(
                        "detail/$serverId/${NavArgCodec.encode(item.id)}?title=${Uri.encode(item.title)}"
                    )
                },
            )
        }

        composable(
            route = "detail/{serverId}/{itemId}?title={title}",
            arguments = listOf(
                navArgument("serverId") { type = NavType.StringType },
                navArgument("itemId") { type = NavType.StringType },
                navArgument("title") { type = NavType.StringType; defaultValue = "" },
            ),
        ) { entry ->
            DetailRoute(
                title = entry.arguments?.getString("title").orEmpty(),
                onBack = { navController.popBackStack() },
                onPlay = { serverId, itemId, snapshot ->
                    navController.navigate(
                        "player/" + serverId + "/" + NavArgCodec.encode(itemId) +
                            "?title=" + Uri.encode(snapshot.title) +
                            "&type=" + Uri.encode(snapshot.type?.name.orEmpty()) +
                            "&runtime=" + (snapshot.runtimeMs?.toString().orEmpty()) +
                            "&poster=" + Uri.encode(snapshot.posterUrl.orEmpty()) +
                            "&container=" + Uri.encode(snapshot.container.orEmpty()) +
                            "&version=" + Uri.encode(snapshot.versionId.orEmpty())
                    )
                },
                onOpenItem = { item ->
                    val srvId = entry.arguments?.getString("serverId").orEmpty()
                    navController.navigate(
                        "detail/" + srvId + "/" + NavArgCodec.encode(item.id) + "?title=" + Uri.encode(item.title)
                    )
                },
                onSwitchSource = { targetServerId, targetItemId, targetTitle ->
                    // 1F C2 route replacement（ADR-038）：替换当前 Detail back-stack entry，
                    // Back 不回 Detail A；serverId/itemId 始终是唯一 source of truth。
                    val currentDestId = navController.currentDestination?.id
                    navController.navigate(
                        "detail/" + targetServerId + "/" + NavArgCodec.encode(targetItemId) +
                            "?title=" + Uri.encode(targetTitle)
                    ) {
                        currentDestId?.let { popUpTo(it) { inclusive = true } }
                    }
                },
                // 条目 129/133：手动匹配独立页面（不触碰 DetailViewModel 与播放链路）。
                onOpenManualMatch = { matchServerId, matchItemId ->
                    navController.navigate(
                        "match/" + matchServerId + "/" + NavArgCodec.encode(matchItemId) +
                            "?title=" + Uri.encode(entry.arguments?.getString("title").orEmpty())
                    )
                },
            )
        }

        // 手动匹配（条目 129/133）：选中候选项后替换当前详情为匹配到的条目。
        composable(
            route = "match/{serverId}/{itemId}?title={title}",
            arguments = listOf(
                navArgument("serverId") { type = NavType.StringType },
                navArgument("itemId") { type = NavType.StringType },
                navArgument("title") { type = NavType.StringType; defaultValue = "" },
            ),
        ) { entry ->
            com.mediahub.feature.detail.match.ManualMatchRoute(
                title = entry.arguments?.getString("title").orEmpty(),
                onBack = { navController.popBackStack() },
                onMatched = { matched ->
                    // 先退出匹配页，再把原详情替换为匹配到的条目，避免 back stack 里留两条详情。
                    navController.popBackStack()
                    val detailDestinationId = navController.currentBackStackEntry?.destination?.id
                    navController.navigate(
                        "detail/" + matched.serverId + "/" + NavArgCodec.encode(matched.id) +
                            "?title=" + Uri.encode(matched.title)
                    ) {
                        detailDestinationId?.let { popUpTo(it) { inclusive = true } }
                    }
                },
            )
        }

        composable(
            route = "player/{serverId}/{itemId}?title={title}&type={type}&runtime={runtime}&poster={poster}&container={container}&version={version}",
            arguments = listOf(
                navArgument("serverId") { type = NavType.StringType },
                navArgument("itemId") { type = NavType.StringType },
                navArgument("title") { type = NavType.StringType; defaultValue = "" },
                navArgument("type") { type = NavType.StringType; defaultValue = "" },
                navArgument("runtime") { type = NavType.StringType; defaultValue = "" },
                navArgument("poster") { type = NavType.StringType; defaultValue = "" },
                navArgument("container") { type = NavType.StringType; defaultValue = "" },
                navArgument("version") { type = NavType.StringType; defaultValue = "" },
            ),
        ) {
            PlayerRoute(onBack = { navController.popBackStack() })
        }
    }
}

/** 从 Compose 的 Context 向上找到宿主 Activity（首页返回退出需要）。 */
private fun Context.findActivity(): Activity? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

/** 再次选中搜索入口时递增：搜索页据此重新聚焦输入框并弹出键盘（条目 35/99）。 */
private const val SEARCH_FOCUS_REQUEST_KEY = "search_focus_request_token"

private fun openSearch(navController: NavHostController) {
    val current = navController.currentBackStackEntry
    if (navController.currentDestination?.route == Routes.SEARCH && current != null) {
        val next = (current.savedStateHandle.get<Int>(SEARCH_FOCUS_REQUEST_KEY) ?: 0) + 1
        current.savedStateHandle[SEARCH_FOCUS_REQUEST_KEY] = next
    } else {
        navController.navigate(Routes.SEARCH) { launchSingleTop = true }
    }
}

private object Routes {
    const val HOME = "home"
    const val ADD_SERVER = "server/add"
    const val SETTINGS = "settings"
    const val STATS = "stats"
    const val TRAKT_CALENDAR = "trakt_calendar"
    const val BACKUP = "backup"
    const val SEARCH = "search"
    const val FAVORITES = "favorites/{serverId}"
}
