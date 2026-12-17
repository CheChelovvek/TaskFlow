package com.example.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Work
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.model.TaskPriority
import com.example.ui.theme.PriorityCriticalColor
import com.example.ui.theme.PriorityHighColor
import com.example.ui.theme.PriorityLowColor
import com.example.ui.theme.PriorityNormalColor

data class ListIconOption(val key: String, val label: String, val icon: ImageVector)

object IconCatalog {
  val options = listOf(
    ListIconOption("inbox", "Входящие", Icons.Rounded.Inbox),
    ListIconOption("work", "Работа", Icons.Rounded.Work),
    ListIconOption("person", "Личное", Icons.Rounded.Person),
    ListIconOption("home", "Дом", Icons.Rounded.Home),
    ListIconOption("shopping", "Покупки", Icons.Rounded.ShoppingCart),
    ListIconOption("finance", "Финансы", Icons.Rounded.AccountBalanceWallet),
    ListIconOption("family", "Семья", Icons.Rounded.Favorite),
    ListIconOption("fitness", "Здоровье", Icons.Rounded.FitnessCenter),
    ListIconOption("code", "Разработка", Icons.Rounded.Code),
    ListIconOption("book", "Учёба", Icons.Rounded.Book),
    ListIconOption("travel", "Поездки", Icons.Rounded.Flight),
    ListIconOption("star", "Важное", Icons.Rounded.Star),
    ListIconOption("spark", "Идеи", Icons.Rounded.AutoAwesome),
    ListIconOption("filter", "Фильтр", Icons.Rounded.FilterList),
  )

  fun iconForKey(key: String): ImageVector =
    options.firstOrNull { it.key == key }?.icon ?: Icons.Rounded.Inbox
}

fun TaskPriority.uiColor(): Color =
  when (this) {
    TaskPriority.LOW -> PriorityLowColor
    TaskPriority.NORMAL -> PriorityNormalColor
    TaskPriority.HIGH -> PriorityHighColor
    TaskPriority.CRITICAL -> PriorityCriticalColor
  }
