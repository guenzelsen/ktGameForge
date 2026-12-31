package io.github.guenzelsen.ktGameForge.document

import com.google.gson.Gson
import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonDeserializer
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonSerializationContext
import com.google.gson.JsonSerializer
import io.github.guenzelsen.ktGameForge.scene.ComponentFile
import java.lang.reflect.Type

/** Reads and writes each component as its type plus the settings that type uses. */
object ComponentFileCodec : JsonSerializer<ComponentFile>, JsonDeserializer<ComponentFile> {
    private const val SETTINGS = "settings"
    private const val TYPE = "type"
    private val plain = Gson()

    override fun serialize(
        src: ComponentFile,
        typeOfSrc: Type,
        context: JsonSerializationContext,
    ): JsonElement {
        val properties = plain.toJsonTree(src).asJsonObject
        val settings = JsonObject()
        ComponentProperties.keys(src.type).forEach { key -> settings.add(key, properties.get(key)?.deepCopy()) }
        if (src.custom.isEmpty()) settings.remove(ComponentProperties.CUSTOM)
        return JsonObject().also {
            it.addProperty(TYPE, src.type)
            it.add(SETTINGS, settings)
        }
    }

    override fun deserialize(
        json: JsonElement,
        typeOfT: Type,
        context: JsonDeserializationContext,
    ): ComponentFile {
        if (!json.isJsonObject) throw JsonParseException("Component must be an object")
        val objectValue = json.asJsonObject
        val type = objectValue.get(TYPE)?.asString ?: throw JsonParseException("Component type is missing")
        val settings = objectValue.get(SETTINGS)
        if (settings == null || !settings.isJsonObject) throw JsonParseException("Component settings must be an object")
        val result = JsonObject()
        result.addProperty(TYPE, type)
        settings.asJsonObject.entrySet().forEach { (key, value) ->
            if (key !in ComponentProperties.keys(type)) throw JsonParseException("Unknown $type setting '$key'")
            result.add(key, value.deepCopy())
        }
        return plain.fromJson(result, ComponentFile::class.java)
    }
}
