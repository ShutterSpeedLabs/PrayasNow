package app.shutterspeedlabs.prayasnow.data

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlin.reflect.KClass

private val gson = Gson()

/** Serialize any Kotlin object to JSON. */
fun toJson(any: Any?): String = gson.toJson(any)

/**
 * Deserialize JSON into a Map<String, Any?>. Handy for outbox payloads where the
 * concrete type isn't known at the call site.
 */
fun <T> fromJson(json: String, type: com.google.gson.reflect.TypeToken<T>): T =
    gson.fromJson(json, type.type)

/** Convenience: deserialize JSON into a Map<String, Any?>. */
fun fromJsonMap(json: String): Map<*, *>? =
    gson.fromJson(json, object : TypeToken<Map<String, Any?>>() {}.type)

/** Deserialize JSON into a specific reified class. */
@PublishedApi
internal fun <T> fromJsonWithClass(json: String, clazz: Class<T>): T? =
    gson.fromJson(json, clazz)

inline fun <reified T> fromJson(json: String): T? =
    fromJsonWithClass(json, T::class.java)
