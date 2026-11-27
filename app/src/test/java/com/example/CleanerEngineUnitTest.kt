package com.example

import com.example.data.model.FileCategory
import com.example.data.model.ScannedFileItem
import com.example.data.model.formatBytes
import com.example.data.scanner.ImageSimilarityEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class CleanerEngineUnitTest {

    @Test
    fun sha256MatchesIdenticalStreamsAndDiffersForModifiedBytes() {
        val hashA = ImageSimilarityEngine.computeSha256(ByteArrayInputStream("smart-ai-cleaner".toByteArray()))
        val hashB = ImageSimilarityEngine.computeSha256(ByteArrayInputStream("smart-ai-cleaner".toByteArray()))
        val hashC = ImageSimilarityEngine.computeSha256(ByteArrayInputStream("smart-ai-cleaner!".toByteArray()))

        assertEquals(hashA, hashB)
        assertTrue(hashA.length == 64)
        assertFalse(hashA == hashC)
    }

    @Test
    fun hammingDistanceAndSimilarityPercentWorkAccurately() {
        val h1 = 0b11110000L
        val h2 = 0b11110011L
        assertEquals(2, ImageSimilarityEngine.hammingDistance(h1, h2))
        assertEquals(96, ImageSimilarityEngine.similarityPercent(h1, h2))
    }

    @Test
    fun qualityScorePrefersFavoritesAndHigherResolutionSharpPhotos() {
        val blurrySmall = ScannedFileItem(
            uriString = "content://a",
            name = "a.jpg",
            sizeBytes = 500_000,
            lastModified = 1000L,
            mimeType = "image/jpeg",
            locationLabel = "DCIM",
            category = FileCategory.PHOTOS,
            width = 1280,
            height = 720,
            sharpnessScore = 80.0
        )
        val sharpLarge = blurrySmall.copy(
            uriString = "content://b",
            name = "b.jpg",
            sizeBytes = 4_000_000,
            width = 4032,
            height = 3024,
            sharpnessScore = 1200.0
        )
        val favoritePhoto = blurrySmall.copy(uriString = "content://c", isFavorite = true)

        assertTrue(
            ImageSimilarityEngine.computeQualityScore(sharpLarge) >
                ImageSimilarityEngine.computeQualityScore(blurrySmall)
        )
        assertTrue(
            ImageSimilarityEngine.computeQualityScore(favoritePhoto) >
                ImageSimilarityEngine.computeQualityScore(sharpLarge)
        )
    }

    @Test
    fun formatBytesProducesHumanReadableUnits() {
        assertEquals("0 B", formatBytes(0))
        assertEquals("512 B", formatBytes(512))
        assertEquals("1 KB", formatBytes(1024))
        assertEquals("1 MB", formatBytes(1024L * 1024L))
        assertEquals("1.00 GB", formatBytes(1024L * 1024L * 1024L))
    }
}
