package com.example.foodtraining

import org.junit.Assert.assertEquals
import org.junit.Test

class PortionMathTest {
    @Test
    fun perHundredGramsScalesByWeight() {
        assertEquals(180.0, portionNutrient(120.0, 150.0, "克"), 1e-9)
    }

    @Test
    fun perHundredMillilitresScalesByVolume() {
        assertEquals(130.0, portionNutrient(65.0, 200.0, "毫升"), 1e-9)
    }

    @Test
    fun perServingScalesByServingCount() {
        assertEquals(37.5, portionNutrient(75.0, 0.5, "份"), 1e-9)
    }

    @Test
    fun zeroPortionsHaveNoNutrients() {
        assertEquals(0.0, portionNutrient(120.0, 0.0, "克"), 0.0)
    }
}
