package com.notestudio.app.navigation

import android.content.Context
import android.content.Intent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.Crossfade
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.notestudio.app.NoteStudioApp
import com.notestudio.app.R
import com.notestudio.app.ads.AdBanner
import com.notestudio.app.data.prefs.OnboardingPrefs
import com.notestudio.app.domain.Note
import com.notestudio.app.domain.NoteType
import com.notestudio.app.domain.Plan
import com.notestudio.app.ui.calendar.CalendarScreen
import com.notestudio.app.ui.checklist.ChecklistScreen
import com.notestudio.app.ui.checklist.ChecklistViewModel
import com.notestudio.app.ui.components.NoteActions
import com.notestudio.app.ui.editor.EditorScreen
import com.notestudio.app.ui.editor.TextNoteViewModel
import com.notestudio.app.ui.editor.Tool
import com.notestudio.app.ui.security.LockGate
import com.notestudio.app.ui.security.PrivateContent
import com.notestudio.app.ui.security.rememberPinGuard
import com.notestudio.app.ui.settings.SettingsScreen
import com.notestudio.app.ui.folders.FoldersScreen
import com.notestudio.app.ui.home.HomeScreen
import com.notestudio.app.ui.notes.NoteListScreen
import com.notestudio.app.ui.notes.TrashScreen
import com.notestudio.app.ui.onboarding.OnboardingScreen
import com.notestudio.app.ui.onboarding.SplashScreen
import com.notestudio.app.ui.premium.PremiumScreen
import com.notestudio.app.ui.search.SearchScreen
import com.notestudio.app.ui.theme.LocalAppColors
import com.notestudio.app.ui.theme.LocalAppearance
import com.notestudio.app.ui.theme.mdp
import com.notestudio.app.ui.theme.msp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

private enum class Tab(val route: String, val label: String, @param:DrawableRes val icon: Int) {
    NOTES("notes", "Notes", R.drawable.ic_nav_notes),
    FOLDERS("folders", "Folders", R.drawable.ic_nav_folders),
    CALENDAR("calendar", "Calendar", R.drawable.ic_nav_calendar),
    SETTINGS("settings", "Settings", R.drawable.ic_nav_settings),
}

private enum class Stage { SPLASH, ONBOARDING, MAIN }

private const val SPLASH_MILLIS = 1200L
private const val EDITOR = "editor"
private const val CHECKLIST = "checklist"
private const val LIST = "list"
private const val TRASH = "trash"
private const val SEARCH = "search"
private const val FOLDER = "folder"
private const val PREMIUM = "premium"

// Never the editor, checklists or anywhere a private note is opened.
private val AD_ROUTES = setOf(Tab.FOLDERS.route, Tab.CALENDAR.route)

private fun optional(name: String) = navArgument(name) {
    type = NavType.StringType
    nullable = true
}

private val dateArgument = optional("date")
private val toolArgument = optional("tool")

/**
 * Splash and onboarding sit outside the NavHost: they are not places to go back to, and switching the
 * start destination of a live graph sent the user back to onboarding.
 */
@Composable
fun AppNav(openNoteId: String? = null, newType: String? = null) {
    val context = LocalContext.current
    val prefs = remember { OnboardingPrefs(context.applicationContext) }
    // Null until DataStore answers, so a returning user never sees onboarding flash by.
    val onboardingDone by prefs.isDone.collectAsStateWithLifecycle(initialValue = null)
    // Saveable, so rotating the phone does not replay the splash.
    var splashing by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        if (splashing) delay(SPLASH_MILLIS)
        splashing = false
    }
    val activity = LocalActivity.current
    val appLock = (context.applicationContext as NoteStudioApp).appLock
    val lock by appLock.settings.collectAsStateWithLifecycle()
    val secure = lock?.appLock == true || appLock.privateScreens > 0
    DisposableEffect(secure) {
        if (secure) activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
    val stage = when {
        // The lock setting must be known before any note can be drawn.
        splashing || onboardingDone == null || lock == null -> Stage.SPLASH
        onboardingDone == true -> Stage.MAIN
        else -> Stage.ONBOARDING
    }
    val scope = rememberCoroutineScope()

    Crossfade(stage, label = "stage") {
        when (it) {
            Stage.SPLASH -> SplashScreen()
            Stage.ONBOARDING -> OnboardingScreen(
                onGetStarted = { scope.launch { prefs.markDone() } },
                onPrivacyPolicy = {
                    Toast.makeText(context, "Privacy policy is not published yet", Toast.LENGTH_SHORT).show()
                },
            )
            Stage.MAIN -> {
                MainScreen(openNoteId, newType)
                // Drawn over the app, not instead of it, so unlocking returns to the same place.
                LockGate(lock?.appLock == true, onCancel = { activity?.moveTaskToBack(true) })
            }
        }
    }
}

