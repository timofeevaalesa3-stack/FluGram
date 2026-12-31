# FluGram Android

Kotlin + Jetpack Compose Android client. GitHub Actions is configured to build a debug APK on every push to main and on manual workflow dispatch.

Run `gradle :app:assembleDebug` with JDK 17 and Android SDK 35.

Gift sending and purchases are demo UI only. Supabase authentication requires a project URL and anon/publishable key; never put a service-role key in the Android app.
