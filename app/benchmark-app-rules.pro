# The instrumented-test APK shares these libraries with the benchmark APK.
# Keep their classes and signatures available to AndroidJUnitRunner and Compose Test.
-keep,allowoptimization class androidx.tracing.Trace { *; }
-keep,allowoptimization class kotlin.** { *; }
-keep,allowoptimization class kotlinx.coroutines.** { *; }
-keep,allowoptimization class androidx.activity.** { *; }
-keep,allowoptimization class androidx.lifecycle.** { *; }
-keep,allowoptimization class androidx.compose.runtime.** { *; }
-keep,allowoptimization class androidx.compose.ui.** { *; }
