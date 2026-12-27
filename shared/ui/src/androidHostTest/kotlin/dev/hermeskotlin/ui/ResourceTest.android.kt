package dev.hermeskotlin.ui

import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// JUnit inherits the runner. Android host tests need a Context to read the module's merged assets.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
actual abstract class ResourceTest actual constructor()
