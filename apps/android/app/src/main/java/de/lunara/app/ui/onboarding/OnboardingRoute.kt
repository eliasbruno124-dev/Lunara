package de.lunara.app.ui.onboarding

import android.app.Activity
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.lunara.app.BuildConfig
import de.lunara.app.core.locale.AppLanguage
import de.lunara.app.ui.components.pageInsets
import de.lunara.app.ui.format.shownLanguage
import de.lunara.app.ui.scanner.rememberQrScanner

@Composable
fun OnboardingRoute(viewModel: OnboardingViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    val language = shownLanguage()
    val browser = rememberLauncherForActivityResult(StartActivityForResult()) { viewModel.returnFromBrowser(it.data) }
    val scan = rememberQrScanner(viewModel::acceptScan, viewModel::reportBlockedCamera)
    val platform = remember(activity, scan) {
        OnboardingPlatform(
            offersHttp = BuildConfig.ALLOW_INSECURE_HTTP,
            useLanguage = { language -> activity?.showIn(language) },
            scan = scan,
        )
    }

    LaunchedEffect(language) { viewModel.showsLanguage(language) }
    LaunchedEffect(viewModel) { viewModel.browser.collect(browser::launch) }
    BackHandler(enabled = state.stage != OnboardingStage.WELCOME, onBack = viewModel::back)
    OnboardingScreen(state, viewModel, platform, Modifier.pageInsets())
}

/** Android 13 restarts the activity by itself when the language of an app changes. */
internal fun Activity.showIn(language: String) {
    AppLanguage.set(this, language)
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) recreate()
}
