package com.example.renamentpcmarket.util

object UiFormatters {

    fun quantityOrDash(value: Int?): String = value?.toString() ?: "-"

    fun difference(value: Int?): String =
        when {
            value == null -> "-"
            value > 0 -> "+$value"
            else -> value.toString()
        }
}
