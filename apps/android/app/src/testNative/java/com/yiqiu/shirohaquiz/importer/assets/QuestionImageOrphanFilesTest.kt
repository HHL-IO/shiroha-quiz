package com.yiqiu.shirohaquiz.importer.assets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class QuestionImageOrphanFilesTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun writeImage(subDir: String, name: String, bytes: ByteArray = byteArrayOf(1, 2, 3), ageMs: Long = 0L): File {
        val dir = File(tempFolder.root, "files/question_assets/$subDir").apply { mkdirs() }
        val file = File(dir, name).apply { writeBytes(bytes) }
        if (ageMs > 0) file.setLastModified(System.currentTimeMillis() - ageMs)
        return file
    }

    @Test
    fun cleanupRemovesOnlyUnreferencedFilesAndPrunesEmptyDirs() {
        val root = File(tempFolder.root, "files/question_assets")
        val keptByBank = writeImage("paste_1", "img_0001.png", byteArrayOf(1, 2, 3, 4))
        val orphanDraft = writeImage("paste_2", "img_0002.png", byteArrayOf(5, 6, 7, 8, 9))
        val nonImage = File(tempFolder.root, "files/question_assets/paste_keep_notes/notes.json").apply {
            parentFile.mkdirs()
            writeText("keep")
        }

        val corpus = "题库图片路径为 ${keptByBank.absolutePath} 结束"
        val scan = QuestionImageAssetManager.scanOrphanFiles(root, corpus)
        assertEquals(1, scan.orphanCount)
        assertEquals(5L, scan.reclaimableBytes)
        assertEquals(2, scan.totalImageCount)

        val result = QuestionImageAssetManager.cleanupOrphanFiles(root, corpus)
        assertEquals(1, result.deletedCount)
        assertEquals(5L, result.reclaimedBytes)
        assertTrue(keptByBank.isFile)
        assertFalse(orphanDraft.exists())
        assertTrue("Non-image files must never be deleted by orphan cleanup", nonImage.exists())
        assertFalse("Empty orphan directory should be pruned", orphanDraft.parentFile.exists())
        assertTrue(root.isDirectory)
    }

    @Test
    fun activeDraftPathsAndMinAgeGuardProtectUnsavedImages() {
        val root = File(tempFolder.root, "files/question_assets")
        val draftPathProtected = writeImage("paste_draft", "img_0001.png")
        val freshUnregistered = writeImage("paste_fresh", "img_0002.png")
        val staleOrphan = writeImage("paste_old", "img_0003.png", ageMs = 2 * 3600_000L)

        val result = QuestionImageAssetManager.cleanupOrphanFiles(
            rootDir = root,
            referenceCorpus = "",
            protectedPaths = setOf(draftPathProtected.absolutePath),
            minAgeMs = 3600_000L,
            nowMs = System.currentTimeMillis()
        )
        assertEquals(1, result.deletedCount)
        assertTrue(draftPathProtected.isFile)
        assertTrue(freshUnregistered.isFile)
        assertFalse(staleOrphan.exists())
    }

    @Test
    fun relativeQuestionAssetsSuffixMatchesSymlinkedAbsolutePaths() {
        val file = writeImage("paste_sym", "img_0007.png")
        val root = File(tempFolder.root, "files/question_assets")
        // 模拟 /data/user/0 与 /data/data 软链前缀差异：相对后缀 question_assets/... 应命中。
        val symlinkStyleCorpus = "/data/user/0/com.reqir.shirohaquiz.plus/files/question_assets/paste_sym/img_0007.png"
        val scan = QuestionImageAssetManager.scanOrphanFiles(root, symlinkStyleCorpus)
        assertEquals(0, scan.orphanCount)
        assertTrue(file.isFile)
    }
}
