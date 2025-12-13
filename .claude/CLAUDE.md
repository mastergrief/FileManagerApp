# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Custom Agents

Custom agents are defined in `.claude/agents/`:

| Agent | Purpose |
|-------|---------|
| **codex** | Full-stack development (frontend, backend, databases, DevOps). Use for building, modifying, debugging, or architecting applications. |

## Build Commands

```bash
# Build debug APK
./gradlew assembleDebug

# Build release APK
./gradlew assembleRelease

# Run all unit tests
./gradlew test

# Run a specific unit test class
./gradlew test --tests "com.filemanager.viewmodel.FilesViewModelTest"

# Run a specific test method
./gradlew test --tests "com.filemanager.viewmodel.FilesViewModelTest.testLoadFiles"

# Build and install debug APK on connected device
./gradlew installDebug

# Run instrumented tests (requires device/emulator)
./gradlew connectedAndroidTest

# Clean build
./gradlew clean

# Check dependencies
./gradlew dependencies
```

### Build Output

- Debug APK: `app/build/outputs/apk/debug/app-debug.apk`
- Release APK: `app/build/outputs/apk/release/app-release.apk`

### Termux Build Workaround

Building on Termux with Java 21 requires a `jlink` wrapper due to Android SDK compatibility issues. The wrapper is installed at `$PREFIX/lib/jvm/java-21-openjdk/bin/jlink` (original backed up as `jlink.orig`).

If builds fail with `JdkImageTransform` errors, recreate the wrapper:
```bash
JLINK_PATH="$PREFIX/lib/jvm/java-21-openjdk/bin/jlink"
cp "$JLINK_PATH" "${JLINK_PATH}.orig"  # backup if not exists

cat > "$JLINK_PATH" << 'EOF'
#!/data/data/com.termux/files/usr/bin/bash
REAL_JLINK="/data/data/com.termux/files/usr/lib/jvm/java-21-openjdk/bin/jlink.orig"
if [[ "$*" == *"--disable-plugin system-modules"* ]]; then
    for i in "${!ARGS[@]}"; do
        [[ "${ARGS[$i]}" == "--output" ]] && OUTPUT_DIR="${ARGS[$((i+1))]}" && break
    done
    [[ -n "$OUTPUT_DIR" ]] && rm -rf "$OUTPUT_DIR" && exec "$REAL_JLINK" --add-modules java.base --output "$OUTPUT_DIR"
fi
exec "$REAL_JLINK" "$@"
EOF
chmod +x "$JLINK_PATH"
```

## Architecture Overview

This is an Android file manager app using **MVVM architecture** with Jetpack Compose.

### Data Flow
```
UI (Compose Screens) → ViewModel (StateFlow) → Repository → Data Source (File System / Room DB)
```

### Key Patterns

**FileOperationResult**: All file operations return a sealed result type:
```kotlin
when (val result = repository.listFiles(path)) {
    is FileOperationResult.Success -> // handle result.data
    is FileOperationResult.Error -> // handle result.error.toUserMessage()
}
```

**UI State**: ViewModels expose `StateFlow<UiState>` with immutable data classes. Update state via `copy()`:
```kotlin
_uiState.value = _uiState.value.copy(isLoading = true, error = null)
```

**Terminal Shell Detection**: `ShellEnvironment.detect(context)` auto-detects Termux or falls back to system shell. Terminal output is buffered to 5000 lines max.

### Module Responsibilities

| Layer | Location | Purpose |
|-------|----------|---------|
| ViewModels | `viewmodel/` | State management, business logic |
| Repositories | `data/repository/` | Data access abstraction |
| Room DB | `data/database/` | Bookmark persistence |
| Screens | `ui/screens/` | Compose UI for each feature |
| Terminal | `terminal/` | Shell process management |

### Threading

- UI operations: Main thread
- File operations: `withContext(Dispatchers.IO)` in repositories
- All suspend functions in repositories run on IO dispatcher

## Testing

- **Unit tests**: `app/src/test/` - Use MockK for mocking, Turbine for Flow testing
- **Instrumented tests**: `app/src/androidTest/` - Room tests use in-memory database
- **MainDispatcherRule**: Use in ViewModel tests to replace Main dispatcher

## Key Dependencies

- Compose BOM 2024.02.00
- Room 2.6.1 with KSP
- Navigation Compose 2.7.7
- Coroutines 1.7.3
- MockK 1.13.9 (testing)
- Turbine 1.0.0 (Flow testing)

## Termux Deployment

APKs built in Termux are stored in a private directory that the system package installer cannot access due to SELinux restrictions. To install:

```bash
# Copy APK to shared storage
cp app/build/outputs/apk/debug/app-debug.apk /sdcard/Download/

# Then install via file manager or package installer UI
```

## Common Issues

**Adaptive Icon Crash**: The app launcher icon (`res/mipmap-hdpi/ic_launcher.xml`) must use proper drawables for foreground/background. Using a color directly as foreground (e.g., `@color/white`) will crash the app on launch. Always use a vector drawable:
```xml
<adaptive-icon>
    <background android:drawable="@color/purple_500"/>
    <foreground android:drawable="@drawable/ic_launcher_foreground"/>
</adaptive-icon>
```

## Project Structure

```
app/src/main/java/com/filemanager/
├── MainActivity.kt              # Entry point, permission handling
├── FileManagerApp.kt            # Application class, DB init
├── data/
│   ├── database/                # Room (AppDatabase, BookmarkDao)
│   ├── model/                   # FileItem, Bookmark, Tab
│   └── repository/              # FileRepository, BookmarkRepository
├── ui/
│   ├── screens/                 # files/, terminal/, bookmarks/, search/
│   ├── components/              # FileIcon, PathBreadcrumb, TabBar
│   ├── navigation/              # NavGraph
│   └── theme/                   # Material 3 theming
├── viewmodel/                   # FilesViewModel, TerminalViewModel, SearchViewModel
├── terminal/                    # Shell process management
└── util/                        # Logger, PermissionUtils, FileUtils
```

## Features

- File Operations: Browse, create, copy, move, rename, delete
- Multi-Tab Browsing: Multiple file browser windows
- Terminal Emulator: Interactive shell (Termux/system shell auto-detect)
- Bookmarks: Quick-access saved directories (Room persistence)
- File Search: Recursive search across directories
- Selection Mode: Batch operations on multiple files
