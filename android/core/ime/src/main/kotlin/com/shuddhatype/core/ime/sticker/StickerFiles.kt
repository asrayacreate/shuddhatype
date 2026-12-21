package com.shuddhatype.core.ime.sticker

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * Hands a word sticker to the chat app it was sent to. Its own class, so that it cannot clash
 * with a FileProvider some library declares. The manifest keeps it private: no app can ask for
 * a picture by itself; the keyboard lets one app read one picture at the moment it is sent.
 */
class StickerProvider : FileProvider()

/** Where a sticker lives for the short time between being drawn and being read by the chat app. */
object StickerFiles {
    const val MIME_PNG = "image/png"

    /** Inside the app's cache. The same folder is named in res/xml/sticker_paths.xml. */
    const val DIRECTORY = "stickers"

    private const val PREFIX = "sticker-"
    private const val SUFFIX = ".png"

    /**
     * Pictures kept besides the one being sent. A chat app may still be reading the last one or
     * two; anything older has been copied long ago, and a folder of every sticker anyone ever
     * sent would be a privacy problem waiting to be found.
     */
    const val KEEP_OLDER = 2

    /** A sticker is the user's own words as a picture: none is kept longer than this. */
    const val MAX_AGE_MILLIS = 60 * 60 * 1000L

    fun authority(packageName: String): String = "$packageName.stickers"

    /** True where a text box says it takes PNG pictures (by name, or as "any picture", "anything"). */
    fun takesPng(accepted: Array<String>?): Boolean =
        accepted.orEmpty().any { type -> ACCEPTING.any { it.equals(type.trim(), ignoreCase = true) } }

    private val ACCEPTING = listOf(MIME_PNG, "image/*", "*/*")

    /**
     * A new name for every sticker. Read access is given per address, so with one shared name an
     * app allowed to read one sticker could later read the next one, sent to somebody else.
     */
    fun nameFor(nowMillis: Long): String = "$PREFIX$nowMillis$SUFFIX"

    /**
     * Of the files found in the folder, the ones to delete: everything that is not a sticker,
     * every sticker older than [MAX_AGE_MILLIS], and all but the newest [keep].
     */
    fun stale(names: Collection<String>, nowMillis: Long, keep: Int = KEEP_OLDER): List<String> {
        val stamped = names.mapNotNull { name -> stampOf(name)?.let { name to it } }.sortedByDescending { it.second }
        val fresh = stamped.filter { nowMillis - it.second <= MAX_AGE_MILLIS }.take(keep.coerceAtLeast(0)).map { it.first }.toSet()
        return names.filter { it !in fresh }
    }

    private fun stampOf(name: String): Long? =
        if (name.startsWith(PREFIX) && name.endsWith(SUFFIX)) name.substring(PREFIX.length, name.length - SUFFIX.length).toLongOrNull() else null

    /**
     * Writes [bitmap] as a PNG and returns the address the chat app will be allowed to read.
     * Not for the main thread.
     *
     * @throws IOException when the picture cannot be written
     */
    fun write(context: Context, bitmap: Bitmap, nowMillis: Long = System.currentTimeMillis()): Uri {
        val folder = File(context.cacheDir, DIRECTORY)
        if (!folder.isDirectory && !folder.mkdirs()) throw IOException("No folder for stickers")
        clean(folder, nowMillis, KEEP_OLDER)
        val file = File(folder, nameFor(nowMillis))
        FileOutputStream(file).use { out ->
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, out)) throw IOException("The sticker could not be encoded")
        }
        return try {
            FileProvider.getUriForFile(context, authority(context.packageName), file)
        } catch (e: IllegalArgumentException) {
            throw IOException("The sticker folder is not shared", e)
        }
    }

    /** Deletes stickers that have outlived their use. Called when the keyboard starts. Not for the main thread. */
    fun sweep(context: Context, nowMillis: Long = System.currentTimeMillis()) {
        val folder = File(context.cacheDir, DIRECTORY)
        if (folder.isDirectory) clean(folder, nowMillis, KEEP_OLDER + 1)
    }

    private fun clean(folder: File, nowMillis: Long, keep: Int) {
        stale(folder.list()?.toList().orEmpty(), nowMillis, keep).forEach { File(folder, it).delete() }
    }

    /** PNG keeps every pixel; the number is ignored for it. */
    private const val PNG_QUALITY = 100
}

/** Small text rules of the sticker pad. */
object StickerText {
    /** The longest line a sticker is made of. Past this the words are a letter, not a sticker. */
    const val MAX_CHARS = 120
    const val CHIP_CHARS = 22
    const val PROMPT_CHARS = 34

    /** Stands on the chip of the user's own words when nothing in the look table fits them. */
    const val OWN_WORDS_MARK = "✍️"

    /**
     * A line can run to a hundred characters, and the whole of one in a chip would push every
     * greeting off the screen.
     */
    fun short(text: String, max: Int = CHIP_CHARS): String =
        if (text.length <= max) text else text.take(max - 1).trimEnd() + "…"

    /** The label of the chip for the user's own words. */
    fun ownChip(typed: String): String = StickerMaker.emojiFor(typed).ifEmpty { OWN_WORDS_MARK } + " " + short(typed)

    fun phraseChip(phrase: StickerMaker.Phrase): String = phrase.emoji + " " + phrase.text

    /**
     * The line the cursor stands on, from the text on either side of it: the words a sticker
     * is made of. Only that line, so a long message does not become one unreadable sticker.
     */
    fun lineAtCursor(before: CharSequence?, after: CharSequence?): String {
        val line = before?.toString().orEmpty().substringAfterLast('\n') + after?.toString().orEmpty().substringBefore('\n')
        return line.trim().take(MAX_CHARS).trimEnd()
    }
}
