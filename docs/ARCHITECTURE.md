# Architecture Documentation

## Overview

FileManagerApp follows the **MVVM (Model-View-ViewModel)** architecture pattern with a clear separation of concerns between data, business logic, and presentation layers.

## Architecture Diagram

```
┌─────────────────────────────────────────────────────────────┐
│                        UI Layer                              │
│  ┌─────────────┐  ┌──────────────┐  ┌───────────────────┐  │
│  │ FilesScreen │  │TerminalScreen│  │ BookmarksScreen   │  │
│  └──────┬──────┘  └──────┬───────┘  └─────────┬─────────┘  │
└─────────┼────────────────┼────────────────────┼─────────────┘
          │                │                    │
          ▼                ▼                    ▼
┌─────────────────────────────────────────────────────────────┐
│                    ViewModel Layer                           │
│  ┌─────────────┐  ┌──────────────┐  ┌───────────────────┐  │
│  │FilesViewModel│ │TerminalVM    │  │ (BookmarkRepo)    │  │
│  └──────┬──────┘  └──────┬───────┘  └─────────┬─────────┘  │
└─────────┼────────────────┼────────────────────┼─────────────┘
          │                │                    │
          ▼                ▼                    ▼
┌─────────────────────────────────────────────────────────────┐
│                     Data Layer                               │
│  ┌─────────────┐  ┌──────────────┐  ┌───────────────────┐  │
│  │FileRepository│ │TerminalSession│ │BookmarkRepository │  │
│  └──────┬──────┘  └──────────────┘  └─────────┬─────────┘  │
│         │                                      │            │
│         ▼                                      ▼            │
│  ┌─────────────┐                    ┌───────────────────┐  │
│  │ File System │                    │  Room Database    │  │
│  └─────────────┘                    └───────────────────┘  │
└─────────────────────────────────────────────────────────────┘
```

## Package Structure

### data/
Contains all data-related classes.

#### model/
Data classes representing domain entities:

| Class | Description |
|-------|-------------|
| `FileItem` | Represents a file or directory with metadata |
| `Bookmark` | Saved folder location with name and path |
| `Tab` | Browser tab state with ID, path, and title |
| `TerminalTab` | Terminal tab state |

#### repository/
Data access abstraction:

| Class | Description |
|-------|-------------|
| `FileRepository` | File system operations (CRUD, search, copy) |
| `BookmarkRepository` | Bookmark CRUD operations |
| `FileOperationResult` | Type-safe operation results |
| `FileError` | Error types for file operations |

#### database/
Room persistence:

| Class | Description |
|-------|-------------|
| `AppDatabase` | Database singleton with Room |
| `BookmarkDao` | Data access object for bookmarks |

### ui/
Presentation layer with Jetpack Compose.

#### screens/
Full-screen composables:

| Package | Description |
|---------|-------------|
| `files/` | File browsing UI with dialogs |
| `terminal/` | Terminal emulation UI |
| `search/` | Search functionality |
| `bookmarks/` | Bookmark management |

#### components/
Reusable composables:

| Component | Description |
|-----------|-------------|
| `FileIcon` | File type icons with color coding |
| `PathBreadcrumb` | Navigation breadcrumb |
| `TabBar` | Tab management UI |
| `BottomNavBar` | Bottom navigation |

#### navigation/
Navigation setup:

| File | Description |
|------|-------------|
| `NavGraph.kt` | Route definitions and navigation graph |
| `Screen.kt` | Sealed class for type-safe routes |

#### theme/
Material theming:
- Colors (light/dark)
- Typography
- Shapes

### viewmodel/
State management with AndroidX ViewModel.

| ViewModel | Responsibility |
|-----------|----------------|
| `FilesViewModel` | File browsing, operations, tabs, selection |
| `TerminalViewModel` | Terminal tab management |
| `SearchViewModel` | Search state and results |

### terminal/
Terminal emulation implementation.

| Class | Description |
|-------|-------------|
| `TerminalSessionWrapper` | Shell process management |
| `ShellEnvironment` | Shell detection (Termux/System) |

### util/
Utility classes.

