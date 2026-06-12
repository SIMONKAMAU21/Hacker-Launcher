package com.example.hackerlauncher

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

data class AppInfo(val label: String, val packageName: String)

enum class AuthState { SETUP_PROMPT, LOCKED, UNLOCKED }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
        }
        window.statusBarColor = Color.Black.toArgb()
        // Request all radio tracking access permissions immediately on boot
        val permissions = mutableListOf(
            android.Manifest.permission.ACCESS_FINE_LOCATION,
            android.Manifest.permission.ACCESS_COARSE_LOCATION
        )
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            permissions.add(android.Manifest.permission.NEARBY_WIFI_DEVICES)
        }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            permissions.add(android.Manifest.permission.BLUETOOTH_SCAN)
            permissions.add(android.Manifest.permission.BLUETOOTH_CONNECT)
        }

        androidx.core.app.ActivityCompat.requestPermissions(this, permissions.toTypedArray(), 101)

        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
        }
        window.statusBarColor = Color.Black.toArgb()
        setContent {
            TerminalScreen()
        }
    }
}

@Composable
fun TerminalScreen() {
    var terminalFont by remember { mutableStateOf("default") }
    val context = LocalContext.current
    val history = remember { CommandHistory(context ) }
    var terminalColor by remember { mutableStateOf(Color.Green) }
    val focusRequester = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val sharedPrefs = remember { context.getSharedPreferences("HackerLauncherPrefs", Context.MODE_PRIVATE) }
    var currentInput by remember { mutableStateOf("") }
    val logs = remember { mutableStateListOf("Initialising core terminal elements...") }
    val cachedApps = remember { mutableStateListOf<AppInfo>() }
    val scrollState = rememberLazyListState()
    var currentDirectory by remember { mutableStateOf(context.filesDir) }

    var authState by remember {
        mutableStateOf(
            if (sharedPrefs.getString("master_password", null) == null) AuthState.SETUP_PROMPT
            else AuthState.LOCKED
        )
    }

    val isPasswordMode = authState == AuthState.SETUP_PROMPT || authState == AuthState.LOCKED

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        val appsList = loadAllPackages(context)
        cachedApps.addAll(appsList)
        streamTerminalOutput("=============================================", logs)
        if (authState == AuthState.SETUP_PROMPT) {
            streamTerminalOutput("NEW TERMINAL CORE DETECTED.", logs)
            streamTerminalOutput("PLEASE ENTER A NEW MASTER ACCESS PASSWORD:", logs)
        } else {
            streamTerminalOutput("SECURE TERMINAL NODE ENCRYPTION ACTIVE", logs)
            streamTerminalOutput("ENTER MASTER ACCESS PASSWORD TO RUN SHELL CODE:", logs)
        }
        streamTerminalOutput("=============================================", logs)
    }

    LaunchedEffect(logs.size) {
        if (logs.isNotEmpty()) {
            scrollState.animateScrollToItem(logs.size - 1)
        }
    }
    Scaffold(
        contentWindowInsets = WindowInsets.ime, // This pushes the layout up automatically
        modifier = Modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .padding(innerPadding)
                .padding(16.dp)
        ) {
            LazyColumn(
                state = scrollState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                items(logs) { logLine ->
                    Text(
                        text = logLine,
                        color = terminalColor,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
            }

            if (authState == AuthState.UNLOCKED) {
                SuggestionRow(
                    currentInput = currentInput,
                    appsCache = cachedApps,
                    terminalColor = terminalColor,
                    onSuggestionClicked = { selectedApp ->
                        val launchIntent =
                            context.packageManager.getLaunchIntentForPackage(selectedApp.packageName)
                        if (launchIntent != null) {
                            logs.add("root@${getDeviceModelName()}:~# ${selectedApp.label.lowercase()}")
                            context.startActivity(launchIntent)
                        }
                        currentInput = ""
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Start
            ) {
                val relativePath = currentDirectory.absolutePath.replace(context.filesDir.absolutePath, "~")
                val promptPrefix = when (authState) {
                    AuthState.SETUP_PROMPT -> "root@setup:~# "
                    AuthState.LOCKED -> "root@login:~# "
                    AuthState.UNLOCKED -> "root@${getDeviceModelName()}: $relativePath  "
                }

                Text(
                    text = promptPrefix,
                    color = terminalColor,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 16.sp,
                    lineHeight = 16.sp,
                    letterSpacing = 0.5.sp,
                    modifier = Modifier.padding(top = 12.dp)
                )

                TextField(
                    value = currentInput,
                    onValueChange = { currentInput = it
                        history.resetCursor() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .onKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                    when (event.key) {
                        Key.DirectionUp -> {
                            currentInput = history.navigateUp(currentInput)
                            true  // consumed
                        }
                        Key.DirectionDown -> {
                            currentInput = history.navigateDown()
                            true  // consumed
                        }
                        else -> false
                    }
                },

                    visualTransformation = if (isPasswordMode) PasswordVisualTransformation('*') else VisualTransformation.None,
                    colors = TextFieldDefaults.colors(
                        cursorColor = terminalColor,
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedTextColor = terminalColor,
                        unfocusedTextColor = terminalColor,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    ),
                    textStyle = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 16.sp
                    ),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                        onDone = {
                            if (currentInput.isNotBlank()) {
                                val userInput = currentInput.trim()
                                currentInput = ""
                                when (authState) {
                                    AuthState.SETUP_PROMPT -> {
                                        logs.add("root@setup:~# *************")
                                        sharedPrefs.edit().putString("master_password", userInput)
                                            .apply()
                                        logs.clear()
                                        authState = AuthState.UNLOCKED
                                        deployLiveHudDashboard(context, logs)
                                    }

                                    AuthState.LOCKED -> {
                                        logs.add("root@login:~# *************")
                                        val savedPassword =
                                            sharedPrefs.getString("master_password", "")
                                        if (userInput == savedPassword) {
                                            logs.clear()
                                            authState = AuthState.UNLOCKED
                                            deployLiveHudDashboard(context, logs)
                                        } else {
                                            logs.add("ACCESS DENIED: Invalid encryption credentials.")
                                        }
                                    }

                                    AuthState.UNLOCKED -> {
                                        logs.add("root@${getDeviceModelName()}:~# $userInput")
                                        when (userInput.lowercase()) {

                                            // Show history log
                                            "history" -> {
                                                history.push(userInput)
                                                history.getDisplayLines().forEach { logs.add(it) }
                                            }

                                            // Repeat last command
                                            "!!" -> {
                                                val last = history.entries.lastOrNull()  // see note below
                                                if (last != null) {
                                                    logs.add(">> Repeating: $last")
                                                    history.push(last)
                                                    processTerminalCommand(last, cachedApps, context, logs, scope,
                                                        onColorChanged = { terminalColor = it })
                                                } else {
                                                    logs.add(">> No previous command to repeat.")
                                                }
                                            }

                                            // Clear history
                                            "history clear" -> {
                                                history.clear()
                                                logs.add(">> [HISTORY] Cleared.")
                                            }

                                            else -> {
                                                history.push(userInput)
                                                processTerminalCommand(userInput, cachedApps, context, logs, scope,
                                                    onColorChanged = { terminalColor = it })
                                            }}
                                        processTerminalCommand(
                                            userInput,
                                            cachedApps,
                                            context,
                                            logs,
                                            scope,
                                            onColorChanged = { terminalColor = it },
                                            onFontChanged = { terminalFont = it }


                                        )
                                    }
                                }
                            }
                        }
                    )
                )
            }
        }
    }
}

