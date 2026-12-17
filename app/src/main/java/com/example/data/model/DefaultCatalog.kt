package com.example.data.model

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.LocalGroceryStore
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Work
import androidx.compose.ui.graphics.vector.ImageVector

object CategoryIcons {
    val allIcons: List<Pair<String, ImageVector>> = listOf(
        "food" to Icons.Rounded.Restaurant,
        "groceries" to Icons.Rounded.LocalGroceryStore,
        "travel" to Icons.Rounded.DirectionsBus,
        "fuel" to Icons.Rounded.LocalGasStation,
        "car" to Icons.Rounded.DirectionsCar,
        "shopping" to Icons.Rounded.ShoppingBag,
        "clothes" to Icons.Rounded.Checkroom,
        "bills" to Icons.Rounded.ReceiptLong,
        "rent" to Icons.Rounded.Home,
        "health" to Icons.Rounded.LocalHospital,
        "entertainment" to Icons.Rounded.Movie,
        "gaming" to Icons.Rounded.SportsEsports,
        "education" to Icons.Rounded.School,
        "mobile" to Icons.Rounded.Smartphone,
        "salary" to Icons.Rounded.Payments,
        "work" to Icons.Rounded.Work,
        "investment" to Icons.Rounded.TrendingUp,
        "gift" to Icons.Rounded.CardGiftcard,
        "wallet" to Icons.Rounded.AccountBalanceWallet,
        "bank" to Icons.Rounded.AccountBalance,
        "credit_card" to Icons.Rounded.CreditCard,
        "savings" to Icons.Rounded.Savings,
        "transfer" to Icons.Rounded.SwapHoriz,
        "category" to Icons.Rounded.Category
    )

    private val iconMap: Map<String, ImageVector> = allIcons.toMap()

    fun resolve(key: String): ImageVector = iconMap[key] ?: Icons.Rounded.Category

    val curatedColors: List<Long> = listOf(
        0xFFE11D48, // Rose Crimson
        0xFFEA580C, // Burnt Orange
        0xFFD97706, // Warm Amber
        0xFF059669, // Emerald
        0xFF0F766E, // Deep Teal
        0xFF0284C7, // Ocean Blue
        0xFF2563EB, // Royal Blue
        0xFF4F46E5, // Indigo
        0xFF7C3AED, // Violet
        0xFFDB2777, // Pink
        0xFF475569, // Slate
        0xFF0D9488  // Jade
    )
}

object DefaultCatalog {
    fun starterAccounts(uid: String): List<Pair<String, Account>> = listOf(
        "acc_cash" to Account(
            userId = uid,
            name = "Cash Wallet",
            group = AccountGroup.CASH.name,
            balancePaise = 0L,
            iconKey = "wallet",
            colorHex = 0xFF059669,
            note = "Physical cash in hand"
        ),
        "acc_bank" to Account(
            userId = uid,
            name = "Primary Bank",
            group = AccountGroup.BANK.name,
            balancePaise = 0L,
            iconKey = "bank",
            colorHex = 0xFF2563EB,
            note = "Savings / UPI account"
        ),
        "acc_card" to Account(
            userId = uid,
            name = "Credit Card",
            group = AccountGroup.CARD.name,
            balancePaise = 0L,
            iconKey = "credit_card",
            colorHex = 0xFFE11D48,
            note = "Monthly card spends"
        )
    )

    fun starterCategories(uid: String): List<Pair<String, Category>> = listOf(
        // Expense Categories
        "cat_exp_food" to Category(userId = uid, name = "Food", type = CategoryType.EXPENSE.name, iconKey = "food", colorHex = 0xFFEA580C, sortOrder = 1, subcategories = listOf("Breakfast", "Lunch", "Dinner", "Snacks", "Tea & Coffee")),
        "cat_exp_groceries" to Category(userId = uid, name = "Groceries", type = CategoryType.EXPENSE.name, iconKey = "groceries", colorHex = 0xFF059669, sortOrder = 2, subcategories = listOf("Vegetables", "Fruits", "Dairy", "Supermarket")),
        "cat_exp_travel" to Category(userId = uid, name = "Transport", type = CategoryType.EXPENSE.name, iconKey = "travel", colorHex = 0xFF0284C7, sortOrder = 3, subcategories = listOf("Auto / Cab", "Bus / Metro", "Train", "Parking")),
        "cat_exp_fuel" to Category(userId = uid, name = "Bike / Fuel", type = CategoryType.EXPENSE.name, iconKey = "fuel", colorHex = 0xFFD97706, sortOrder = 4, subcategories = listOf("Petrol", "Service", "Repairs", "Insurance")),
        "cat_exp_shopping" to Category(userId = uid, name = "Shopping", type = CategoryType.EXPENSE.name, iconKey = "shopping", colorHex = 0xFFDB2777, sortOrder = 5, subcategories = listOf("Apparel", "Electronics", "Online Orders", "Personal Care")),
        "cat_exp_bills" to Category(userId = uid, name = "Bills & Utilities", type = CategoryType.EXPENSE.name, iconKey = "bills", colorHex = 0xFF4F46E5, sortOrder = 6, subcategories = listOf("Electricity", "Water", "Gas", "Broadband")),
        "cat_exp_rent" to Category(userId = uid, name = "House / Rent", type = CategoryType.EXPENSE.name, iconKey = "rent", colorHex = 0xFFE11D48, sortOrder = 7, subcategories = listOf("Rent", "Maintenance", "EMI", "Household")),
        "cat_exp_health" to Category(userId = uid, name = "Health", type = CategoryType.EXPENSE.name, iconKey = "health", colorHex = 0xFF0F766E, sortOrder = 8, subcategories = listOf("Doctor", "Medicine", "Lab Tests")),
        "cat_exp_entertainment" to Category(userId = uid, name = "Culture", type = CategoryType.EXPENSE.name, iconKey = "entertainment", colorHex = 0xFF7C3AED, sortOrder = 9, subcategories = listOf("Movies", "Outing", "Subscriptions")),
        "cat_exp_education" to Category(userId = uid, name = "Education", type = CategoryType.EXPENSE.name, iconKey = "education", colorHex = 0xFF2563EB, sortOrder = 10, subcategories = listOf("Books", "Courses", "Fees")),
        "cat_exp_mobile" to Category(userId = uid, name = "Mobile & Net", type = CategoryType.EXPENSE.name, iconKey = "mobile", colorHex = 0xFF475569, sortOrder = 11, subcategories = listOf("Recharge", "Wi-Fi", "OTT")),
        // Income Categories
        "cat_inc_salary" to Category(userId = uid, name = "Salary", type = CategoryType.INCOME.name, iconKey = "salary", colorHex = 0xFF2563EB, sortOrder = 1, subcategories = listOf("Monthly Pay", "Overtime", "Allowance")),
        "cat_inc_business" to Category(userId = uid, name = "Business", type = CategoryType.INCOME.name, iconKey = "work", colorHex = 0xFF0F766E, sortOrder = 2, subcategories = listOf("Sales", "Freelance", "Commission")),
        "cat_inc_investment" to Category(userId = uid, name = "Investments", type = CategoryType.INCOME.name, iconKey = "investment", colorHex = 0xFF059669, sortOrder = 3, subcategories = listOf("Dividend", "Interest", "Profit")),
        "cat_inc_bonus" to Category(userId = uid, name = "Bonus & Gift", type = CategoryType.INCOME.name, iconKey = "gift", colorHex = 0xFFD97706, sortOrder = 4, subcategories = listOf("Cashback", "Bonus", "Gift"))
    )
}
