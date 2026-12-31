# Gson y Firestore acceden a estos modelos por reflexión. Los nombres también
# forman parte del formato de los datos guardados en versiones anteriores.
-keep,allowoptimization class com.johang.audiocinemateca.data.model.** { *; }
-keep,allowoptimization class com.johang.audiocinemateca.data.remote.model.** { *; }
-keep,allowoptimization class com.johang.audiocinemateca.data.remote.VersionResponse { *; }
-keep,allowoptimization class com.johang.audiocinemateca.data.remote.ai.** { *; }

# Cachés de recomendaciones y ranking leídas por Gson.
-keep,allowoptimization class com.johang.audiocinemateca.data.repository.RecommendedItemReference { *; }
-keep,allowoptimization class com.johang.audiocinemateca.data.repository.RecommendationCachePayload { *; }
-keep,allowoptimization class com.johang.audiocinemateca.data.repository.Top10ItemReference { *; }
-keep,allowoptimization class com.johang.audiocinemateca.data.repository.GlobalRankingPayload { *; }

# El manifiesto de Cast identifica al proveedor por su nombre completo.
-keep,allowoptimization class com.johang.audiocinemateca.presentation.cast.CastOptionsProvider { public <init>(); }
