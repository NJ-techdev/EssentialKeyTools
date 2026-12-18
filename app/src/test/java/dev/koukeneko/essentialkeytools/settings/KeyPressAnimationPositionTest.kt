package dev.koukeneko.essentialkeytools.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyPressAnimationPositionTest {

    @Test
    fun fromStorageValue_mapsEveryStoredValueBackToItsPosition() {
        KeyPressAnimationPosition.entries.forEach { position ->
            assertEquals(position, KeyPressAnimationPosition.fromStorageValue(position.storageValue))
        }
    }

    @Test
    fun fromStorageValue_unknownOrMissing_fallsBackToLeft() {
        assertEquals(KeyPressAnimationPosition.LEFT, KeyPressAnimationPosition.fromStorageValue(null))
        assertEquals(KeyPressAnimationPosition.LEFT, KeyPressAnimationPosition.fromStorageValue(-1))
        assertEquals(KeyPressAnimationPosition.LEFT, KeyPressAnimationPosition.fromStorageValue(9))
    }

    @Test
    fun isLeftAndIsRight_splitTheTwoPositions() {
        assertTrue(KeyPressAnimationPosition.LEFT.isLeft)
        assertTrue(!KeyPressAnimationPosition.LEFT.isRight)
        assertTrue(KeyPressAnimationPosition.RIGHT.isRight)
        assertTrue(!KeyPressAnimationPosition.RIGHT.isLeft)
    }
}
