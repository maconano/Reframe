package com.reframe.player.data.db

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.reframe.player.data.model.FrameAnalysis
import com.reframe.player.data.model.LocalModelResult
import com.reframe.player.data.model.PlaybackProgress
import com.reframe.player.data.model.WatchSession
import com.reframe.player.domain.ContentBounds
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "analysis")
data class AnalysisEntity(
    @PrimaryKey val videoKey: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val frameAspect: Float,
    val confidence: Float,
    val validFrames: Int,
    val totalFrames: Int,
    val updatedAtMs: Long,
    @ColumnInfo(defaultValue = "0") val failed: Boolean = false,
) {
    fun toModel(): FrameAnalysis = FrameAnalysis(
        bounds = ContentBounds(left, top, right, bottom),
        frameAspect = frameAspect,
        confidence = confidence,
        validFrames = validFrames,
        totalFrames = totalFrames,
        updatedAtMs = updatedAtMs,
        failed = failed,
    )

    companion object {
        fun from(videoKey: String, analysis: FrameAnalysis): AnalysisEntity = AnalysisEntity(
            videoKey = videoKey,
            left = analysis.bounds.left,
            top = analysis.bounds.top,
            right = analysis.bounds.right,
            bottom = analysis.bounds.bottom,
            frameAspect = analysis.frameAspect,
            confidence = analysis.confidence,
            validFrames = analysis.validFrames,
            totalFrames = analysis.totalFrames,
            updatedAtMs = analysis.updatedAtMs,
            failed = analysis.failed,
        )
    }
}

@Entity(tableName = "progress")
data class ProgressEntity(
    @PrimaryKey val videoKey: String,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAtMs: Long,
) {
    fun toModel(): PlaybackProgress = PlaybackProgress(videoKey, positionMs, durationMs, updatedAtMs)
}

@Entity(tableName = "watch_sessions")
data class WatchSessionEntity(
    @PrimaryKey val id: String,
    val videoKey: String,
    val videoTitle: String,
    val startedAtMs: Long,
    val endedAtMs: Long,
    val watchedMs: Long,
    val videoDurationMs: Long,
    val wasReframed: Boolean,
    val layoutMode: String,
) {
    fun toModel(): WatchSession = WatchSession(
        id = id,
        videoKey = videoKey,
        videoTitle = videoTitle,
        startedAtMs = startedAtMs,
        endedAtMs = endedAtMs,
        watchedMs = watchedMs,
        videoDurationMs = videoDurationMs,
        wasReframed = wasReframed,
        layoutMode = layoutMode,
    )

    companion object {
        fun from(session: WatchSession): WatchSessionEntity = WatchSessionEntity(
            id = session.id,
            videoKey = session.videoKey,
            videoTitle = session.videoTitle,
            startedAtMs = session.startedAtMs,
            endedAtMs = session.endedAtMs,
            watchedMs = session.watchedMs,
            videoDurationMs = session.videoDurationMs,
            wasReframed = session.wasReframed,
            layoutMode = session.layoutMode,
        )
    }
}

@Entity(tableName = "local_models")
data class LocalModelEntity(
    @PrimaryKey val videoKey: String,
    val enhancementScanned: Boolean,
    val enhancementEligible: Boolean,
    val sourceWidth: Int,
    val sourceHeight: Int,
    val qualityScore: Float,
    val trackScanned: Boolean,
    val trackFound: Boolean,
    val trackPoints: String,
    val updatedAtMs: Long,
) {
    fun toModel(): LocalModelResult = LocalModelResult(
        videoKey = videoKey,
        enhancementScanned = enhancementScanned,
        enhancementEligible = enhancementEligible,
        sourceWidth = sourceWidth,
        sourceHeight = sourceHeight,
        qualityScore = qualityScore,
        trackScanned = trackScanned,
        trackFound = trackFound,
        trackPoints = LocalModelResult.decodeTrack(trackPoints),
        updatedAtMs = updatedAtMs,
    )

    companion object {
        fun from(result: LocalModelResult): LocalModelEntity = LocalModelEntity(
            videoKey = result.videoKey,
            enhancementScanned = result.enhancementScanned,
            enhancementEligible = result.enhancementEligible,
            sourceWidth = result.sourceWidth,
            sourceHeight = result.sourceHeight,
            qualityScore = result.qualityScore,
            trackScanned = result.trackScanned,
            trackFound = result.trackFound,
            trackPoints = LocalModelResult.encodeTrack(result.trackPoints),
            updatedAtMs = result.updatedAtMs,
        )
    }
}

