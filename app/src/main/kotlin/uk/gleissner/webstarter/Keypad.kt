package uk.gleissner.webstarter

import android.view.InputDevice
import android.view.KeyEvent

/**
 * A flip phone's two soft keys can arrive as the Linux Menu and Back keys. The left one then
 * means Back and the right one Menu, the opposite of their Android names. The scan code and the
 * built-in keypad check leave a navigation-bar Back gesture and an external keyboard alone.
 */
internal object Keypad {
    private const val LINUX_KEY_MENU = 139
    private const val LINUX_KEY_BACK = 158

    fun isLeftSoftKey(event: KeyEvent) = event.keyCode == KeyEvent.KEYCODE_SOFT_LEFT ||
        (event.keyCode == KeyEvent.KEYCODE_MENU && event.scanCode == LINUX_KEY_MENU && isBuiltIn(event.device))

    fun isRightSoftKey(event: KeyEvent) = event.keyCode == KeyEvent.KEYCODE_SOFT_RIGHT ||
        (event.keyCode == KeyEvent.KEYCODE_BACK && event.scanCode == LINUX_KEY_BACK && isBuiltIn(event.device)) ||
        (event.keyCode == KeyEvent.KEYCODE_MENU && !isLeftSoftKey(event))

    private fun isBuiltIn(device: InputDevice?) = device != null && !device.isVirtual &&
        device.hasKeys(KeyEvent.KEYCODE_DPAD_UP).firstOrNull() == true
}
