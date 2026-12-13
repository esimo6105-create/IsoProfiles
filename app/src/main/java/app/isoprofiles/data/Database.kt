package app.isoprofiles.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import app.isoprofiles.model.NetworkMode
import app.isoprofiles.model.Profile
import app.isoprofiles.model.ProxyConfig
import app.isoprofiles.model.ProxyType
import app.isoprofiles.model.RotationPolicy
import app.isoprofiles.model.SessionMode
import kotlinx.coroutines.flow.Flow
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Entity(tableName = "profiles", indices = [Index(value = ["webProfileName"], unique = true)])
data class ProfileEntity(
    @PrimaryKey val id: String,
    val name: String,
    val notes: String,
    val webProfileName: String,
    val sessionMode: String,
    val rotationPolicy: String,
    val networkMode: String,
    val proxyType: String?,
    val proxyHost: String?,
    val proxyPort: Int?,
    val proxyUser: String?,
    val proxyPass: String?,
    val blockWebRtc: Boolean,
    val languagesOverride: String,
    val manualCountry: String,
    val manualTimezone: String,
    val homeUrl: String,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "fingerprints",
    foreignKeys = [ForeignKey(
        entity = ProfileEntity::class, parentColumns = ["id"],
        childColumns = ["profileId"], onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("profileId")]
)
data class FingerprintEntity(
    @PrimaryKey val id: String,
    val profileId: String,
    val seed: Long,
    val configJson: String,
    val isCurrent: Boolean,
    val createdAt: Long,
)

@Entity(tableName = "audit_log")
data class AuditEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ts: Long,
    val action: String,
    val entityId: String?,
    val code: String?,
)

@Dao
interface ProfileDao {
    @Query("SELECT * FROM profiles ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<ProfileEntity>>

    @Query("SELECT * FROM profiles WHERE id = :id")
    suspend fun get(id: String): ProfileEntity?

    @Upsert
    suspend fun upsert(e: ProfileEntity)

    @Query("DELETE FROM profiles WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
abstract class FingerprintDao {
    @Query("SELECT * FROM fingerprints WHERE profileId = :pid AND isCurrent = 1 LIMIT 1")
    abstract suspend fun current(pid: String): FingerprintEntity?

    @Query("SELECT * FROM fingerprints WHERE profileId = :pid ORDER BY createdAt DESC")
    abstract suspend fun history(pid: String): List<FingerprintEntity>

    @Query("UPDATE fingerprints SET isCurrent = 0 WHERE profileId = :pid")
    abstract suspend fun clearCurrent(pid: String)

    @Insert
    abstract suspend fun insert(e: FingerprintEntity)

    @Transaction
    open suspend fun makeCurrent(e: FingerprintEntity) {
        clearCurrent(e.profileId)
        insert(e)
    }
}

@Dao
interface AuditDao {
    @Insert
    suspend fun insert(e: AuditEntity)

    @Query("SELECT * FROM audit_log ORDER BY ts DESC LIMIT :n")
    suspend fun latest(n: Int): List<AuditEntity>

    @Query("DELETE FROM audit_log WHERE ts < :before")
    suspend fun prune(before: Long)
}

@Database(
    entities = [ProfileEntity::class, FingerprintEntity::class, AuditEntity::class],
    version = 1,
    exportSchema = true
)
abstract class AppDb : RoomDatabase() {
    abstract fun profiles(): ProfileDao
    abstract fun fingerprints(): FingerprintDao
    abstract fun audit(): AuditDao
}

fun buildDb(ctx: Context, passphrase: ByteArray): AppDb {
    System.loadLibrary("sqlcipher")   // تحقق من هذا الاستدعاء ومن اسم الحزمة في إصدار SQLCipher المستخدم
    return Room.databaseBuilder(ctx, AppDb::class.java, "iso.db")
        .openHelperFactory(SupportOpenHelperFactory(passphrase))
        .build()
}

fun ProfileEntity.toDomain(): Profile {
    val t = proxyType
    val h = proxyHost
    val p = proxyPort
    val px = if (t != null && h != null && p != null)
        ProxyConfig(ProxyType.valueOf(t), h, p, proxyUser, proxyPass) else null
    return Profile(
        id = id, name = name, notes = notes, webProfileName = webProfileName,
        sessionMode = SessionMode.valueOf(sessionMode),
        rotationPolicy = RotationPolicy.valueOf(rotationPolicy),
        networkMode = NetworkMode.valueOf(networkMode),
        proxy = px, blockWebRtc = blockWebRtc, languagesOverride = languagesOverride,
        manualCountry = manualCountry, manualTimezone = manualTimezone, homeUrl = homeUrl,
        createdAt = createdAt, updatedAt = updatedAt,
    )
}

fun Profile.toEntity() = ProfileEntity(
    id = id, name = name, notes = notes, webProfileName = webProfileName,
    sessionMode = sessionMode.name, rotationPolicy = rotationPolicy.name,
    networkMode = networkMode.name,
    proxyType = proxy?.type?.name, proxyHost = proxy?.host, proxyPort = proxy?.port,
    proxyUser = proxy?.username, proxyPass = proxy?.password,
    blockWebRtc = blockWebRtc, languagesOverride = languagesOverride,
    manualCountry = manualCountry, manualTimezone = manualTimezone, homeUrl = homeUrl,
    createdAt = createdAt, updatedAt = updatedAt,
)
