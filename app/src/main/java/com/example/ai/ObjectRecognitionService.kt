package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.ar.DetectedObjectInfo
import com.example.ar.ScanMode
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "ObjectRecognitionSvc"

sealed interface RecognitionResult {
    data class Success(val objects: List<DetectedObjectInfo>) : RecognitionResult
    data class Error(val message: String) : RecognitionResult
}

/**
 * Identifies physical objects in a live camera frame using Firebase AI Logic (Gemini 3.8 Flash)
 * and returns structured French names plus normalized bounding boxes for 3D ARCore anchoring.
 */
class ObjectRecognitionService {

    private val responseSchema = Schema.obj(
        properties = mapOf(
            "objects" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "name" to Schema.string(
                            description = "Nom naturel et concis de l'objet en français (1 à 4 mots max, ex: 'Tasse en céramique', 'Clavier mécanique')."
                        ),
                        "category" to Schema.string(
                            description = "Catégorie courte en français (1 mot : Tech, Bureau, Cuisine, Mobilier, Déco, Nature, Quotidien, Outil, Livre, Audio)."
                        ),
                        "detail" to Schema.string(
                            description = "Courte description visuelle en français (8 mots max, ex: 'Mug blanc posé sur une table')."
                        ),
                        "confidence" to Schema.double(
                            description = "Indice de confiance entre 0.0 et 1.0."
                        ),
                        "ymin" to Schema.integer(
                            description = "Bord supérieur de la boîte englobante sur une échelle de 0 à 1000."
                        ),
                        "xmin" to Schema.integer(
                            description = "Bord gauche de la boîte englobante sur une échelle de 0 à 1000."
                        ),
                        "ymax" to Schema.integer(
                            description = "Bord inférieur de la boîte englobante sur une échelle de 0 à 1000."
                        ),
                        "xmax" to Schema.integer(
                            description = "Bord droit de la boîte englobante sur une échelle de 0 à 1000."
                        )
                    )
                ),
                description = "Liste des objets physiques détectés dans l'image."
            )
        )
    )

    private val model by lazy {
        val config = generationConfig {
            responseMimeType = "application/json"
            responseSchema = this@ObjectRecognitionService.responseSchema
            temperature = 0.2f
        }
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = config
        )
    }

    suspend fun identifyObjects(
        bitmap: Bitmap,
        scanMode: ScanMode,
        targetNormX: Float = 0.5f,
        targetNormY: Float = 0.5f
    ): RecognitionResult {
        val targetX1000 = (targetNormX * 1000f).toInt().coerceIn(0, 1000)
        val targetY1000 = (targetNormY * 1000f).toInt().coerceIn(0, 1000)

        val prompt = when (scanMode) {
            ScanMode.FOCUS -> """
                Tu es un moteur de vision par ordinateur pour une application de réalité augmentée.
                Identifie l'objet physique principal situé autour du point cible (x=$targetX1000, y=$targetY1000 sur une grille 0..1000).
                Retourne uniquement 1 objet (le plus central et précis au point cible) dans le tableau "objects".
                Ignore les murs vides, plafonds ou surfaces neutres sans objet distinct.
                Utilise un nom français clair, précis et naturel (1 à 4 mots) qui s'affichera sur une étiquette 3D au-dessus de l'objet.
                Fournis les coordonnées exactes de sa boîte englobante (ymin, xmin, ymax, xmax) entre 0 et 1000.
            """.trimIndent()

            ScanMode.SCENE -> """
                Tu es un moteur de vision par ordinateur pour une application de réalité augmentée.
                Identifie jusqu'à 5 objets physiques distincts et bien visibles dans cette scène.
                Ignore les murs, le sol, le plafond ou les zones floues.
                Pour chaque objet, donne un nom français concis et naturel (1 à 4 mots), sa catégorie, un court détail visuel, et sa boîte englobante précise (ymin, xmin, ymax, xmax entre 0 et 1000).
            """.trimIndent()
        }

        return try {
            val response = withTimeout(35_000L) {
                model.generateContent(
                    content {
                        image(bitmap)
                        text(prompt)
                    }
                )
            }
            val jsonText = response.text
            if (jsonText.isNullOrBlank()) {
                return RecognitionResult.Error("Réponse vide du service de reconnaissance.")
            }
            val parsed = parseObjectsJson(jsonText)
            RecognitionResult.Success(parsed)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Object recognition timed out", e)
            RecognitionResult.Error("L'analyse a expiré (35s). Vérifiez votre connexion ou réessayez.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI object recognition failed", e)
            val baseMsg = e.localizedMessage ?: "Erreur lors de l'analyse de l'image."
            val displayMsg = if (baseMsg.contains("App Check", ignoreCase = true) ||
                baseMsg.contains("403", ignoreCase = true)
            ) {
                "$baseMsg [$appCheckDiagnosticStatus]"
            } else {
                baseMsg
            }
            RecognitionResult.Error(displayMsg)
        }
    }

    private fun parseObjectsJson(rawJson: String): List<DetectedObjectInfo> {
        val root = JSONObject(rawJson)
        val arr = root.optJSONArray("objects") ?: return emptyList()
        val results = mutableListOf<DetectedObjectInfo>()

        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val name = obj.optString("name", "").trim()
            if (name.isEmpty()) continue

            val category = obj.optString("category", "Objet").trim().ifEmpty { "Objet" }
            val detail = obj.optString("detail", "").trim()
            val confidence = obj.optDouble("confidence", 0.85).toFloat().coerceIn(0f, 1f)

            val yMin = (obj.optInt("ymin", 350) / 1000f).coerceIn(0.02f, 0.98f)
            val xMin = (obj.optInt("xmin", 350) / 1000f).coerceIn(0.02f, 0.98f)
            val yMax = (obj.optInt("ymax", 650) / 1000f).coerceIn(yMin + 0.02f, 0.99f)
            val xMax = (obj.optInt("xmax", 650) / 1000f).coerceIn(xMin + 0.02f, 0.99f)

            val centerX = ((xMin + xMax) * 0.5f).coerceIn(0.06f, 0.94f)
            val centerY = ((yMin + yMax) * 0.5f).coerceIn(0.06f, 0.94f)

            results.add(
                DetectedObjectInfo(
                    name = name,
                    category = category,
                    detail = detail,
                    confidence = confidence,
                    centerX = centerX,
                    centerY = centerY,
                    boxTop = yMin,
                    boxLeft = xMin,
                    boxBottom = yMax,
                    boxRight = xMax
                )
            )
        }
        return results
    }
}
