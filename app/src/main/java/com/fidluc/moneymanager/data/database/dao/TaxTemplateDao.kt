package com.fidluc.moneymanager.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.fidluc.moneymanager.data.database.entity.TaxTemplateEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TaxTemplateDao {
    @Query("SELECT * FROM tax_templates ORDER BY is_custom ASC, display_name ASC")
    fun observeAllTemplates(): Flow<List<TaxTemplateEntity>>

    @Query("SELECT * FROM tax_templates WHERE id = :id LIMIT 1")
    suspend fun getTemplateById(id: String): TaxTemplateEntity?

    @Query("SELECT * FROM tax_templates WHERE currency_code = :currencyCode ORDER BY is_default DESC, id ASC LIMIT 1")
    suspend fun getDefaultTemplateForCurrency(currencyCode: String): TaxTemplateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdateTemplate(template: TaxTemplateEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertDefaultTemplates(templates: List<TaxTemplateEntity>)

    @Update
    suspend fun updateTemplate(template: TaxTemplateEntity)

    @Query("DELETE FROM tax_templates WHERE id = :id AND is_custom = 1")
    suspend fun deleteCustomTemplate(id: String)
}