@Composable
private fun MainScreen(openNoteId: String?, newType: String?) {
    val context = LocalContext.current
    val app = context.applicationContext as NoteStudioApp
    val repository = app.repository
    val notes by repository.notes.collectAsStateWithLifecycle(initialValue = null)
    val trash by repository.trash.collectAsStateWithLifecycle(initialValue = emptyList())
    val folders by repository.folders.collectAsStateWithLifecycle(initialValue = emptyList())
    val tags by repository.tags.collectAsStateWithLifecycle(initialValue = emptyList())

    val navController = rememberNavController()
    val entry by navController.currentBackStackEntryAsState()
    val route = entry?.destination?.route

    fun openTab(tab: Tab) {
        navController.navigate(tab.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    // The id travels in the route, so a restored editor reopens the same note.
    fun edit(id: String, date: Long? = null, tool: Tool? = null) {
        val query = listOfNotNull(date?.let { "date=$it" }, tool?.let { "tool=${it.name}" }).joinToString("&")
        navController.navigate("$EDITOR/$id" + if (query.isEmpty()) "" else "?$query")
    }
    fun newNote(date: Long? = null) = edit(UUID.randomUUID().toString(), date)
    fun editChecklist(id: String, date: Long? = null) =
        navController.navigate("$CHECKLIST/$id" + date?.let { "?date=$it" }.orEmpty())
    fun newChecklist(date: Long? = null) = editChecklist(UUID.randomUUID().toString(), date)

    val actions = NoteActions(
        open = { if (it.type == NoteType.CHECKLIST) editChecklist(it.id) else edit(it.id) },
        togglePin = { note -> app.scope.launch { repository.setPinned(note.id, !note.isPinned) } },
        share = { note -> app.scope.launch { share(context, repository.shareText(note)) } },
        delete = { note: Note ->
            app.scope.launch { repository.delete(note.id) }
            Toast.makeText(context, "Moved to Recently deleted", Toast.LENGTH_SHORT).show()
        },
    )

    val guard = rememberPinGuard()
    val plan by app.billing.plan.collectAsStateWithLifecycle()

    // A tapped reminder or widget. Saveable, so coming back to this screen does not open the note again.
    var opened by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (opened) return@LaunchedEffect
        opened = true
        when (newType) {
            NoteType.TEXT.name -> newNote()
            NoteType.CHECKLIST.name -> newChecklist()
        }
        openNoteId?.let { id -> repository.find(id)?.takeIf { it.deletedAt == null }?.let(actions.open) }
    }

    Scaffold(
        containerColor = LocalAppColors.current.background,
        bottomBar = {
            if (Tab.entries.any { it.route == route }) {
                Column(Modifier.background(LocalAppColors.current.background)) {
                    if (route in AD_ROUTES && plan?.let { !it.isPremium } == true) AdBanner()
                    BottomBar(route.orEmpty(), ::openTab)
                }
            }
        },
    ) { insets ->
        NavHost(navController, startDestination = Tab.NOTES.route, modifier = Modifier.fillMaxSize()) {
            composable(Tab.NOTES.route) {
                HomeScreen(
                    insets = insets,
                    notes = notes,
                    actions = actions,
                    onNewNote = { newNote() },
                    onNewChecklist = { newChecklist() },
                    onNewWith = { edit(UUID.randomUUID().toString(), tool = it) },
                    onSeeAll = { pinnedOnly -> navController.navigate("$LIST/$pinnedOnly") },
                    onSettings = { openTab(Tab.SETTINGS) },
                    onSearch = { navController.navigate(SEARCH) },
                    onPremium = { navController.navigate(PREMIUM) },
                )
            }
            composable("$EDITOR/{id}?date={date}&tool={tool}", arguments = listOf(dateArgument, toolArgument)) { entry ->
                val id = entry.arguments?.getString("id") ?: return@composable
                val date = entry.arguments?.getString("date")?.toLongOrNull()
                val tool = Tool.entries.firstOrNull { it.name == entry.arguments?.getString("tool") }
                val editor = viewModel { TextNoteViewModel(id, repository, app.scope, date, tool) }
                EditorScreen(viewModel = editor, onShare = { share(context, it) }, onClose = { navController.popBackStack() })
                PrivateContent(editor.isLocked, onCancel = { navController.popBackStack() })
            }
            composable("$CHECKLIST/{id}?date={date}", arguments = listOf(dateArgument)) { entry ->
                val id = entry.arguments?.getString("id") ?: return@composable
                val date = entry.arguments?.getString("date")?.toLongOrNull()
                val checklist = viewModel { ChecklistViewModel(id, repository, app.scope, date) }
                ChecklistScreen(
                    viewModel = checklist,
                    onShare = { share(context, it) },
                    // The other list takes this one's place, so Back still leaves checklists.
                    onOpenList = { other ->
                        navController.navigate("$CHECKLIST/$other") {
                            popUpTo("$CHECKLIST/{id}?date={date}") { inclusive = true }
                        }
                    },
                    onClose = { navController.popBackStack() },
                )
                PrivateContent(checklist.isLocked, onCancel = { navController.popBackStack() })
            }
            composable("$LIST/{pinned}") { entry ->
                val pinnedOnly = entry.arguments?.getString("pinned").toBoolean()
                NoteListScreen(
                    title = if (pinnedOnly) "Pinned notes" else "All notes",
                    notes = notes.orEmpty().filter { !pinnedOnly || it.isPinned },
                    actions = actions,
                    onBack = { navController.popBackStack() },
                    onTrash = { navController.navigate(TRASH) },
                )
            }
            composable(PREMIUM) { PremiumScreen(onBack = { navController.popBackStack() }) }
            composable(TRASH) {
                TrashScreen(
                    notes = trash,
                    retentionDays = LocalAppearance.current.retentionDays,
                    onRestore = { note -> app.scope.launch { repository.restore(note.id) } },
                    onPurge = { note -> app.scope.launch { repository.purge(note.id) } },
                    onEmpty = { app.scope.launch { repository.emptyTrash() } },
                    onBack = { navController.popBackStack() },
                )
            }
            composable(SEARCH) {
                SearchScreen(notes.orEmpty(), folders, tags, actions, onBack = { navController.popBackStack() })
            }
            composable(Tab.FOLDERS.route) {
                FoldersScreen(
                    insets = insets,
                    folders = folders,
                    notes = notes.orEmpty(),
                    onOpen = { navController.navigate("$FOLDER/${it.id}") },
                    onSave = { app.scope.launch { repository.saveFolder(it) } },
                    onDelete = { id, moveTo -> app.scope.launch { repository.deleteFolder(id, moveTo) } },
                    onPrivacy = { folder ->
                        fun apply() {
                            app.scope.launch { repository.setFolderLocked(folder.id, !folder.isLocked) }
                        }
                        when {
                            app.appLock.settings.value?.hasPin != true ->
                                Toast.makeText(context, "Set a PIN in Settings first", Toast.LENGTH_SHORT).show()
                            folder.isLocked -> guard(::apply)
                            else -> apply()
                        }
                    },
                )
            }
            composable("$FOLDER/{id}") { entry ->
                val id = entry.arguments?.getString("id") ?: return@composable
                NoteListScreen(
                    title = folders.firstOrNull { it.id == id }?.name.orEmpty(),
                    notes = notes.orEmpty().filter { it.folderId == id },
                    actions = actions,
                    onBack = { navController.popBackStack() },
                )
                PrivateContent(folders.any { it.id == id && it.isLocked }, onCancel = { navController.popBackStack() })
            }
            composable(Tab.CALENDAR.route) {
                CalendarScreen(
                    insets = insets,
                    notes = notes.orEmpty(),
                    actions = actions,
                    onNewNote = { newNote(it) },
                    onNewChecklist = { newChecklist(it) },
                )
            }
            composable(Tab.SETTINGS.route) {
                SettingsScreen(
                    insets,
                    onTrash = { navController.navigate(TRASH) },
                    onPremium = { navController.navigate(PREMIUM) },
                )
            }
        }
    }
}

@Composable
private fun BottomBar(route: String, onSelect: (Tab) -> Unit) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(40.mdp)
    Row(
        Modifier
            .background(colors.background)
            .navigationBarsPadding()
            .padding(start = 14.mdp, end = 14.mdp, bottom = 12.mdp)
            .fillMaxWidth()
            .height(116.mdp)
            .clip(shape)
            .background(colors.card)
            .border(1.mdp, colors.cardBorder, shape)
            .padding(11.mdp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Tab.entries.forEach { tab ->
            val selected = tab.route == route
            val tint = if (selected) colors.accent else colors.muted
            Column(
                Modifier
                    .size(width = 179.mdp, height = 94.mdp)
                    .clip(RoundedCornerShape(34.mdp))
                    .background(if (selected) colors.navSelected else colors.card)
                    .selectable(selected = selected, role = Role.Tab) { onSelect(tab) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(painterResource(tab.icon), contentDescription = null, Modifier.size(48.mdp), tint = tint)
                Text(tab.label, color = tint, fontSize = 23.msp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

private fun share(context: Context, text: String) {
    if (text.isBlank()) return
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, null))
}
