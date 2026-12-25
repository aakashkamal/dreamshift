package dev.taskdesk.mobile.ui

import android.Manifest
import android.app.Application
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider
import dev.taskdesk.mobile.Store
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Turning the phone restarts the activity: the files attached to a new chat stay, also a photo taken meanwhile. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class AttachedFilesTest {
    @get:Rule
    val compose = createComposeRule()

    /** Stands in for the file picker and the camera app: a test answers the last request itself. */
    private var request = 0
    private val apps = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                request = requestCode
            }
        }
    }

    private fun newChat(shared: Store.Shared? = null) = StateRestorationTester(compose).also { turn ->
        turn.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides apps) {
                NewTaskScreen(
                    folders = emptyList(), places = emptyList(), models = emptyList(), providers = emptyList(), favorites = emptyList(),
                    onToggleFavorite = {}, sending = false, error = null, offline = false, voiceOn = false, shared = shared,
                    onBack = {}, onDictate = { _, _ -> }, onStart = {},
                )
            }
        }
    }

    private fun attach(from: String) {
        compose.onNodeWithContentDescription("Attach").performClick()
        compose.onNodeWithText(from).performClick()
    }

    private fun answer(result: Any) = compose.runOnIdle { apps.activityResultRegistry.dispatchResult(request, result) }

    @Test
    fun aNewChatKeepsItsFilesWhenThePhoneTurns() {
        val turn = newChat()
        attach("File")
        answer(listOf(Uri.parse("content://files/Q3%20%231%20%C3%BC.pdf"), Uri.parse("content://files/plan.txt")))
        turn.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Q3 #1 ü.pdf").assertExists()
        compose.onNodeWithText("plan.txt").assertExists()
    }

    @Test
    fun aSharedFileThatWasRemovedStaysRemoved() {
        val turn = newChat(Store.Shared("", listOf(Uri.parse("content://files/plan.txt"))))
        compose.onNodeWithContentDescription("Remove").performClick()
        turn.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("plan.txt").assertDoesNotExist()
    }

    @Test
    fun aPhotoArrivesWhenThePhoneTurnedInTheCamera() {
        shadowOf(ApplicationProvider.getApplicationContext<Application>()).grantPermissions(Manifest.permission.CAMERA)
        val turn = newChat()
        attach("Camera")
        turn.emulateSavedInstanceStateRestore()
        answer(true)
        assertEquals(1, compose.onAllNodesWithContentDescription("Remove").fetchSemanticsNodes().size)
    }
}
