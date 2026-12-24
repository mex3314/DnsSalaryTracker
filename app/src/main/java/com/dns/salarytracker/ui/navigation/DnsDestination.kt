package com.dns.salarytracker.ui.navigation

import androidx.annotation.DrawableRes
import com.dns.salarytracker.R

/** Четыре вкладки плавающей нижней навигации. */
sealed interface DnsDestination {
    val route: String
    val label: String
    @get:DrawableRes
    val iconRes: Int

    data object Home : DnsDestination {
        override val route = "home"
        override val label = "Главная"
        override val iconRes = R.drawable.ic_nav_home
    }

    data object Schedule : DnsDestination {
        override val route = "schedule"
        override val label = "График"
        override val iconRes = R.drawable.ic_nav_calendar
    }

    data object Payouts : DnsDestination {
        override val route = "payouts"
        override val label = "Выплаты"
        override val iconRes = R.drawable.ic_nav_wallet
    }

    data object Settings : DnsDestination {
        override val route = "settings"
        override val label = "Настройки"
        override val iconRes = R.drawable.ic_nav_settings
    }
}

val DnsDestinations: List<DnsDestination> =
    listOf(DnsDestination.Home, DnsDestination.Schedule, DnsDestination.Payouts, DnsDestination.Settings)
