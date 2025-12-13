package com.filemanager.ui.screens.terminal

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.filemanager.terminal.TerminalSessionWrapper
import com.filemanager.viewmodel.TerminalViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TerminalScreen(
    initialDirectory: String? = null,
    viewModel: TerminalViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(initialDirectory) {
        if (initialDirectory != null) {
            viewModel.addTab(initialDirectory)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Terminal") },
                actions = {
                    IconButton(onClick = { viewModel.addTab() }) {
                        Icon(Icons.Default.Add, "New terminal")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Terminal tabs
            ScrollableTabRow(
                selectedTabIndex = uiState.tabs.indexOfFirst { it.id == uiState.selectedTabId }.coerceAtLeast(0),
                modifier = Modifier.fillMaxWidth()
            ) {
                uiState.tabs.forEach { tab ->
                    Tab(
                        selected = tab.id == uiState.selectedTabId,
                        onClick = { viewModel.selectTab(tab) },
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(tab.title)
                                if (uiState.tabs.size > 1) {
                                    Spacer(modifier = Modifier.width(4.dp))
                                    IconButton(
                                        onClick = { viewModel.closeTab(tab) },
                                        modifier = Modifier.size(16.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Close,
                                            "Close",
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }
                            }
                        }
                    )
                }
            }

            // Terminal view
            uiState.tabs.find { it.id == uiState.selectedTabId }?.let { currentTab ->
                TerminalContent(
                    tabId = currentTab.id,
                    workingDirectory = currentTab.workingDirectory,
                    onTitleChanged = { viewModel.updateTabTitle(currentTab.id, it) },
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF1E1E1E))
                )
            }
        }
    }
}

@Composable
fun TerminalContent(
    tabId: String,
    workingDirectory: String,
    onTitleChanged: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var terminalSession by remember(tabId) { mutableStateOf<TerminalSessionWrapper?>(null) }
    var commandInput by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current

    DisposableEffect(tabId) {
        val session = TerminalSessionWrapper(context = context, workingDirectory = workingDirectory)
        session.start()
        terminalSession = session

        onDispose {
            session.stop()
        }
    }

    val output by terminalSession?.output?.collectAsState() ?: remember { mutableStateOf("") }

    // Auto-scroll to bottom when output changes
    LaunchedEffect(output) {
        if (output.isNotEmpty()) {
            scope.launch {
                listState.animateScrollToItem(0)
            }
        }
    }

    Column(modifier = modifier) {
        // Output area
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(8.dp)
        ) {
            LazyColumn(
                state = listState,
                reverseLayout = true,
                modifier = Modifier.fillMaxSize()
            ) {
                item {
                    Text(
                        text = output,
                        color = Color(0xFF00FF00),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        lineHeight = 16.sp
                    )
                }
            }
        }

        // Quick action buttons
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF2D2D2D))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AssistChip(
                onClick = { terminalSession?.sendCtrlC() },
                label = { Text("Ctrl+C", fontSize = 12.sp) }
            )
            AssistChip(
                onClick = { terminalSession?.clearOutput() },
                label = { Text("Clear", fontSize = 12.sp) }
            )
            AssistChip(
                onClick = { terminalSession?.sendCommand("ls -la") },
                label = { Text("ls", fontSize = 12.sp) }
            )
            AssistChip(
                onClick = { terminalSession?.sendCommand("pwd") },
                label = { Text("pwd", fontSize = 12.sp) }
            )
        }

        // Command input
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF2D2D2D))
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "$ ",
                color = Color(0xFF00FF00),
                fontFamily = FontFamily.Monospace,
                fontSize = 14.sp
            )
            BasicTextField(
                value = commandInput,
                onValueChange = { commandInput = it },
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester),
                textStyle = TextStyle(
                    color = Color.White,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 14.sp
                ),
                singleLine = true,
                cursorBrush = SolidColor(Color.White),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (commandInput.isNotBlank()) {
                            terminalSession?.sendCommand(commandInput)
                            commandInput = ""
                        }
                    }
                )
            )
            IconButton(
                onClick = {
                    if (commandInput.isNotBlank()) {
                        terminalSession?.sendCommand(commandInput)
                        commandInput = ""
                    }
                }
            ) {
                Icon(
                    Icons.Default.Send,
                    contentDescription = "Send",
                    tint = Color(0xFF00FF00)
                )
            }
        }
    }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }
}
