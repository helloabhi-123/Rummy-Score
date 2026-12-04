# The Error Prone annotation references a Java compiler model type absent on Android.
-dontwarn javax.lang.model.element.Modifier

# The instrumentation runner discovers this suite and its methods through reflection.
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-keep class com.rummyscore.app.GameFlowTest { *; }
