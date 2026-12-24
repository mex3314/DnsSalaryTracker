package com.dns.salarytracker.data.model

object EmployeeRole {
    fun subtitle(rawRole: String?): String? {
        val role = rawRole?.trim().orEmpty()
        if (role.isEmpty()) return null
        val upper = role.uppercase()
        val suffix = if ("стаж" in role.lowercase()) " (стажёр)" else ""
        return when {
            upper.startsWith("УСМ") -> "УСМ — универсальный сотрудник магазина$suffix"
            upper.startsWith("СВМ") -> "СВМ — сотрудник выдачи магазина$suffix"
            else -> role
        }
    }
}
