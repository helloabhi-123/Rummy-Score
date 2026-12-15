package com.rummyscore.data

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "games")
data class GameEntity(@PrimaryKey val id: String, val name: String, val format: String, val createdAt: Long, val completed: Boolean, val maxScore: Int, val customPoolLimit: Int? = null, @ColumnInfo(defaultValue = "1") val rulesVersion: Int = 1)

@Entity(tableName = "players", foreignKeys = [ForeignKey(entity = GameEntity::class, parentColumns = ["id"], childColumns = ["gameId"], onDelete = ForeignKey.CASCADE)], indices = [Index("gameId")])
data class PlayerEntity(@PrimaryKey val id: String, val gameId: String, val name: String, val color: Int, val position: Int)

@Entity(tableName = "rounds", foreignKeys = [ForeignKey(entity = GameEntity::class, parentColumns = ["id"], childColumns = ["gameId"], onDelete = ForeignKey.CASCADE)], indices = [Index(value = ["gameId", "number"], unique = true)])
data class RoundEntity(@PrimaryKey val id: String, val gameId: String, val number: Int, val winnerId: String)

@Entity(tableName = "scores", primaryKeys = ["roundId", "playerId"], foreignKeys = [
    ForeignKey(entity = RoundEntity::class, parentColumns = ["id"], childColumns = ["roundId"], onDelete = ForeignKey.CASCADE),
    ForeignKey(entity = PlayerEntity::class, parentColumns = ["id"], childColumns = ["playerId"], onDelete = ForeignKey.CASCADE)
], indices = [Index("playerId")])
data class ScoreEntity(val roundId: String, val playerId: String, val points: Int)

@Entity(tableName = "pool_reentries", primaryKeys = ["roundId", "position"], foreignKeys = [
    ForeignKey(entity = RoundEntity::class, parentColumns = ["id"], childColumns = ["roundId"], onDelete = ForeignKey.CASCADE),
    ForeignKey(entity = PlayerEntity::class, parentColumns = ["id"], childColumns = ["playerId"], onDelete = ForeignKey.CASCADE)
], indices = [Index("playerId")])
data class PoolReentryEntity(val roundId: String, val position: Int, val playerId: String, val startingTotal: Int)

data class RoundWithScores(
    @Embedded val round: RoundEntity,
    @Relation(parentColumn = "id", entityColumn = "roundId") val scores: List<ScoreEntity>,
    @Relation(parentColumn = "id", entityColumn = "roundId") val reentries: List<PoolReentryEntity>
)
data class StoredGame(
    @Embedded val game: GameEntity,
    @Relation(parentColumn = "id", entityColumn = "gameId") val players: List<PlayerEntity>,
    @Relation(parentColumn = "id", entityColumn = "gameId", entity = RoundEntity::class) val rounds: List<RoundWithScores>
)
data class GameSummaryRow(
    val id: String, val name: String, val format: String, val createdAt: Long,
    val completed: Boolean, val playerCount: Int, val roundCount: Int
)

@Dao
interface GameDao {
    @Query("""SELECT g.id, g.name, g.format, g.createdAt, g.completed,
        (SELECT COUNT(*) FROM players p WHERE p.gameId = g.id) AS playerCount,
        (SELECT COUNT(*) FROM rounds r WHERE r.gameId = g.id) AS roundCount
        FROM games g ORDER BY g.createdAt DESC, g.id DESC""")
    fun observe(): Flow<List<GameSummaryRow>>
    @Transaction @Query("SELECT * FROM games WHERE id = :id") fun observeGame(id: String): Flow<StoredGame?>
    @Transaction @Query("SELECT * FROM games WHERE id = :id") suspend fun find(id: String): StoredGame?
    @Insert suspend fun insertGame(game: GameEntity)
    @Insert suspend fun insertPlayers(players: List<PlayerEntity>)
    @Insert suspend fun insertRound(round: RoundEntity)
    @Update suspend fun updateRound(round: RoundEntity)
    @Delete suspend fun deleteRound(round: RoundEntity)
    @Query("DELETE FROM scores WHERE roundId = :id") suspend fun deleteScores(id: String)
    @Insert suspend fun insertScores(scores: List<ScoreEntity>)
    @Insert suspend fun insertReentries(reentries: List<PoolReentryEntity>)
    @Query("UPDATE games SET completed = :completed WHERE id = :id") suspend fun setCompleted(id: String, completed: Boolean)
    @Query("DELETE FROM players WHERE gameId = :gameId AND id = :playerId") suspend fun removePlayer(gameId: String, playerId: String)
    @Query("DELETE FROM games WHERE id = :id") suspend fun delete(id: String)
    @Query("DELETE FROM games") suspend fun clear()
}
@Database(entities = [GameEntity::class, PlayerEntity::class, RoundEntity::class, ScoreEntity::class, PoolReentryEntity::class], version = 3, exportSchema = true)
abstract class RummyScoreDatabase : RoomDatabase() { abstract fun games(): GameDao }

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE games ADD COLUMN customPoolLimit INTEGER")
        db.execSQL("ALTER TABLE games ADD COLUMN rulesVersion INTEGER NOT NULL DEFAULT 1")
    }
}

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE pool_reentries (
                roundId TEXT NOT NULL, position INTEGER NOT NULL, playerId TEXT NOT NULL, startingTotal INTEGER NOT NULL,
                PRIMARY KEY (roundId, position),
                FOREIGN KEY (roundId) REFERENCES rounds (id) ON DELETE CASCADE,
                FOREIGN KEY (playerId) REFERENCES players (id) ON DELETE CASCADE
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX index_pool_reentries_playerId ON pool_reentries (playerId)")
    }
}
