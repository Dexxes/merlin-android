package dev.merlin.android

import dev.merlin.android.tts.TtsController
import android.Manifest
import android.content.Intent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import dev.merlin.android.data.ReminderService
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import dev.merlin.android.ui.theme.LocalSystemBarColors
import dev.merlin.android.ui.theme.SystemBarColors
import dev.merlin.android.ui.theme.SystemBarsFrame
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import dev.merlin.android.ui.screens.MerlinSplash
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.SideEffect
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.AnimatedVisibility
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import dagger.hilt.android.AndroidEntryPoint
import dev.merlin.android.data.FirstRunStore
import dev.merlin.android.data.PreferencesStore
import dev.merlin.android.models.ReaderTheme
import dev.merlin.android.nav.AppNavigator
import dev.merlin.android.network.CredentialsStore
import dev.merlin.android.share.FileShareService
import dev.merlin.android.ui.components.FileShareHost
import dev.merlin.android.ui.firstrun.FirstArticleScreen
import dev.merlin.android.ui.firstrun.SetupScreen
import dev.merlin.android.ui.reader.ArticleReaderScreen
import dev.merlin.android.ui.screens.ArticleListScreen
import dev.merlin.android.ui.screens.OnboardingScreen
import dev.merlin.android.ui.screens.RemindersScreen
import dev.merlin.android.ui.screens.SettingsScreen
import dev.merlin.android.ui.screens.StatisticsScreen
import dev.merlin.android.ui.screens.SiteCredentialsScreen
import dev.merlin.android.ui.theme.MerlinTheme
import dev.merlin.android.update.AppUpdater
import dev.merlin.android.update.UpdateDialog
import dev.merlin.android.viewmodel.ArticlesViewModel
import javax.inject.Inject

