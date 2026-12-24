package com.dns.salarytracker.data.local.entity

import androidx.room.Entity
import androidx.room.Index

/**
 * Ежедневный снимок показателей сотрудника на дату [date] (формат YYYY-MM-DD).
 * Источник: строка листа «Зарплата за <месяц> <год>» Google Таблицы / XLSX.
 * [monthKey] (YYYY-MM) нужен для сброса месячного прироста при смене месяца.
 */
@Entity(
    tableName = "daily_snapshots",
    primaryKeys = ["date", "employeeId"],
    indices = [Index(value = ["employeeId", "date"])],
)
data class DailySnapshotEntity(
    val date: String,
    val monthKey: String,
    val employeeId: Long,
    val storeId: Long? = null,
    val oklad: Long = 0,
    val fixedBonus: Long = 0,
    val totalBonus: Long = 0,
    val currentSalary: Long = 0,
    val forecastSalary: Long = 0,
    /** Только денежные премии «Премия за …» (JSON: название колонки -> сумма в ₽). */
    val bonusDetails: String? = null,
    /** Неденежные показатели блока «Статистика» (JSON-массив [{label, value}]), без знака ₽. */
    val statsDetails: String? = null,
)
