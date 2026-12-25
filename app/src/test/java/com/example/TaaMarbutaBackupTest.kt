package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.TaaMarbutaStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TaaMarbutaBackupTest {

    @Test
    fun parsesJsonObjectBackupAndNormalizesTrailingHaa() {
        val json = """{"version":1,"words":["مدرسه","سيارة","قهوه"]}"""
        val res = TaaMarbutaStore.parseWordsFromBackup(json)
        assertTrue(res.isSuccess)
        assertEquals(listOf("سيارة", "قهوة", "مدرسة"), res.getOrNull())
    }

    @Test
    fun parsesPlainJsonArrayBackup() {
        val json = """["فكرة","مدينه","حلوه"]"""
        val res = TaaMarbutaStore.parseWordsFromBackup(json)
        assertTrue(res.isSuccess)
        assertEquals(listOf("حلوة", "فكرة", "مدينة"), res.getOrNull())
    }

    @Test
    fun parsesPlainTextLineSeparatedBackup() {
        val txt = "جامعه\nمشكله\nرسالة"
        val res = TaaMarbutaStore.parseWordsFromBackup(txt)
        assertTrue(res.isSuccess)
        assertEquals(listOf("جامعة", "رسالة", "مشكلة"), res.getOrNull())
    }

    @Test
    fun failsGracefullyOnEmptyBackup() {
        val res = TaaMarbutaStore.parseWordsFromBackup("   ")
        assertTrue(res.isFailure)
    }

    @Test
    fun roundTripsExportedBackupJson() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = TaaMarbutaStore(context)
        val exported = store.exportToJson()
        val parsed = TaaMarbutaStore.parseWordsFromBackup(exported)
        assertTrue(parsed.isSuccess)
        assertEquals(store.words.value, parsed.getOrNull())
    }
}
