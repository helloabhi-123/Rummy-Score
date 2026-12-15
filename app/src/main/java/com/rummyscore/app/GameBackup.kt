package com.rummyscore.app

import android.content.ContentResolver
import android.net.Uri
import android.util.JsonReader
import android.util.JsonToken
import android.util.JsonWriter
import com.rummyscore.domain.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.StringReader
import java.io.StringWriter
import java.io.IOException

internal object GameBackup {
    private const val MAX_BYTES = 4 * 1024 * 1024
    private const val MAX_ROUNDS = 20_000

    suspend fun write(resolver: ContentResolver, uri: Uri, game: Game) = withContext(Dispatchers.IO) {
        // Validate and encode before opening the destination, which can truncate it.
        val bytes = encode(game)
        val output = resolver.openOutputStream(uri, "wt") ?: throw IOException("Cannot open backup destination.")
        output.use { it.write(bytes) }
    }

    internal fun encode(game: Game): ByteArray {
        require(game.players.size in 2..6 && game.rounds.size <= MAX_ROUNDS &&
            game.reentries.size <= MAX_ROUNDS * 5) { "Game exceeds backup limits." }
        ScoringEngine.validateHistory(game, game.rounds)
        val playerIndexes = game.players.mapIndexed { index, player -> player.id to index }.toMap()
        require(playerIndexes.size == game.players.size) { "Invalid player identifiers." }
        val text = StringWriter()
        JsonWriter(text).use { writer ->
            writer.beginObject()
            writer.name("format").value("rummyscore-game")
            writer.name("version").value(if (game.reentries.isEmpty()) 1 else 2)
            writer.name("name").value(game.name)
            writer.name("gameFormat").value(game.format.name)
            writer.name("createdAt").value(game.createdAt)
            writer.name("completed").value(game.completed)
            writer.name("maxScore").value(game.maxScore)
            writer.name("rulesVersion").value(game.rulesVersion)
            writer.name("customPoolLimit")
            if (game.customPoolLimit == null) writer.nullValue() else writer.value(game.customPoolLimit)
            writer.name("players").beginArray()
            game.players.forEach { writer.value(it.name) }
            writer.endArray()
            writer.name("playerColors").beginArray()
            game.players.forEach { writer.value(it.color) }
            writer.endArray()
            writer.name("rounds").beginArray()
            game.rounds.forEach { round ->
                writer.beginObject()
                writer.name("winner").value(playerIndexes.getValue(round.winnerId))
                writer.name("scores").beginObject()
                round.scores.forEach { (id, points) -> writer.name(playerIndexes.getValue(id).toString()).value(points) }
                writer.endObject()
                writer.endObject()
            }
            writer.endArray()
            if (game.reentries.isNotEmpty()) {
                writer.name("reentries").beginArray()
                game.reentries.groupBy { it.afterRound }.toSortedMap().forEach { (round, entries) ->
                    writer.beginObject()
                    writer.name("afterRound").value(round)
                    writer.name("players").beginArray()
                    entries.forEach { entry ->
                        writer.beginObject()
                        writer.name("player").value(playerIndexes.getValue(entry.playerId))
                        writer.name("startingTotal").value(entry.startingTotal)
                        writer.endObject()
                    }
                    writer.endArray()
                    writer.endObject()
                }
                writer.endArray()
            }
            writer.endObject()
        }
        val bytes = text.toString().encodeToByteArray()
        require(bytes.size <= MAX_BYTES) { "Backup exceeds the 4 MB limit." }
        return bytes
    }

    suspend fun read(resolver: ContentResolver, uri: Uri): Game = withContext(Dispatchers.IO) {
        val bytes = checkNotNull(resolver.openInputStream(uri)).use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count == -1) break
                require(output.size() + count <= MAX_BYTES) { "Backup exceeds the 4 MB limit." }
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        }
        decode(bytes)
    }

    internal fun decode(bytes: ByteArray): Game = try {
        require(bytes.size <= MAX_BYTES)
        val file = JsonReader(StringReader(bytes.decodeToString(throwOnInvalidSequence = true))).use { reader ->
            val parsed = reader.readValue(0) as Map<*, *>
            require(reader.peek() == JsonToken.END_DOCUMENT)
            parsed
        }
        val version = file["version"]
        require(file["format"] == "rummyscore-game" && (version == 1L || version == 2L))
        val names = file["players"] as List<*>
        require(names.size in 2..6)
        val colors = file["playerColors"]?.let { it as List<*> }
        require(colors == null || colors.size == names.size)
        val players = names.mapIndexed { index, name ->
            val color = colors?.get(index)?.integer() ?: index
            require(color in 0..5)
            Player(index.toString(), name as String, color)
        }
        val entries = file["rounds"] as List<*>
        val rounds = entries.mapIndexed { index, raw ->
            val entry = raw as Map<*, *>
            val scores = entry["scores"] as Map<*, *>
            require(scores.size <= players.size)
            Round(index + 1, scores.entries.associate { (key, value) -> (key as String) to value.integer() },
                entry["winner"].integer().toString())
        }
        val reentries = if (version == 2L) {
            val records = file["reentries"] as List<*>
            require(records.isNotEmpty())
            var previousRound = 0
            records.flatMap { raw ->
                val group = raw as Map<*, *>
                val afterRound = group["afterRound"].integer()
                val entriesForRound = group["players"] as List<*>
                require(afterRound in (previousRound + 1)..rounds.size && entriesForRound.size in 1 until players.size)
                previousRound = afterRound
                entriesForRound.map { record ->
                    val entry = record as Map<*, *>
                    PoolReentry(players[entry["player"].integer()].id, afterRound, entry["startingTotal"].integer())
                }
            }
        } else {
            require("reentries" !in file)
            emptyList()
        }
        Game("", file["name"] as String, GameFormat.valueOf(file["gameFormat"] as String), players, rounds,
            file["createdAt"] as Long, file["completed"] as Boolean, file["maxScore"].integer(),
            file["customPoolLimit"]?.integer(), file["rulesVersion"].integer(), reentries)
    } catch (_: Exception) {
        throw IllegalArgumentException("Choose a valid RummyScore game backup (version 1 or 2).")
    }

    private fun Any?.integer(): Int {
        val value = this as Long
        require(value in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong())
        return value.toInt()
    }

    private fun JsonReader.readValue(depth: Int): Any? {
        require(depth <= 5)
        return when (peek()) {
            JsonToken.BEGIN_OBJECT -> {
                beginObject()
                val fields = mutableMapOf<String, Any?>()
                while (hasNext()) {
                    val name = nextName()
                    require(name !in fields && fields.size < 16)
                    fields[name] = readValue(depth + 1)
                }
                endObject()
                fields
            }
            JsonToken.BEGIN_ARRAY -> {
                beginArray()
                val values = mutableListOf<Any?>()
                while (hasNext()) {
                    require(values.size < MAX_ROUNDS)
                    values.add(readValue(depth + 1))
                }
                endArray()
                values
            }
            JsonToken.STRING -> nextString()
            JsonToken.NUMBER -> nextString().toLong()
            JsonToken.BOOLEAN -> nextBoolean()
            JsonToken.NULL -> { nextNull(); null }
            else -> error("Unexpected JSON value")
        }
    }
}
