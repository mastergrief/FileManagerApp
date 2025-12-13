# FileManagerApp

A modern Android file manager application built with Jetpack Compose and Material Design 3.

## Features

- **File Browsing**: Navigate your device's file system with a tabbed interface
- **File Operations**: Create, copy, move, rename, and delete files and folders
- **Terminal Emulator**: Built-in terminal with shell access (supports Termux and system shell)
- **Bookmarks**: Save frequently accessed folders for quick navigation
- **Search**: Recursive file search across directories
- **Multi-Selection**: Select multiple files for batch operations
- **Sorting**: Sort files by name, size, date, or type
- **Hidden Files**: Toggle visibility of hidden files

## Screenshots

*Add screenshots here*

## Requirements

- Android 10 (API 29) or higher
- Storage permissions for file access

## Tech Stack

| Component | Technology |
|-----------|------------|
| Language | Kotlin |
| UI Framework | Jetpack Compose |
| Design System | Material Design 3 |
| Architecture | MVVM |
| Database | Room (SQLite) |
| Async | Kotlin Coroutines & Flow |
| Navigation | Jetpack Navigation Compose |

## Project Structure

```
app/src/main/java/com/filemanager/
├── data/
│   ├── database/      # Room database, DAOs
│   ├── model/         # Data classes (FileItem, Bookmark, Tab)
│   └── repository/    # Data access layer
├── ui/
│   ├── components/    # Reusable UI components
│   ├── navigation/    # Navigation graph and routes
│   ├── screens/       # Main app screens
│   └── theme/         # Material theming
├── terminal/          # Terminal emulation
├── util/              # Utility classes
├── viewmodel/         # ViewModels for state management
├── FileManagerApp.kt  # Application class
└── MainActivity.kt    # Main entry point
```

## Building

### Prerequisites
- Android Studio Hedgehog (2023.1.1) or later
- JDK 17+
- Android SDK 34

### Build Steps

1. Clone the repository
```bash
git clone <repository-url>
cd FileManagerApp
```

2. Open in Android Studio

3. Sync Gradle dependencies

4. Build and run
```bash
./gradlew assembleDebug
```

Or use Android Studio's Run button.

## Permissions

The app requires the following permissions:

| Permission | Purpose | Android Version |
|------------|---------|-----------------|
| `MANAGE_EXTERNAL_STORAGE` | Full file system access | Android 11+ |
| `READ_EXTERNAL_STORAGE` | Read files | Android 10 |
| `WRITE_EXTERNAL_STORAGE` | Write files | Android 10 |

## Architecture

The app follows the **MVVM (Model-View-ViewModel)** architecture pattern:

- **Model**: Data classes and repositories
- **View**: Jetpack Compose UI screens
- **ViewModel**: State management with StateFlow

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for detailed architecture documentation.

## Key Features Implementation

### File Operations
- Copy/Move with progress tracking
- Recursive directory operations
- Conflict resolution dialogs

### Terminal
- Auto-detection of Termux or system shell
- Output buffering to prevent memory issues
- Support for control characters

### Bookmarks
- Persistent storage with Room database
- Quick access to favorite directories

## Contributing

1. Fork the repository
2. Create a feature branch (`git checkout -b feature/amazing-feature`)
3. Commit your changes (`git commit -m 'Add amazing feature'`)
4. Push to the branch (`git push origin feature/amazing-feature`)
5. Open a Pull Request

## License

*Add license information*

## Acknowledgments

- [Jetpack Compose](https://developer.android.com/jetpack/compose)
- [Material Design 3](https://m3.material.io/)
- [Room Database](https://developer.android.com/training/data-storage/room)
