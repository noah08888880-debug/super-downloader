package com.douyin.extractor

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.douyin.extractor.data.local.PreferencesDataStore
import com.douyin.extractor.ui.NavigationCoordinator
import com.douyin.extractor.ui.screen.MainScreen
import com.douyin.extractor.ui.theme.DouyinExtractorTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var prefs: PreferencesDataStore

    @Inject
    lateinit var coordinator: NavigationCoordinator

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            DouyinExtractorTheme {
                MainScreen(prefs = prefs, coordinator = coordinator)
            }
        }
    }
}
