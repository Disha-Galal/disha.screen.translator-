# Third-party notices

The proposed Disha license applies only to original work. Upstream copyrights, terms, bundled notices and attribution requirements remain in force.

| Component | Version | Upstream |
|---|---|---|
| Google ML Kit Latin Text Recognition, Language ID, Translate | 16.0.1, 17.0.6, 17.0.3 | [ML Kit terms](https://developers.google.com/ml-kit/terms) and [translation attribution](https://developers.google.com/ml-kit/language/translation/translation-terms) |
| Google Gemini Developer API | optional remote service | [Terms](https://ai.google.dev/gemini-api/terms) |
| Kotlin standard library and coroutines Android / Play Services | 2.1.20 and 1.9.0 | JetBrains · [Kotlin](https://github.com/JetBrains/kotlin) and [coroutines](https://github.com/Kotlin/kotlinx.coroutines), Apache 2.0 |
| OkHttp | 4.12.0 | Square · [Apache 2.0](https://github.com/square/okhttp/blob/master/LICENSE.txt) |
| AndroidX, Okio and Google Play services dependencies | resolved by Gradle | [AndroidX](https://source.android.com/docs/setup/about/licenses), [Okio](https://github.com/square/okio), [Google](https://developers.google.com/android/guides/overview) |

Build and test tools include Gradle Wrapper 8.11.1, Android Gradle Plugin 8.9.2, JUnit 4.13.2, Robolectric 4.14.1 and JSON-java 20240303. Their licenses are independent of the application. Retain the Wrapper notices and [Apache license](APACHE-2.0.txt).

Before publishing, review all runtime artifacts using `./gradlew :app:dependencies --configuration releaseRuntimeClasspath`. Confirm Google attribution and any required in-app notices, including for downloaded models. This inventory is not a redistribution clearance.