@Dao
interface LocalModelDao {
    @Query("SELECT * FROM local_models")
    fun observeAll(): Flow<List<LocalModelEntity>>

    @Query("SELECT * FROM local_models WHERE videoKey = :key LIMIT 1")
    suspend fun find(key: String): LocalModelEntity?

    @Upsert
    suspend fun upsert(entity: LocalModelEntity)

    @Query("DELETE FROM local_models WHERE videoKey = :key")
    suspend fun delete(key: String)

    @Query("DELETE FROM local_models")
    suspend fun clear()

    /** Invalidates cached person-follow tracks (used when the tracker model is upgraded). */
    @Query("UPDATE local_models SET trackScanned = 0, trackFound = 0, trackPoints = ''")
    suspend fun resetTrack()
}

@Dao
interface AnalysisDao {
    @Query("SELECT * FROM analysis")
    fun observeAll(): Flow<List<AnalysisEntity>>

    @Query("SELECT * FROM analysis WHERE videoKey = :key LIMIT 1")
    suspend fun find(key: String): AnalysisEntity?

    @Upsert
    suspend fun upsert(entity: AnalysisEntity)

    @Query("DELETE FROM analysis WHERE videoKey = :key")
    suspend fun delete(key: String)

    @Query("DELETE FROM analysis")
    suspend fun clear()
}

@Dao
interface ProgressDao {
    @Query("SELECT * FROM progress ORDER BY updatedAtMs DESC")
    fun observeAll(): Flow<List<ProgressEntity>>

    @Query("SELECT * FROM progress WHERE videoKey = :key LIMIT 1")
    suspend fun find(key: String): ProgressEntity?

    @Upsert
    suspend fun upsert(entity: ProgressEntity)

    @Query("DELETE FROM progress WHERE videoKey = :key")
    suspend fun delete(key: String)
}

@Dao
interface WatchSessionDao {
    @Query("SELECT * FROM watch_sessions ORDER BY startedAtMs DESC")
    fun observeAll(): Flow<List<WatchSessionEntity>>

    @Upsert
    suspend fun upsert(entity: WatchSessionEntity)

    @Query("DELETE FROM watch_sessions WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM watch_sessions")
    suspend fun clear()
}

@Database(
    entities = [AnalysisEntity::class, ProgressEntity::class, WatchSessionEntity::class, LocalModelEntity::class],
    version = 4,
    exportSchema = false,
)
abstract class ReframeDatabase : RoomDatabase() {
    abstract fun analysisDao(): AnalysisDao
    abstract fun progressDao(): ProgressDao
    abstract fun watchSessionDao(): WatchSessionDao
    abstract fun localModelDao(): LocalModelDao

    companion object {
        /** Adds the watch-history table without touching the cached analyses or progress. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `watch_sessions` (
                        `id` TEXT NOT NULL,
                        `videoKey` TEXT NOT NULL,
                        `videoTitle` TEXT NOT NULL,
                        `startedAtMs` INTEGER NOT NULL,
                        `endedAtMs` INTEGER NOT NULL,
                        `watchedMs` INTEGER NOT NULL,
                        `videoDurationMs` INTEGER NOT NULL,
                        `wasReframed` INTEGER NOT NULL,
                        `layoutMode` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
            }
        }

        /** Remembers analyses that could not decode any frame, so they stop showing as pending. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `analysis` ADD COLUMN `failed` INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** Adds the on-device local-model result table (quality enhancement + person follow). */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `local_models` (
                        `videoKey` TEXT NOT NULL,
                        `enhancementScanned` INTEGER NOT NULL,
                        `enhancementEligible` INTEGER NOT NULL,
                        `sourceWidth` INTEGER NOT NULL,
                        `sourceHeight` INTEGER NOT NULL,
                        `qualityScore` REAL NOT NULL,
                        `trackScanned` INTEGER NOT NULL,
                        `trackFound` INTEGER NOT NULL,
                        `trackPoints` TEXT NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`videoKey`)
                    )
                    """.trimIndent(),
                )
            }
        }

        fun build(context: Context): ReframeDatabase = Room.databaseBuilder(
            context.applicationContext,
            ReframeDatabase::class.java,
            "reframe.db",
        )
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()
    }
}