fun loadAllPackages(context: Context): List<AppInfo> {
    val pm = context.packageManager
    val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
        addCategory(Intent.CATEGORY_LAUNCHER)
    }
    val resolveInfos = pm.queryIntentActivities(mainIntent, 0)
    return resolveInfos.map { info ->
        AppInfo(
            label = info.loadLabel(pm).toString(),
            packageName = info.activityInfo.packageName
        )
    }
}

@Composable
fun SuggestionRow(
    currentInput: String,
    appsCache: List<AppInfo>,
    terminalColor: Color,
    onSuggestionClicked: (AppInfo) -> Unit
) {
    if (currentInput.isEmpty()) return

    val categories = mapOf(
        'c' to listOf("whatsapp", "messenger", "telegram", "slack", "discord", "signal", "gmail", "mail", "wechat", "viber", "teams", "zoom", "skype"),
        's' to listOf("chrome", "firefox", "browser", "safari", "opera", "edge"),
        'm' to listOf("spotify", "music", "youtube", "vlc", "netflix", "prime video", "hulu", "disney"),
        't' to listOf("termux", "terminal", "shell", "cmd")
    )

    val firstChar = currentInput[0].lowercaseChar()
    val subQuery = if (currentInput.length > 1) currentInput.substring(1).lowercase() else ""
    
    // Priority 1: If first letter matches a category, filter by category
    val categoryMatch = if (categories.containsKey(firstChar)) {
        val keywords = categories[firstChar]!!
        appsCache.filter { app ->
            val label = app.label.lowercase()
            val pkg = app.packageName.lowercase()
            val belongsToCategory = keywords.any { keyword -> label.contains(keyword) || pkg.contains(keyword) }
            belongsToCategory && (subQuery.isEmpty() || label.startsWith(subQuery) || label.contains(" $subQuery"))
        }
    } else emptyList()

    // Priority 2: General match (starts with whatever the user typed)
    val query = currentInput.lowercase()
    val generalMatch = appsCache.filter { app ->
        val label = app.label.lowercase()
        label.startsWith(query) || label.contains(" $query")
    }

    // Combine results (Category matches first, then general matches, unique by package)
    val finalMatches = (categoryMatch + generalMatch).distinctBy { it.packageName }.take(8)

    if (finalMatches.isNotEmpty()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
                .horizontalScroll(rememberScrollState())
        ) {
            finalMatches.forEach { app ->
                Surface(
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .clickable { onSuggestionClicked(app) },
                    color = terminalColor.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(4.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, terminalColor.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = app.label,
                        color = terminalColor,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}
