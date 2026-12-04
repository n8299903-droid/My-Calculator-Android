# Native Android calculator rebuild

This branch contains the native Android calculator.

## Features
- Offline arithmetic keypad with a safe expression parser.
- Hidden AI panel unlocked by entering `14 + 88 =`.
- AI provider: DeepSeek API, model ID `deepseek-flash` (DeepSeek V4.1 Flash).
- Android photo picker and image upload support in the AI request.
- No OpenAI, Gemini, or OpenRouter API calls.
- User enters their own DeepSeek API key in the app. The key is not committed to this repository or bundled into the APK, and this prototype keeps it in memory only until the app closes.

## API configuration
- Endpoint: `https://api.deepseek.com/chat/completions`
- Model: `deepseek-flash`
- Authentication: `Authorization: Bearer <your-api-key>`

The endpoint above is the official DeepSeek API. If a third-party marketplace seller supplied a different gateway URL or a reseller-specific key, this build will not necessarily work with it. Confirm the seller's exact API base URL before using a reseller-issued key. Never publish your key or send it in chat.

## Build
GitHub Actions workflow `Native Android APK` builds a debug APK and uploads `calculator-native-debug-apk`.

## Important
CI build success is not the same as a verified launch on the user's Samsung device. Test the APK on-device before calling it stable. API requests send the entered prompt and, when selected, the chosen image to DeepSeek.
