package com.example.foodtraining

internal fun portionBase(unit: String): Double = if (unit == "份") 1.0 else 100.0

internal fun portionNutrient(value: Double, quantity: Double, unit: String): Double =
    value * quantity / portionBase(unit)
