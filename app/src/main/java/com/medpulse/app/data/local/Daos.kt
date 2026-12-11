package com.medpulse.app.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface UserAccountDao {
    @Query("SELECT * FROM user_accounts WHERE LOWER(email) = LOWER(:identifier) OR phone = :identifier LIMIT 1")
    suspend fun findByEmailOrPhone(identifier: String): UserAccountEntity?

    @Query("SELECT * FROM user_accounts WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): UserAccountEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(account: UserAccountEntity): Long

    @Update
    suspend fun update(account: UserAccountEntity)
}

@Dao
interface FamilyProfileDao {
    @Query("SELECT * FROM family_profiles ORDER BY isDefault DESC, createdAtEpochMs ASC")
    fun observeAll(): Flow<List<FamilyProfileEntity>>

    @Query("SELECT * FROM family_profiles ORDER BY isDefault DESC, createdAtEpochMs ASC")
    suspend fun getAll(): List<FamilyProfileEntity>

    @Query("SELECT * FROM family_profiles WHERE id = :id")
    suspend fun getById(id: Long): FamilyProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(profile: FamilyProfileEntity): Long

    @Update
    suspend fun update(profile: FamilyProfileEntity)

    @Delete
    suspend fun delete(profile: FamilyProfileEntity)

    @Query("DELETE FROM family_profiles")
    suspend fun deleteAll()
}

@Dao
interface ScheduledMedicineDao {
    @Query("SELECT * FROM scheduled_medicines ORDER BY isActive DESC, createdAtEpochMs DESC")
    fun observeAll(): Flow<List<ScheduledMedicineEntity>>

    @Query("SELECT * FROM scheduled_medicines WHERE profileId = :profileId ORDER BY isActive DESC, createdAtEpochMs DESC")
    fun observeByProfile(profileId: Long): Flow<List<ScheduledMedicineEntity>>

    @Query("SELECT * FROM scheduled_medicines ORDER BY createdAtEpochMs ASC")
    suspend fun getAll(): List<ScheduledMedicineEntity>

    @Query("SELECT * FROM scheduled_medicines WHERE isActive = 1")
    suspend fun getAllActive(): List<ScheduledMedicineEntity>

    @Query("SELECT * FROM scheduled_medicines WHERE id = :id")
    suspend fun getById(id: Long): ScheduledMedicineEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(schedule: ScheduledMedicineEntity): Long

    @Update
    suspend fun update(schedule: ScheduledMedicineEntity)

    @Query("UPDATE scheduled_medicines SET remainingPills = MAX(0, remainingPills + :delta) WHERE id = :scheduleId")
    suspend fun adjustRemainingPills(scheduleId: Long, delta: Int)

    @Query("UPDATE scheduled_medicines SET isActive = :active WHERE id = :scheduleId")
    suspend fun setActive(scheduleId: Long, active: Boolean)

    @Delete
    suspend fun delete(schedule: ScheduledMedicineEntity)

    @Query("DELETE FROM scheduled_medicines WHERE id = :scheduleId")
    suspend fun deleteById(scheduleId: Long)

    @Query("DELETE FROM scheduled_medicines")
    suspend fun deleteAll()
}

@Dao
interface DoseLogDao {
    @Query("SELECT * FROM dose_logs ORDER BY scheduledTimeMillis DESC LIMIT 500")
    fun observeRecent(): Flow<List<DoseLogEntity>>

    @Query("SELECT * FROM dose_logs WHERE scheduledDateEpochDay = :epochDay ORDER BY slotTimeHHmm ASC")
    fun observeByDate(epochDay: Long): Flow<List<DoseLogEntity>>

    @Query("SELECT * FROM dose_logs WHERE scheduledDateEpochDay >= :startEpochDay ORDER BY scheduledTimeMillis DESC")
    fun observeSince(startEpochDay: Long): Flow<List<DoseLogEntity>>

    @Query("SELECT * FROM dose_logs ORDER BY scheduledTimeMillis ASC")
    suspend fun getAll(): List<DoseLogEntity>

    @Query("SELECT * FROM dose_logs WHERE scheduleId = :scheduleId AND scheduledDateEpochDay = :epochDay AND slotTimeHHmm = :slotTimeHHmm LIMIT 1")
    suspend fun getBySlot(scheduleId: Long, epochDay: Long, slotTimeHHmm: String): DoseLogEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(log: DoseLogEntity): Long

    @Query("DELETE FROM dose_logs WHERE scheduleId = :scheduleId AND scheduledDateEpochDay = :epochDay AND slotTimeHHmm = :slotTimeHHmm")
    suspend fun deleteBySlot(scheduleId: Long, epochDay: Long, slotTimeHHmm: String)

    @Query("DELETE FROM dose_logs")
    suspend fun deleteAll()
}
