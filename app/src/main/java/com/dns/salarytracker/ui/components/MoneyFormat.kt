package com.dns.salarytracker.ui.components

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

private val moneyFormat = DecimalFormat("#,##0", DecimalFormatSymbols(Locale("ru", "RU")).apply {
    groupingSeparator = '\u00A0'
})

/** Форматирует сумму в рублях: `12 345 ₽`. */
fun formatMoney(value: Long): String = "${moneyFormat.format(value)} ₽"

/** Форматирует прирост со знаком: `+1 200 ₽` / `−500 ₽` / `0 ₽`. */
fun formatSignedMoney(value: Long): String = when {
    value > 0 -> "+${formatMoney(value)}"
    value < 0 -> "−${formatMoney(-value)}"
    else -> "0 ₽"
}