/**
 * Äquivalent zum App-Einstieg aus `MerlinApp.swift`/`ArticleListView.swift`.
 * Zeigt den [OnboardingScreen], solange [CredentialsStore.isConfigured] `false`
 * ist, danach einmalig [SetupScreen] und [FirstArticleScreen] (siehe [FirstRunStore]), dann ein kleines `NavHost` mit den Routen `list`/`reader/{articleId}`/
 * `reminders` als Äquivalent zu iOS' `NavigationStack` zwischen `ArticleListView`,
 * `ArticleReaderView` und der per Sheet geöffneten `RemindersView`.
 *
 * `launchMode="singleTop"` (siehe AndroidManifest.xml) sorgt dafür, dass ein
 * Reminder-Tap bei bereits laufender App [onNewIntent] statt einer zweiten
 * Instanz auslöst; [AppNavigator.articleIdToOpen] wird im `NavHost` per
 * `LaunchedEffect` konsumiert und navigiert direkt zum Reader.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var credentialsStore: CredentialsStore

    @Inject
    lateinit var appNavigator: AppNavigator

    @Inject
    lateinit var preferencesStore: PreferencesStore

    @Inject
    lateinit var firstRunStore: FirstRunStore

    @Inject
    lateinit var fileShareService: FileShareService

    @Inject
    lateinit var reminderService: ReminderService

    @Inject
    lateinit var ttsController: TtsController

    @Inject
    lateinit var appUpdater: AppUpdater

    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
    private var askedForNotifications = false

    override fun onCreate(savedInstanceState: Bundle?) {
        // Muss vor super.onCreate() laufen (siehe SplashScreen-API-Doku) – ersetzt das
        // Theme.Merlin.Starting-Fenster-Theme (AndroidManifest.xml) automatisch durch
        // Theme.Merlin, sobald der erste Compose-Frame gezeichnet ist.
        // Der System-Splash zeigt das verkleinerte Logo (siehe themes.xml/splash_icon.xml) und wird
        // ohne eigene Ausblend-Animation entfernt – direkt dahinter liegt der Compose-Splash
        // ([MerlinSplash]) mit identischem Hintergrund und Logo an gleicher Stelle.
        installSplashScreen().setOnExitAnimationListener { it.remove() }
        super.onCreate(savedInstanceState)
        // Ab targetSdk 35 Pflicht: Fenster randlos. Die Leisten selbst sind durchsichtig, die
        // Flächen darunter färbt und freihält SystemBarsFrame (siehe ui/theme/SystemBars.kt).
        // Icon-Hell/Dunkel stellt MerlinTheme bzw. der Reader passend zum Hintergrund ein.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
        )
        // Kein grauer Kontrast-Schleier über der 3-Tasten-Navigation: dort liegt schon unsere Farbe.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false
        handleIntent(intent)
        setContent {
            // Bisher fehlte diese Verbindung komplett: `MerlinTheme` fiel ohne Parameter immer
            // auf `isSystemInDarkTheme()` zurück, die "Erscheinungsbild"-Auswahl (AppearanceSheet)
            // wirkte sich nur auf die Lese-Ansicht aus, nicht auf Menüs/Artikelübersicht/Settings.
            val appTheme by preferencesStore.readerTheme.collectAsState(initial = ReaderTheme.AUTO)
            MerlinTheme(theme = appTheme) {
              val systemBarColors = remember { SystemBarColors() }
              CompositionLocalProvider(LocalSystemBarColors provides systemBarColors) {
              SystemBarsFrame(systemBarColors, MaterialTheme.colorScheme.background) {
                // Lade-/Fehlerdialog beim Teilen von Datei-Einträgen (siehe FileShareService).
                FileShareHost(fileShareService)
                UpdateDialog(appUpdater)
                // Direkt aus dem CredentialsStore abgeleitet: sobald die Zugangsdaten weg sind
                // (Logout/Cache leeren), erscheint das Onboarding – unabhängig davon, welcher
                // Screen gerade offen ist oder ob Netzwerkaufrufe noch laufen/fehlschlagen.
                val isConfigured by credentialsStore.isConfiguredFlow.collectAsState()
                // Offener Schritt der Ersteinrichtung; die Artikelliste erst, wenn sie durch ist.
                val firstRunStep by firstRunStore.step.collectAsState()
                val showsMain = isConfigured && firstRunStep == FirstRunStore.Step.DONE
                // Splash nur einmal pro App-Start (nicht erneut nach Rotation o. Ä.).
                var splashVisible by rememberSaveable { mutableStateOf(true) }
                var showOfflinePrompt by remember { mutableStateOf(false) }
                val splashGate = remember { SplashGate() }

                // Äquivalent zum Splash-`.task` in iOS' `MerlinApp.swift`: Splash mindestens kurz
                // zeigen, dann warten, bis der erste Ladevorgang fertig ist (bzw. Artikel da sind) –
                // zusätzlich auf die Server-Settings ("Server gewinnt", sonst blitzen lokale
                // Defaults auf). Dauert das zu lange, erscheint "Im Offlinemodus starten?".
                LaunchedEffect(Unit) {
                    if (!splashVisible) return@LaunchedEffect
                    val start = SystemClock.elapsedRealtime()
                    delay(SPLASH_MIN_MILLIS)
                    while (isConfigured && firstRunStep == FirstRunStore.Step.DONE && splashGate.isBusy()) {
                        if (!showOfflinePrompt && SystemClock.elapsedRealtime() - start >= OFFLINE_PROMPT_DELAY_MILLIS) {
                            showOfflinePrompt = true
                        }
                        delay(SPLASH_POLL_MILLIS)
                    }
                    splashVisible = false
                }

                // Abgemeldet → das ArticlesViewModel der alten "list"-Route nicht weiter referenzieren.
                LaunchedEffect(isConfigured) {
                    if (!isConfigured) {
                        splashGate.viewModel = null
                        // Abgemeldet: nichts vom alten Konto weiter vorlesen.
                        ttsController.stop()
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        if (showsMain) {
                            val navController = rememberNavController()

                            // Deep-Link aus Reminder-Notification (siehe AppNavigator/handleIntent):
                            // sobald ein articleId ankommt, direkt zum Reader navigieren und den
                            // Wert konsumieren, damit ein Konfigurationswechsel (z.B. Rotation)
                            // nicht erneut navigiert.
                            val pendingArticleId by appNavigator.articleIdToOpen.collectAsState()
                            LaunchedEffect(pendingArticleId) {
                                val id = pendingArticleId ?: return@LaunchedEffect
                                // Tipp auf die Vorlese-Benachrichtigung bei schon offenem Artikel.
                                val shownId = navController.currentBackStackEntry?.arguments?.getInt("articleId")
                                if (shownId != id) navController.navigate("reader/$id")
                                appNavigator.consume()
                            }

                            NavHost(navController = navController, startDestination = "list") {
                                composable("list") {
                                    val articlesViewModel: ArticlesViewModel = hiltViewModel()
                                    SideEffect { splashGate.viewModel = articlesViewModel }
                                    val settingsLoaded by articlesViewModel.settingsLoaded.collectAsState()
                                    if (settingsLoaded) {
                                        ArticleListScreen(
                                            viewModel = articlesViewModel,
                                            onArticleClick = { articleId -> navController.navigate("reader/$articleId") },
                                            onRemindersClick = { navController.navigate("reminders") },
                                            onSettingsClick = { navController.navigate("settings") },
                                        )
                                    } else {
                                        // Hält den ersten Render zurück, bis der Server-Settings-Fetch aus
                                        // `ArticlesViewModel.init` (Erfolg oder Fehler) durch ist – sonst blitzt
                                        // kurz Theme/Akzentfarbe/Schrift aus den lokalen DataStore-Defaults auf,
                                        // bevor "Server gewinnt" greift. Äquivalent zum Splash-Gate in iOS'
                                        // `MerlinApp.swift` (`.task`-Block vor `splashVisible = false`).
                                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            CircularProgressIndicator()
                                        }
                                    }
                                }
                                composable(
                                    route = "reader/{articleId}",
                                    arguments = listOf(navArgument("articleId") { type = NavType.IntType }),
                                ) { backStackEntry ->
                                    // Der Reader selbst hat keine Artikelliste, daher holen wir hier dieselbe
                                    // `ArticlesViewModel`-Instanz, die auf "list" lebt (bleibt im Back-Stack,
                                    // da "reader/{articleId}" nur darüber gepusht wird, nicht ersetzt), um
                                    // Änderungen aus dem Reader sofort in der Liste widerzuspiegeln.
                                    // Auf `backStackEntry` gekeyt gemerkt: `getBackStackEntry` darf nicht
                                    // bei jeder Recomposition neu aufgerufen werden (Compose-Lint) – pro
                                    // Reader-Eintrag genügt eine stabile Referenz auf den "list"-Eintrag.
                                    val listEntry = remember(backStackEntry) { navController.getBackStackEntry("list") }
                                    val articlesViewModel: ArticlesViewModel = hiltViewModel(listEntry)
                                    ArticleReaderScreen(
                                        onBack = { navController.popBackStack() },
                                        // Hält die Liste auf dem Laufenden, wenn im Reader archiviert/favorisiert/
                                        // getaggt/gelöscht wird (siehe Parameter-Kommentar in ArticleReaderScreen.kt).
                                        onArticleChanged = articlesViewModel::applyExternalUpdate,
                                        onArticleDeleted = articlesViewModel::removeExternally,
                                        onNavigateToSiteCredentials = { domain ->
                                            navController.navigate("site-credentials?domain=$domain")
                                        },
                                    )
                                }
                                composable("reminders") {
                                    RemindersScreen(
                                        onBack = { navController.popBackStack() },
                                        onArticleClick = { articleId ->
                                            navController.navigate("reader/$articleId")
                                        },
                                    )
                                }
                                composable("settings") {
                                    // Logout/Cache leeren braucht keinen eigenen Callback mehr: `isConfigured`
                                    // folgt dem CredentialsStore, der NavHost verschwindet und das Onboarding
                                    // erscheint (analog zu iOS' `logout()`/`clearCache()` in `SettingsView`).
                                    SettingsScreen(
                                        onBack = { navController.popBackStack() },
                                        onSiteCredentialsClick = { navController.navigate("site-credentials") },
                                        onStatisticsClick = { navController.navigate("stats") },
                                    )
                                }
                                composable("stats") {
                                    StatisticsScreen(onBack = { navController.popBackStack() })
                                }
                                composable(
                                    route = "site-credentials?domain={domain}",
                                    arguments = listOf(
                                        navArgument("domain") {
                                            type = NavType.StringType
                                            nullable = true
                                            defaultValue = null
                                        },
                                    ),
                                ) { backStackEntry ->
                                    SiteCredentialsScreen(
                                        onBack = { navController.popBackStack() },
                                        preselectedDomain = backStackEntry.arguments?.getString("domain"),
                                    )
                                }
                            }
                        } else if (!isConfigured) {
                            // Nach erfolgreichem Login schaltet `isConfiguredFlow` von selbst um.
                            OnboardingScreen(onLoginSuccess = {})
                        } else if (firstRunStep == FirstRunStore.Step.ARTICLE) {
                            FirstArticleScreen()
                        } else {
                            SetupScreen()
                        }
                    }

                    AnimatedVisibility(
                        visible = splashVisible,
                        enter = EnterTransition.None,
                        exit = fadeOut(tween(durationMillis = 300, easing = FastOutSlowInEasing)),
                    ) {
                        MerlinSplash(
                            showOfflinePrompt = showOfflinePrompt,
                            onStartOffline = {
                                showOfflinePrompt = false
                                // Noch kein ViewModel (Liste nie komponiert) → nichts abzubrechen, Splash direkt schließen.
                                val vm = splashGate.viewModel
                                if (vm != null) {
                                    vm.continueOffline()
                                } else {
                                    splashVisible = false
                                }
                            },
                        )
                    }
                }
              }
              }
            }
        }
    }

    /**
     * Gleicht beim Öffnen die Erinnerungen ab. Kommen welche von anderen Geräten und fehlt die
     * Mitteilungs-Erlaubnis, wird einmal danach gefragt, sonst blieben sie stumm.
     */
    override fun onStart() {
        super.onStart()
        appUpdater.checkAutomatically()
        lifecycleScope.launch {
            reminderService.sync()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !askedForNotifications &&
                !reminderService.hasNotificationPermission() && reminderService.all().isNotEmpty()
            ) {
                askedForNotifications = true
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    /** Liest den Reminder-Deep-Link-Extra (siehe [ReminderBroadcastReceiver]) und reicht ihn an [AppNavigator] weiter. */
    private fun handleIntent(intent: Intent) {
        val articleId = intent.getIntExtra(EXTRA_OPEN_ARTICLE_ID, -1)
        if (articleId == -1) return
        appNavigator.open(articleId)
        val remindAt = intent.getLongExtra(EXTRA_DISMISS_REMIND_AT, 0)
        if (remindAt != 0L) lifecycleScope.launch { reminderService.dismiss(articleId, remindAt) }
    }

    companion object {
        const val EXTRA_OPEN_ARTICLE_ID = "open_article_id"
        const val EXTRA_DISMISS_REMIND_AT = "dismiss_remind_at"

        /** Wie iOS: Splash mindestens 200 ms, Abfrage alle 80 ms, Offline-Frage nach 3 s. */
        private const val SPLASH_MIN_MILLIS = 200L
        private const val SPLASH_POLL_MILLIS = 80L
        private const val OFFLINE_PROMPT_DELAY_MILLIS = 3_000L
    }
}

/**
 * Verbindet den Splash (Activity-Ebene) mit dem [ArticlesViewModel] der "list"-Route, das an
 * deren Back-Stack-Eintrag hängt und daher erst beim ersten Komponieren der Liste entsteht.
 */
private class SplashGate {
    var viewModel: ArticlesViewModel? = null

    /** iOS: `sharedViewModel.isLoading && sharedViewModel.articles.isEmpty` (+ Settings-Fetch). */
    fun isBusy(): Boolean {
        val vm = viewModel ?: return true
        return !vm.settingsLoaded.value || (vm.isLoading.value && vm.articles.value.isEmpty())
    }
}
