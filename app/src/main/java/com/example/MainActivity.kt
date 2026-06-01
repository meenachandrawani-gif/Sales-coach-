package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ui.SalesViewModel
import com.example.ui.screens.EvaluationScreen
import com.example.ui.screens.RoleplayScreen
import com.example.ui.screens.WelcomeScreen
import com.example.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {
    private val viewModel by viewModels<SalesViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val navController = rememberNavController()

                    NavHost(navController = navController, startDestination = "welcome") {
                        composable("welcome") {
                            WelcomeScreen(
                                onStartRoleplay = { mode, difficulty, product ->
                                    viewModel.startRoleplay(mode, difficulty, product)
                                    navController.navigate("roleplay")
                                }
                            )
                        }
                        composable("roleplay") {
                            RoleplayScreen(
                                viewModel = viewModel,
                                onEvaluate = {
                                    viewModel.evaluateRoleplay()
                                    navController.navigate("evaluation")
                                }
                            )
                        }
                        composable("evaluation") {
                            EvaluationScreen(
                                viewModel = viewModel,
                                onRestart = {
                                    navController.popBackStack("welcome", inclusive = false)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
