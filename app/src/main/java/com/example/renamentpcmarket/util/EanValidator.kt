package com.example.renamentpcmarket.util

object EanValidator {

    fun isValid(ean: String): Boolean {
        if (!ean.all { it.isDigit() }) return false
        if (ean.length != 8 && ean.length != 13) return false

        val digits = ean.map { it.toString().toInt() }
        val checksum = digits.last()
        val sum = digits.dropLast(1).reversed().mapIndexed { i, d ->
            if (i % 2 == 0) d * 3 else d
        }.sum()

        val calc = (10 - (sum % 10)) % 10
        return checksum == calc
    }
}
