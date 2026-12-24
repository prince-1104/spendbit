package com.expnso.app.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.Upsert
import com.expnso.core.Merchants
import com.expnso.core.Sighting
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "payments", indices = [Index("timeMillis"), Index("amountPaise")])
data class Payment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val amountPaise: Long,
    val merchant: String?,
    val timeMillis: Long,
    /** Null until a category is chosen. */
    val categoryId: Long? = null,
    /** Marked "not an expense". Kept so that a later import does not bring it back. */
    val ignored: Boolean = false,
    val refNo: String? = null,
    val accountTail: String? = null,
    /** Comma-separated: "sms", "manual", or package names. */
    val sources: String,
    val rawText: String = "",
    val note: String = "",
) {
    val merchantKey: String? get() = Merchants.key(merchant)

    fun sighting() = Sighting(id, amountPaise, timeMillis, refNo, sources.split(',').toSet(), rawText)
}

@Entity(tableName = "categories")
data class Category(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Set for built-in categories, see DefaultCategory. */
    val key: String? = null,
    val name: String,
    val emoji: String,
    /** Monthly budget, 0 = none. */
    val budgetPaise: Long = 0,
    /** False for money that moves but is not spent, such as card bill payments. */
    val counted: Boolean = true,
    /** Removed from the pickers. Old payments keep showing it. */
    val archived: Boolean = false,
)

/** The category last chosen for a merchant. */
@Entity(tableName = "merchant_rules")
data class MerchantRule(@PrimaryKey val merchantKey: String, val categoryId: Long)

/** The highest budget alert already sent this month, so that each level alerts once. */
@Entity(tableName = "alert_levels")
data class AlertLevel(
    /** Category id, or [OVERALL]. */
    @PrimaryKey val categoryId: Long,
    val month: String,
    val level: Int,
) {
    companion object { const val OVERALL = 0L }
}

@Dao
interface ExpnsoDao {
    @Query("SELECT * FROM payments WHERE ignored = 0 ORDER BY timeMillis DESC, id DESC")
    fun watchPayments(): Flow<List<Payment>>

    @Query("SELECT * FROM categories ORDER BY id")
    fun watchCategories(): Flow<List<Category>>

    @Query("SELECT * FROM payments") suspend fun allPayments(): List<Payment>
    @Query("SELECT * FROM payments WHERE id = :id") suspend fun payment(id: Long): Payment?
    @Query("SELECT * FROM payments WHERE amountPaise = :paise") suspend fun withAmount(paise: Long): List<Payment>
    @Query("SELECT * FROM payments WHERE ignored = 0 AND timeMillis >= :from AND timeMillis < :until")
    suspend fun between(from: Long, until: Long): List<Payment>
    @Query("SELECT * FROM payments WHERE ignored = 0 AND categoryId IS NULL") suspend fun uncategorised(): List<Payment>
    @Insert suspend fun insert(payment: Payment): Long
    @Insert suspend fun insertPayments(payments: List<Payment>)
    @Update suspend fun update(payment: Payment)
    @Query("UPDATE payments SET categoryId = :categoryId WHERE id IN (:ids)")
    suspend fun setCategory(ids: List<Long>, categoryId: Long)
    @Query("UPDATE payments SET ignored = :ignored WHERE id = :id") suspend fun setIgnored(id: Long, ignored: Boolean)
    @Query("DELETE FROM payments") suspend fun clearPayments()

    @Query("SELECT * FROM categories ORDER BY id") suspend fun allCategories(): List<Category>
    @Query("SELECT * FROM categories WHERE id = :id") suspend fun category(id: Long): Category?
    @Insert suspend fun insertCategories(categories: List<Category>)
    @Upsert suspend fun saveCategory(category: Category)
    @Query("DELETE FROM categories") suspend fun clearCategories()

    @Query("SELECT * FROM merchant_rules") suspend fun allRules(): List<MerchantRule>
    @Query("SELECT * FROM merchant_rules WHERE merchantKey = :key") suspend fun rule(key: String): MerchantRule?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveRules(rules: List<MerchantRule>)
    @Query("DELETE FROM merchant_rules") suspend fun clearRules()

    @Query("SELECT * FROM alert_levels WHERE categoryId = :id") suspend fun alertLevel(id: Long): AlertLevel?
    @Upsert suspend fun saveAlertLevel(level: AlertLevel)
}

@Database(
    entities = [Payment::class, Category::class, MerchantRule::class, AlertLevel::class],
    version = 1,
)
abstract class ExpnsoDb : RoomDatabase() {
    abstract fun dao(): ExpnsoDao
}
