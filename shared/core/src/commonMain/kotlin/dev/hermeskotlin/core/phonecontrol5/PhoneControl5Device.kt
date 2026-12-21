package dev.hermeskotlin.core.phonecontrol5

/**
 * What the settings page needs of the phone for the separate screen (registered by the Android app, full build; absent
 * on the desktop, in the foss build and in previews).
 */
interface PhoneControl5Device {
    /** Whether this phone's Android runs the separate screen, and why not when it can't. */
    fun support(): PhoneControl5Support

    /** The separate screen while one is open. */
    val screens: PhoneControl5Screens

    /** Opens the live view of the separate screen. */
    fun watch()
}
