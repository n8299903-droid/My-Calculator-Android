# Native Android calculator rebuild

This branch starts a native Android implementation to replace the Kivy UI that crashed on the Samsung Mali RenderThread.

## Features in this first native build
- Offline arithmetic keypad with a small safe expression parser.
- Gemini 3.5 Flash Lite (`gemini-3.5-flash-lite`) for text and selected-photo math help.
- OpenAI Responses API text explanations using `gpt-4.1-mini` (requires a separate OpenAI API key and API billing).
- API keys are entered in the app and are not committed into the repository or bundled into the APK. This prototype does not persist keys after closing the app.
- Android photo picker; selected image is resized before upload.

## Build
GitHub Actions workflow `Native Android APK` builds a debug APK and uploads `calculator-native-debug-apk`.

## Important
This is an initial native prototype. CI build success is not the same as a verified launch on the user's Samsung device. Test the APK on-device before calling it stable. API requests send the entered prompt and, when selected, the chosen image to the selected provider.
