package ru.haykor.carmanager.core.data.local.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import kotlinx.coroutines.flow.Flow
import ru.haykor.carmanager.core.data.local.entity.reminder.ReminderCarRuleEntity
import ru.haykor.carmanager.core.data.local.entity.reminder.ReminderCategoryRuleEntity
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceCategoryId

@Dao
interface ReminderRuleDao {

    @Query("SELECT * FROM reminder_category_rules")
    fun observeCategoryRules(): Flow<List<ReminderCategoryRuleEntity>>

    @Query("SELECT * FROM reminder_car_rules")
    fun observeCarRules(): Flow<List<ReminderCarRuleEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCategoryIfAbsent(rule: ReminderCategoryRuleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategoryRule(rule: ReminderCategoryRuleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCarRule(rule: ReminderCarRuleEntity)

    @Query("DELETE FROM reminder_car_rules WHERE carId = :carId AND categoryId = :categoryId")
    suspend fun deleteCarRule(carId: CarId, categoryId: ServiceCategoryId)

    @Query("SELECT * FROM reminder_category_rules")
    suspend fun getAllCategoryRules(): List<ReminderCategoryRuleEntity>

    @Query("SELECT * FROM reminder_car_rules")
    suspend fun getAllCarRules(): List<ReminderCarRuleEntity>
}
