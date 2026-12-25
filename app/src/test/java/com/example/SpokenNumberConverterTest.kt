package com.example

import com.example.engine.SpokenNumberConverter
import org.junit.Assert.assertEquals
import org.junit.Test

class SpokenNumberConverterTest {

    @Test
    fun convertsMsaAndPalestinianSingleDigitsBothGenders() {
        assertEquals("0", SpokenNumberConverter.convert("صفر"))
        assertEquals("1", SpokenNumberConverter.convert("واحد"))
        assertEquals("1", SpokenNumberConverter.convert("وحدة"))
        assertEquals("2", SpokenNumberConverter.convert("اثنان"))
        assertEquals("2", SpokenNumberConverter.convert("اثنين"))
        assertEquals("2", SpokenNumberConverter.convert("تنين"))
        assertEquals("2", SpokenNumberConverter.convert("تنتين"))
        assertEquals("3", SpokenNumberConverter.convert("ثلاثة"))
        assertEquals("3", SpokenNumberConverter.convert("تلاتة"))
        assertEquals("3", SpokenNumberConverter.convert("تلات"))
        assertEquals("4", SpokenNumberConverter.convert("أربعة"))
        assertEquals("4", SpokenNumberConverter.convert("اربع"))
        assertEquals("5", SpokenNumberConverter.convert("خمسة"))
        assertEquals("6", SpokenNumberConverter.convert("ستة"))
        assertEquals("7", SpokenNumberConverter.convert("سبعة"))
        assertEquals("8", SpokenNumberConverter.convert("ثمانية"))
        assertEquals("8", SpokenNumberConverter.convert("تمانية"))
        assertEquals("8", SpokenNumberConverter.convert("تمن"))
        assertEquals("9", SpokenNumberConverter.convert("تسعة"))
        assertEquals("10", SpokenNumberConverter.convert("عشرة"))
    }

    @Test
    fun convertsTeensTensHundredsAndThousands() {
        assertEquals("11", SpokenNumberConverter.convert("أحد عشر"))
        assertEquals("11", SpokenNumberConverter.convert("حداشر"))
        assertEquals("12", SpokenNumberConverter.convert("اثنا عشر"))
        assertEquals("12", SpokenNumberConverter.convert("اطناشر"))
        assertEquals("13", SpokenNumberConverter.convert("تلتاشر"))
        assertEquals("15", SpokenNumberConverter.convert("خمستاشر"))
        assertEquals("19", SpokenNumberConverter.convert("تسعتاشر"))
        assertEquals("20", SpokenNumberConverter.convert("عشرين"))
        assertEquals("50", SpokenNumberConverter.convert("خمسين"))
        assertEquals("90", SpokenNumberConverter.convert("تسعين"))
        assertEquals("100", SpokenNumberConverter.convert("مئة"))
        assertEquals("100", SpokenNumberConverter.convert("مية"))
        assertEquals("200", SpokenNumberConverter.convert("ميتين"))
        assertEquals("300", SpokenNumberConverter.convert("تلتمية"))
        assertEquals("1000", SpokenNumberConverter.convert("ألف"))
        assertEquals("2000", SpokenNumberConverter.convert("ألفين"))
        assertEquals("5000", SpokenNumberConverter.convert("خمس آلاف"))
    }

    @Test
    fun mergesCompoundNumbersIntoSingleNumber() {
        assertEquals("1235", SpokenNumberConverter.convert("ألف وميتين وخمسة وتلاتين"))
        assertEquals("25", SpokenNumberConverter.convert("خمسة وعشرين"))
        assertEquals("345", SpokenNumberConverter.convert("تلاتمية وخمسة وأربعين"))
        assertEquals("1500", SpokenNumberConverter.convert("ألف وخمسمية"))
    }

    @Test
    fun joinsConsecutiveSingleDigitsForPhoneNumbersAndCodes() {
        assertEquals("0599", SpokenNumberConverter.convert("صفر خمسة تسعة تسعة"))
        assertEquals("رقمي 0599123456", SpokenNumberConverter.convert("رقمي صفر خمسة تسعة تسعة واحد تنين تلاتة أربعة خمسة ستة"))
    }

    @Test
    fun preservesExistingDigitsAndSafeNonNumericIdioms() {
        assertEquals("رقم 2026 مهم", SpokenNumberConverter.convert("رقم 2026 مهم"))
        assertEquals("واحد صاحبي اجا اليوم", SpokenNumberConverter.convert("واحد صاحبي اجا اليوم"))
        assertEquals("0599", SpokenNumberConverter.convert("٠٥٩٩"))
    }
}
