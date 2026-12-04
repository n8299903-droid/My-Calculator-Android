# Native Android calculator rebuild

This branch contains the native Android calculator prototype.

## Features
- Offline arithmetic keypad with a safe expression parser.
- Hidden AI panel unlocked by entering `14 + 88 =`.
- One AI provider: OpenRouter's `openrouter/free` router for text questions and selected-photo analysis. It automatically chooses an available free model that supports the request.
- No OpenAI/GPT API calls and no Gemini API calls.
- The user enters their own OpenRouter API key in the app. The key is not committed to this repository or bundled into the APK, and this prototype does not persist it after the app closes.
- Android photo picker; selected image is resized before upload.

## Free-tier limits
OpenRouter free models have request limits and availability can change. The router may choose different free models over time; a specific Qwen model is not guaranteed. No API provider can be promised to be unlimited or permanently free.

Create a free key at https://openrouter.ai/keys and enter it in the AI panel.

## Build
GitHub Actions workflow `Native Android APK` builds a debug APK and uploads `calculator-native-debug-apk`.

## Important
CI build success is not the same as a verified launch on the user's Samsung device. Test the APK on-device before calling it stable. API requests send the entered prompt and, when selected, the chosen image to OpenRouter.