| Class | Description |
|-------|-------------|
| `FileUtils` | File helper functions |
| `PermissionUtils` | Storage permission handling |
| `Logger` | Structured logging utility |
| `ErrorHandler` | Centralized error handling |

## State Management

### UI State Pattern

Each ViewModel exposes a `StateFlow<UiState>` that the UI observes:

```kotlin
data class FilesUiState(
    val files: List<FileItem> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val selectedFiles: Set<String> = emptySet(),
    val showHidden: Boolean = false,
    val sortBy: SortBy = SortBy.NAME,
    val sortAscending: Boolean = true
)

class FilesViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(FilesUiState())
    val uiState: StateFlow<FilesUiState> = _uiState.asStateFlow()

    fun loadFiles(path: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)
            // ... load files
            _uiState.value = _uiState.value.copy(
                files = result,
                isLoading = false
            )
        }
    }
}
```

### Unidirectional Data Flow

```
┌──────────┐     ┌───────────┐     ┌──────────┐
│   User   │────▶│ ViewModel │────▶│    UI    │
│  Action  │     │  Updates  │     │ Recompose│
└──────────┘     └───────────┘     └──────────┘
      ▲                                  │
      └──────────────────────────────────┘
                    Observes
```

1. User interacts with UI (click, input)
2. UI calls ViewModel method
3. ViewModel updates StateFlow
4. UI recomposes with new state

## Error Handling

### FileOperationResult

All file operations return a sealed result type for type-safe error handling:

```kotlin
sealed class FileOperationResult<out T> {
    data class Success<T>(val data: T) : FileOperationResult<T>()
    data class Error(val error: FileError) : FileOperationResult<Nothing>()
}

sealed class FileError {
    object PermissionDenied : FileError()
    object FileNotFound : FileError()
    object FileAlreadyExists : FileError()
    // ... more error types
}
```

Usage:
```kotlin
when (val result = repository.listFiles(path)) {
    is FileOperationResult.Success -> updateUI(result.data)
    is FileOperationResult.Error -> showError(result.error.toUserMessage())
}
```

### Centralized Error Handling

`ErrorHandler` provides a `SharedFlow` for application-wide error events:

```kotlin
object ErrorHandler {
    val errors: SharedFlow<AppError>

    fun reportError(error: AppError)
    fun handleException(e: Exception, context: String): AppError
}
```

## Key Design Decisions

### 1. Jetpack Compose over XML
- Modern declarative UI paradigm
- Better state management integration
- Reduced boilerplate
- Type-safe theming

### 2. Room for Bookmarks
- Reliable persistence
- Flow-based observation
- Compile-time SQL verification
- Migration support

### 3. StateFlow over LiveData
- Better Kotlin integration
- Built-in null safety
- Structured concurrency support
- Hot stream semantics

### 4. Repository Pattern
- Abstracts data sources from ViewModels
- Enables easier testing with fakes
- Single source of truth
- Consistent API for data access

### 5. Sealed Classes for Routes
- Type-safe navigation
- Compile-time route verification
- Self-documenting code

### 6. Shell Environment Detection
- Automatic Termux detection
- Fallback to system shell
- Works on any Android device

## Threading Model

```
┌─────────────────────────────────────────────────────────────┐
│                     Main Thread                              │
│  • UI rendering                                              │
│  • State observation                                         │
│  • User input handling                                       │
└─────────────────────────────────────────────────────────────┘
                            │
                            ▼
┌─────────────────────────────────────────────────────────────┐
│                   Dispatchers.IO                             │
│  • File operations                                           │
│  • Database queries                                          │
│  • Terminal I/O                                              │
└─────────────────────────────────────────────────────────────┘
```

All heavy operations use `withContext(Dispatchers.IO)` to avoid blocking the main thread.

## Testing Strategy

| Layer | Test Type | Framework |
|-------|-----------|-----------|
| Repository | Unit tests | JUnit + MockK |
| ViewModel | Unit tests | JUnit + Turbine |
| Database | Integration | Room testing |
| UI | UI tests | Compose testing |

## Future Considerations

- **Dependency Injection**: Consider Hilt for better testability
- **Pagination**: For large directories
- **File Preview**: Image/document preview
- **Cloud Integration**: Google Drive, Dropbox support
