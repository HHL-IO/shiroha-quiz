package com.yiqiu.shirohaquiz.ui.text

import com.yiqiu.shirohaquiz.importer.model.QuestionImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuestionImageCompareSupportTest {
    private fun img(id: String, path: String, order: Int) = QuestionImage(
        id = id,
        localPath = path,
        sourceName = "$id.png",
        order = order
    )

    @Test
    fun pinModeResolutionMatchesWebFallbackRules() {
        assertEquals(
            QuestionImagePinMode.SPLIT,
            QuestionImageCompareSupport.resolveEffectiveMode(QuestionImagePinMode.SPLIT, canSplit = true)
        )
        assertEquals(
            QuestionImagePinMode.STICKY,
            QuestionImageCompareSupport.resolveEffectiveMode(QuestionImagePinMode.SPLIT, canSplit = false)
        )
        assertEquals(
            QuestionImagePinMode.STICKY,
            QuestionImageCompareSupport.resolveEffectiveMode(QuestionImagePinMode.STICKY, canSplit = false)
        )
        assertEquals(
            QuestionImagePinMode.FLOAT,
            QuestionImageCompareSupport.resolveEffectiveMode(QuestionImagePinMode.SPLIT, canSplit = true, forceFloat = true)
        )
        assertFalse(QuestionImageCompareSupport.canUseSplitMode(668, isLandscapeTwoPane = false))
        assertFalse(QuestionImageCompareSupport.canUseSplitMode(800, isLandscapeTwoPane = true))
        assertTrue(QuestionImageCompareSupport.canUseSplitMode(1069, isLandscapeTwoPane = true))
        assertEquals(QuestionImagePinMode.FLOAT, QuestionImagePinMode.fromStorageKey("float"))
        assertEquals(QuestionImagePinMode.STICKY, QuestionImagePinMode.fromStorageKey("unknown"))
    }

    @Test
    fun stemVisibleImagesExcludesAnalysisImagesAndKeepsTailFallback() {
        val a = img("img_0001", "/files/q_assets/a.png", 1)
        val analysisImg = img("img_0002", "/files/q_assets/b.png", 2)
        val tail = img("img_0003", "/files/q_assets/c.png", 3)
        val result = QuestionImageCompareSupport.stemVisibleImages(
            questionText = "题干图 [[SHIROHA_IMAGE:img_0001]]",
            analysisText = "解析图 [[SHIROHA_IMAGE:img_0002]]",
            images = listOf(analysisImg, tail, a)
        )
        assertEquals(listOf("/files/q_assets/a.png", "/files/q_assets/c.png"), result.map { it.localPath })
    }

    @Test
    fun clampFloatOffsetKeepsHeaderReachableInsideViewport() {
        val (x, y) = QuestionImageCompareSupport.clampFloatOffset(
            offsetX = 5000f,
            offsetY = -200f,
            containerWidthPx = 2000,
            containerHeightPx = 1500,
            dockWidthPx = 800,
            dockHeightPx = 500,
            marginPx = 8f
        )
        assertTrue(x in 8..(2000 - 400))
        assertTrue(y >= 8)
        assertTrue(y < 1500)
    }
}
