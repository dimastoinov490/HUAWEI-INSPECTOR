package com.huawei.routerinspector

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.huawei.routerinspector.navigation.RouterInspectorApp
import com.huawei.routerinspector.ui.RouterInspectorViewModel
import com.huawei.routerinspector.ui.theme.HuaweiRouterInspectorTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            val viewModel: RouterInspectorViewModel = viewModel()
            val themeStyle by viewModel.themeStyle.collectAsStateWithLifecycle()
            HuaweiRouterInspectorTheme(themeStyle = themeStyle) {
                RouterInspectorApp(viewModel = viewModel)
            }
        }
    }
}
