package cn.ppps.forwarder.utils

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.ByteArrayInputStream
import java.io.ObjectInputStream
import java.io.ObjectStreamClass
import java.net.URLDecoder

/**
 * Versioned, typed and allow-listed settings used by local backup files.
 *
 * The old implementation serialized the complete SharedPreferences map.  That
 * leaked token caches and made restore depend on Java deserialization.  The
 * codec deliberately knows only the settings that are part of the portable
 * forwarding configuration.
 */
object BackupSettingsCodec {
    private const val SCHEMA = 1
    private const val MAX_BYTES = 256 * 1024
    private const val MAX_STRING_LENGTH = 64 * 1024

    enum class ValueType { BOOLEAN, INT, STRING }

    val allowedTypes: Map<String, ValueType> = linkedMapOf(
        AUTO_CHECK_UPDATE to ValueType.BOOLEAN,
        JOIN_PREVIEW_PROGRAM to ValueType.BOOLEAN,
        SP_ENABLE_SMS to ValueType.BOOLEAN,
        SP_ENABLE_PHONE to ValueType.BOOLEAN,
        SP_ENABLE_CALL_TYPE_1 to ValueType.BOOLEAN,
        SP_ENABLE_CALL_TYPE_2 to ValueType.BOOLEAN,
        SP_ENABLE_CALL_TYPE_3 to ValueType.BOOLEAN,
        SP_ENABLE_CALL_TYPE_4 to ValueType.BOOLEAN,
        SP_ENABLE_CALL_TYPE_5 to ValueType.BOOLEAN,
        SP_ENABLE_CALL_TYPE_6 to ValueType.BOOLEAN,
        SP_ENABLE_APP_NOTIFY to ValueType.BOOLEAN,
        SP_ENABLE_CANCEL_APP_NOTIFY to ValueType.BOOLEAN,
        SP_ENABLE_NOT_USER_PRESENT to ValueType.BOOLEAN,
        SP_ENABLE_EXCLUDE_FROM_RECENTS to ValueType.BOOLEAN,
        SP_REQUEST_RETRY_TIMES to ValueType.INT,
        SP_REQUEST_DELAY_TIME to ValueType.INT,
        SP_REQUEST_TIMEOUT to ValueType.INT,
        SP_NOTIFY_CONTENT to ValueType.STRING,
        SP_ENABLE_SMS_TEMPLATE to ValueType.BOOLEAN,
        SP_SMS_TEMPLATE to ValueType.STRING,
    )

    fun encode(values: Map<String, Any?>): String {
        val root = JsonObject()
        root.addProperty("schema", SCHEMA)
        val output = JsonObject()
        for ((key, type) in allowedTypes) {
            val value = values[key] ?: continue
            when (type) {
                ValueType.BOOLEAN -> require(value is Boolean) { "invalid type for $key" }
                ValueType.INT -> require(value is Int) { "invalid type for $key" }
                ValueType.STRING -> {
                    require(value is String) { "invalid type for $key" }
                    require(value.length <= MAX_STRING_LENGTH) { "value too long for $key" }
                }
            }
            if (type == ValueType.BOOLEAN) output.addProperty(key, value as Boolean)
            if (type == ValueType.INT) output.addProperty(key, value as Int)
            if (type == ValueType.STRING) output.addProperty(key, value as String)
        }
        root.add("values", output)
        return root.toString()
    }

    /** Decode both the new JSON format and the bounded legacy preference blob. */
    fun decode(data: String): Map<String, Any> {
        require(data.isNotBlank()) { "backup settings are empty" }
        require(data.length <= MAX_BYTES) { "backup settings are too large" }
        return if (data.trimStart().startsWith("{")) decodeJson(data) else decodeLegacy(data)
    }

    private fun decodeJson(data: String): Map<String, Any> {
        val root = JsonParser().parse(data)
        require(root.isJsonObject) { "backup settings must be an object" }
        val schema = root.asJsonObject.get("schema")
        require(schema != null && schema.isJsonPrimitive && schema.asInt == SCHEMA) { "unsupported settings schema" }
        val values = root.asJsonObject.get("values")
        require(values != null && values.isJsonObject) { "backup settings values are missing" }
        return decodeValues(values.asJsonObject)
    }

    private fun decodeValues(values: JsonObject): Map<String, Any> {
        val output = linkedMapOf<String, Any>()
        for ((key, type) in allowedTypes) {
            val element = values.get(key) ?: continue
            output[key] = parseValue(key, type, element)
        }
        return output
    }

    private fun parseValue(key: String, type: ValueType, element: JsonElement): Any {
        require(element.isJsonPrimitive && !element.isJsonNull) { "invalid value for $key" }
        val primitive = element.asJsonPrimitive
        return when (type) {
            ValueType.BOOLEAN -> {
                require(primitive.isBoolean) { "invalid boolean for $key" }
                primitive.asBoolean
            }
            ValueType.INT -> {
                require(primitive.isNumber && primitive.asString.matches(Regex("-?\\d+"))) { "invalid integer for $key" }
                val value = primitive.asString.toLongOrNull() ?: throw IllegalArgumentException("invalid integer for $key")
                when (key) {
                    SP_REQUEST_RETRY_TIMES -> require(value in 0..10) { "retry count out of range" }
                    SP_REQUEST_DELAY_TIME, SP_REQUEST_TIMEOUT -> require(value in 1..60) { "request timeout out of range" }
                }
                require(value in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong()) { "integer out of range for $key" }
                value.toInt()
            }
            ValueType.STRING -> {
                require(primitive.isString) { "invalid string for $key" }
                primitive.asString.also { require(it.length <= MAX_STRING_LENGTH) { "value too long for $key" } }
            }
        }
    }

    private fun decodeLegacy(data: String): Map<String, Any> {
        val decoded = URLDecoder.decode(data, "UTF-8")
        require(decoded.length <= MAX_BYTES) { "legacy backup settings are too large" }
        val objectInput = SafeObjectInputStream(decoded.toByteArray(Charsets.ISO_8859_1))
        val value = objectInput.use { it.readObject() }
        require(value is Map<*, *>) { "legacy backup settings are not a map" }
        val json = JsonObject()
        for ((key, raw) in value) {
            if (key !is String || key !in allowedTypes || raw == null) continue
            when (allowedTypes[key]) {
                ValueType.BOOLEAN -> if (raw is Boolean) json.addProperty(key, raw)
                ValueType.INT -> if (raw is Number && raw.toDouble() % 1.0 == 0.0) json.addProperty(key, raw.toLong())
                ValueType.STRING -> if (raw is String) json.addProperty(key, raw)
                null -> Unit
            }
        }
        return decodeValues(json)
    }

    private class SafeObjectInputStream(bytes: ByteArray) : ObjectInputStream(ByteArrayInputStream(bytes)) {
        override fun resolveClass(desc: ObjectStreamClass): Class<*> {
            return when (desc.name) {
                "java.util.HashMap", "java.util.LinkedHashMap", "java.lang.String", "java.lang.Boolean",
                "java.lang.Integer", "java.lang.Long", "java.lang.Float",
                "java.lang.Double", "java.lang.Short", "java.lang.Byte" -> super.resolveClass(desc)
                else -> throw SecurityException("unsupported legacy preference type")
            }
        }

        override fun resolveProxyClass(interfaces: Array<out String>): Class<*> =
            throw SecurityException("proxy classes are not allowed")
    }
}
