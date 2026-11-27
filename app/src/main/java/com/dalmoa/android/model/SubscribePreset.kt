package com.dalmoa.android.model

data class SubscribePreset(
    val code: String,
    val name: String,
    val price: Double,
    val currency: String,
    val term: Term = Term.MONTH,
    val subCategory: SubCategory,
    val customCategoryTag: String? = null
)
