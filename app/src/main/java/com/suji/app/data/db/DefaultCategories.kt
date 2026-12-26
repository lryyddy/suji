package com.suji.app.data.db

object DefaultCategories {
    val all: List<CategoryEntity> = listOf(
        // 支出默认分类
        CategoryEntity(
            id = "exp_food",
            name = "餐饮",
            type = TransactionType.EXPENSE,
            iconKey = "restaurant",
            colorHex = 0xFFE57373,
            placeholder = "在哪吃的、吃了什么？",
            sortOrder = 0
        ),
        CategoryEntity(
            id = "exp_transport",
            name = "交通",
            type = TransactionType.EXPENSE,
            iconKey = "directions_bus",
            colorHex = 0xFF64B5F6,
            placeholder = "打车/地铁/路线或油费",
            sortOrder = 1
        ),
        CategoryEntity(
            id = "exp_shopping",
            name = "购物",
            type = TransactionType.EXPENSE,
            iconKey = "shopping_bag",
            colorHex = 0xFFBA68C8,
            placeholder = "买了具体什么东西？",
            sortOrder = 2
        ),
        CategoryEntity(
            id = "exp_daily",
            name = "日用",
            type = TransactionType.EXPENSE,
            iconKey = "shopping_cart",
            colorHex = 0xFF4DB6AC,
            placeholder = "日用品、纸巾或生活杂项",
            sortOrder = 3
        ),
        CategoryEntity(
            id = "exp_fun",
            name = "娱乐",
            type = TransactionType.EXPENSE,
            iconKey = "sports_esports",
            colorHex = 0xFFFFB74D,
            placeholder = "电影、游戏、聚会或会员",
            sortOrder = 4
        ),
        CategoryEntity(
            id = "exp_medical",
            name = "医疗",
            type = TransactionType.EXPENSE,
            iconKey = "medical_services",
            colorHex = 0xFF4DD0E1,
            placeholder = "医院、买药或体检项目",
            sortOrder = 5
        ),
        CategoryEntity(
            id = "exp_housing",
            name = "居住",
            type = TransactionType.EXPENSE,
            iconKey = "home",
            colorHex = 0xFFA1887F,
            placeholder = "房租、物业、水电或网费",
            sortOrder = 6
        ),
        CategoryEntity(
            id = "exp_other",
            name = "其他",
            type = TransactionType.EXPENSE,
            iconKey = "more_horiz",
            colorHex = 0xFF90A4AE,
            placeholder = "记录这笔支出的具体去向",
            sortOrder = 7
        ),

        // 收入默认分类
        CategoryEntity(
            id = "inc_salary",
            name = "工资",
            type = TransactionType.INCOME,
            iconKey = "payments",
            colorHex = 0xFF66BB6A,
            placeholder = "某月薪资或奖金",
            sortOrder = 0
        ),
        CategoryEntity(
            id = "inc_parttime",
            name = "兼职",
            type = TransactionType.INCOME,
            iconKey = "work",
            colorHex = 0xFF42A5F5,
            placeholder = "外快、兼职或报酬来源",
            sortOrder = 1
        ),
        CategoryEntity(
            id = "inc_gift",
            name = "红包",
            type = TransactionType.INCOME,
            iconKey = "card_giftcard",
            colorHex = 0xFFEF5350,
            placeholder = "谁发的红包或礼金",
            sortOrder = 2
        ),
        CategoryEntity(
            id = "inc_invest",
            name = "理财",
            type = TransactionType.INCOME,
            iconKey = "trending_up",
            colorHex = 0xFFFFCA28,
            placeholder = "基金、存款利息或股息",
            sortOrder = 3
        ),
        CategoryEntity(
            id = "inc_other",
            name = "其他",
            type = TransactionType.INCOME,
            iconKey = "savings",
            colorHex = 0xFF78909C,
            placeholder = "这笔收入的具体来源",
            sortOrder = 4
        )
    )
}
