package app.songline.ui.nav

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.songline.R
import app.songline.SonglineApp
import app.songline.core.AppContainer
import app.songline.game.GameViewModel
import app.songline.ui.cards.CardSetDetailScreen
import app.songline.ui.cards.CardsViewModel
import app.songline.ui.cards.CardSetsScreen
import app.songline.ui.components.NavItem
import app.songline.ui.components.SongNavBar
import app.songline.ui.design.DesignStudioScreen
import app.songline.ui.design.DesignViewModel
import app.songline.ui.game.GameScreen
import app.songline.ui.game.JukeboxScreen
import app.songline.ui.game.JukeboxViewModel
import app.songline.ui.game.GameSetupScreen
import app.songline.ui.home.HomeScreen
import app.songline.ui.settings.CardDesignerScreen
import app.songline.ui.settings.CardDesignerViewModel
import app.songline.ui.settings.SettingsScreen
import app.songline.ui.settings.SettingsViewModel

object Routes {
    const val HOME = "home"
    const val SETUP = "setup"
    const val GAME = "game"
    const val JUKEBOX = "jukebox"
    const val CARDS = "cards"
    const val CARDSET = "cardset/{id}"
    const val DESIGN = "design"
    const val CARDDESIGNER = "carddesigner"
    const val SETTINGS = "settings"
    fun cardSet(id: String) = "cardset/$id"
}

class VmFactory(private val c: AppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        val vm: ViewModel = when {
            modelClass.isAssignableFrom(GameViewModel::class.java) -> GameViewModel(c)
            modelClass.isAssignableFrom(DesignViewModel::class.java) -> DesignViewModel(c)
            modelClass.isAssignableFrom(JukeboxViewModel::class.java) -> JukeboxViewModel(c)
            modelClass.isAssignableFrom(CardDesignerViewModel::class.java) -> CardDesignerViewModel(c)
            modelClass.isAssignableFrom(SettingsViewModel::class.java) -> SettingsViewModel(c)
            modelClass.isAssignableFrom(CardsViewModel::class.java) -> CardsViewModel(c)
            else -> error("Unknown ViewModel $modelClass")
        }
        return vm as T
    }
}

@Composable
fun AppNav(globalAnimations: Boolean) {
    val ctx = LocalContext.current
    val container = (ctx.applicationContext as SonglineApp).container
    val factory = remember { VmFactory(container) }
    val activity = ctx as ComponentActivity
    val nav = rememberNavController()
    val gameVm: GameViewModel = viewModel(viewModelStoreOwner = activity, factory = factory)
    val designerVm: CardDesignerViewModel = viewModel(viewModelStoreOwner = activity, factory = factory)
    val jukeVm: JukeboxViewModel = viewModel(viewModelStoreOwner = activity, factory = factory)
    val designVm: DesignViewModel = viewModel(viewModelStoreOwner = activity, factory = factory)
    val settingsVm: SettingsViewModel = viewModel(viewModelStoreOwner = activity, factory = factory)
    val cardsVm: CardsViewModel = viewModel(viewModelStoreOwner = activity, factory = factory)

    val back by nav.currentBackStackEntryAsState()
    val route = back?.destination?.route
    val navItems = listOf(
        NavItem(Routes.HOME, stringResource(R.string.nav_home), Icons.Filled.Home),
        NavItem(Routes.CARDS, stringResource(R.string.nav_cards), Icons.Filled.LibraryMusic),
        NavItem(Routes.DESIGN, stringResource(R.string.nav_design), Icons.Filled.Palette),
        NavItem(Routes.SETTINGS, stringResource(R.string.nav_settings), Icons.Filled.Settings),
    )
    val showBar = route in setOf(Routes.CARDS, Routes.DESIGN, Routes.SETTINGS, Routes.CARDSET)

    fun go(r: String) = nav.navigate(r) {
        popUpTo(Routes.HOME) { inclusive = false }
        launchSingleTop = true
    }

    Column(Modifier.fillMaxSize()) {
        NavHost(nav, startDestination = Routes.HOME, modifier = Modifier.weight(1f)) {
            composable(Routes.HOME) {
                HomeScreen(
                    onPlay = { nav.navigate(Routes.SETUP) },
                    onCards = { go(Routes.CARDS) },
                    onDesign = { go(Routes.DESIGN) },
                    onSettings = { go(Routes.SETTINGS) },
                )
            }
            composable(Routes.SETUP) {
                GameSetupScreen(
                    cardsVm = cardsVm, settingsVm = settingsVm,
                    onBack = { nav.popBackStack() },
                    onOpenSettings = { go(Routes.SETTINGS) },
                    onStartJukebox = {
                        jukeVm.reset()
                        nav.navigate(Routes.JUKEBOX) { popUpTo(Routes.SETUP) { inclusive = true } }
                    },
                    onStart = { cfg ->
                        gameVm.startGame(cfg)
                        nav.navigate(Routes.GAME) { popUpTo(Routes.SETUP) { inclusive = true } }
                    },
                )
            }
            composable(Routes.GAME) {
                GameScreen(
                    vm = gameVm, container = container,
                    onExit = { gameVm.endGame(); nav.popBackStack(Routes.HOME, false) },
                    onOpenSettings = { go(Routes.SETTINGS) },
                )
            }
            composable(Routes.JUKEBOX) {
                JukeboxScreen(
                    vm = jukeVm, container = container,
                    onExit = { jukeVm.stop(); nav.popBackStack(Routes.HOME, false) },
                    onOpenSettings = { go(Routes.SETTINGS) },
                )
            }
            composable(Routes.CARDS) { CardSetsScreen(cardsVm, onOpenSet = { nav.navigate(Routes.cardSet(it)) }) }
            composable(Routes.CARDSET, arguments = listOf(navArgument("id") { type = NavType.StringType })) { e ->
                CardSetDetailScreen(cardsVm, e.arguments?.getString("id").orEmpty(), onBack = { nav.popBackStack() }, onOpenDesigner = { nav.navigate(Routes.CARDDESIGNER) })
            }
            composable(Routes.DESIGN) { DesignStudioScreen(designVm, globalAnimations) }
            composable(Routes.SETTINGS) {
                SettingsScreen(settingsVm, onOpenDesign = { go(Routes.DESIGN) }, onOpenCardDesigner = { nav.navigate(Routes.CARDDESIGNER) })
            }
            composable(Routes.CARDDESIGNER) { CardDesignerScreen(designerVm, onBack = { nav.popBackStack() }) }
        }
        if (showBar) SongNavBar(navItems, if (route == Routes.CARDSET) Routes.CARDS else route, onNavigate = { go(it) })
    }
}
