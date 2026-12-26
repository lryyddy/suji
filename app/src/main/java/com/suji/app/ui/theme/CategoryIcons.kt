package com.suji.app.ui.theme

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Work
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

data class IconOption(
    val key: String,
    val label: String,
    val vector: ImageVector
)

object CategoryIcons {
    val options: List<IconOption> = listOf(
        IconOption("restaurant", "餐饮", Icons.Rounded.Restaurant),
        IconOption("coffee", "饮品", Icons.Rounded.Coffee),
        IconOption("directions_bus", "公交", Icons.Rounded.DirectionsBus),
        IconOption("directions_car", "出行", Icons.Rounded.DirectionsCar),
        IconOption("local_gas_station", "加油", Icons.Rounded.LocalGasStation),
        IconOption("shopping_bag", "购物", Icons.Rounded.ShoppingBag),
        IconOption("shopping_cart", "日用", Icons.Rounded.ShoppingCart),
        IconOption("checkroom", "服饰", Icons.Rounded.Checkroom),
        IconOption("devices", "数码", Icons.Rounded.Devices),
        IconOption("sports_esports", "娱乐", Icons.Rounded.SportsEsports),
        IconOption("movie", "影音", Icons.Rounded.Movie),
        IconOption("medical_services", "医疗", Icons.Rounded.MedicalServices),
        IconOption("home", "居住", Icons.Rounded.Home),
        IconOption("phone_android", "通讯", Icons.Rounded.PhoneAndroid),
        IconOption("fitness_center", "运动", Icons.Rounded.FitnessCenter),
        IconOption("school", "学习", Icons.Rounded.School),
        IconOption("auto_stories", "书籍", Icons.Rounded.AutoStories),
        IconOption("pets", "宠物", Icons.Rounded.Pets),
        IconOption("flight", "旅行", Icons.Rounded.Flight),
        IconOption("payments", "工资", Icons.Rounded.Payments),
        IconOption("work", "工作", Icons.Rounded.Work),
        IconOption("card_giftcard", "红包", Icons.Rounded.CardGiftcard),
        IconOption("trending_up", "理财", Icons.AutoMirrored.Rounded.TrendingUp),
        IconOption("savings", "储蓄", Icons.Rounded.Savings),
        IconOption("more_horiz", "其他", Icons.Rounded.MoreHoriz)
    )

    private val iconMap = options.associate { it.key to it.vector }

    fun resolve(key: String): ImageVector = iconMap[key] ?: Icons.Rounded.MoreHoriz

    val paletteHex: List<Long> = listOf(
        0xFFE57373,
        0xFF64B5F6,
        0xFFBA68C8,
        0xFF4DB6AC,
        0xFFFFB74D,
        0xFF4DD0E1,
        0xFFA1887F,
        0xFF66BB6A,
        0xFF42A5F5,
        0xFFEF5350,
        0xFFFFCA28,
        0xFF7986CB,
        0xFF90A4AE
    )

    fun colorFromHex(hex: Long): Color = Color(hex.toInt())
}
