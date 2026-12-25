package dev.njtechdev.essentialkeytools.settings

/**
 * Where the key-press depression overlay animation is drawn: hugging either the left or right
 * bezel, mimicking an iPhone-style depression right next to a physical side button.
 */
enum class KeyPressAnimationPosition(val storageValue: Int) {
    LEFT(0),
    RIGHT(1);

    /** True when the graphic hugs the left edge rather than the right. */
    val isLeft: Boolean get() = this == LEFT

    /** True when the graphic hugs the right edge rather than the left. */
    val isRight: Boolean get() = this == RIGHT

    companion object {
        internal fun fromStorageValue(value: Int?): KeyPressAnimationPosition =
            entries.firstOrNull { it.storageValue == value } ?: LEFT
    }
}
