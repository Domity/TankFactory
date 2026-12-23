package io.github.domity.tankfactory

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import io.github.domity.cybertheme.foundation.CyberTheme
import io.github.domity.cybertheme.foundation.CyberTypography
import io.github.domity.cybertheme.molecules.CyberButton
import io.github.domity.cybertheme.molecules.NeonText
import io.github.domity.cybertheme.templates.CyberScaffold
import io.github.domity.tankfactory.encrypt.EncryptMakerScreen
import io.github.domity.tankfactory.encrypt.EncryptViewerScreen
import io.github.domity.tankfactory.lsbtank.LSBTankMakerScreen
import io.github.domity.tankfactory.lsbtank.LSBTankViewerScreen
import io.github.domity.tankfactory.miragetank.MirageTankMakerScreen
import io.github.domity.tankfactory.miragetank.MirageTankViewerScreen
import io.github.domity.tankfactory.prismtank.PrismTankMakerScreen
import io.github.domity.tankfactory.prismtank.PrismTankViewerScreen
import io.github.domity.tankfactory.ui.about.AboutDialog
import kotlinx.coroutines.launch

private const val MENU = -1

private val Screens: List<Pair<Int, @Composable () -> Unit>> = listOf(
    R.string.view_mirage_tank to { MirageTankViewerScreen() },
    R.string.make_mirage_tank to { MirageTankMakerScreen() },
    R.string.view_lsb_tank to { LSBTankViewerScreen() },
    R.string.make_lsb_tank to { LSBTankMakerScreen() },
    R.string.view_prism_tank to { PrismTankViewerScreen() },
    R.string.make_prism_tank to { PrismTankMakerScreen() },
    R.string.view_encrypt to { EncryptViewerScreen() },
    R.string.make_encrypt to { EncryptMakerScreen() },
)

private class ScreenOwner(activity: ComponentActivity) :
    ViewModelStoreOwner, HasDefaultViewModelProviderFactory by activity {
    override val viewModelStore = ViewModelStore()
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { AppNavigator(this) }
    }
}

@Composable
private fun AppNavigator(activity: ComponentActivity) {
    var route by rememberSaveable { mutableIntStateOf(MENU) }
    val fade = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val navigate = { target: Int ->
        route = target
        scope.launch {
            fade.snapTo(0f)
            fade.animateTo(1f, tween(700))
        }
        Unit
    }

    Box(Modifier.graphicsLayer { alpha = fade.value }) {
        if (route == MENU) {
            MainMenuScreen(navigate)
        } else {
            val owner = remember(route) { ScreenOwner(activity) }
            DisposableEffect(owner) {
                onDispose { owner.viewModelStore.clear() }
            }
            BackHandler { navigate(MENU) }
            CompositionLocalProvider(LocalViewModelStoreOwner provides owner, Screens[route].second)
        }
    }
}

@Composable
private fun MainMenuScreen(onNavigate: (Int) -> Unit) {
    var showAbout by remember { mutableStateOf(false) }

    CyberScaffold {
        Column(
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            NeonText(
                text = "TANK FACTORY",
                neonColor = CyberTheme.colors.primary,
                style = CyberTypography.headline.copy(fontSize = 48.sp),
            )
            for (row in Screens.indices step 2) {
                Spacer(Modifier.height(if (row == 0) 48.dp else 24.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    for (index in row..row + 1) {
                        CyberButton(
                            text = stringResource(Screens[index].first),
                            onClick = { onNavigate(index) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
        CyberButton(
            text = stringResource(R.string.about),
            onClick = { showAbout = true },
            isPrimary = false,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 32.dp).width(120.dp)
        )
    }
    if (showAbout) AboutDialog { showAbout = false }
}
