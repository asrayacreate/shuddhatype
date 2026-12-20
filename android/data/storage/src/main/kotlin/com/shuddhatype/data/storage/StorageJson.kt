package com.shuddhatype.data.storage

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import java.io.InputStream
import java.io.OutputStream

/** One JSON configuration for every storage file. */
internal val StorageJson: Json = Json {
    // A newer version of the app may have written fields this version does not know.
    ignoreUnknownKeys = true
    // Every value is written out, so a file can be read without knowing the defaults.
    encodeDefaults = true
}

/**
 * Reads and writes one storage file as JSON. An unreadable file is reported as corrupted, and
 * the store then starts again from [defaultValue] instead of crashing the keyboard.
 */
internal class JsonFileSerializer<T>(
    private val serializer: KSerializer<T>,
    override val defaultValue: T,
) : Serializer<T> {

    override suspend fun readFrom(input: InputStream): T {
        val text = input.readBytes().decodeToString()
        if (text.isBlank()) return defaultValue
        try {
            return StorageJson.decodeFromString(serializer, text)
        } catch (e: IllegalArgumentException) {
            // SerializationException is an IllegalArgumentException. The message is not reused:
            // it can quote file content.
            throw CorruptionException("Storage file is not readable")
        }
    }

    override suspend fun writeTo(t: T, output: OutputStream) {
        output.write(StorageJson.encodeToString(serializer, t).encodeToByteArray())
    }
}
