package dev.taskdesk.mobile.ui

import android.net.Uri
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.ViewModelProvider
import dev.taskdesk.mobile.MainActivity
import dev.taskdesk.mobile.Store
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The files in a chat's reply box when the phone turns, which restarts the activity (the real screen, in the demo). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ChatFilesTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val store: Store get() = ViewModelProvider(compose.activity)[Store::class.java]

    private fun settle() {
        repeat(10) { compose.mainClock.advanceTimeByFrame() }
        compose.waitForIdle()
    }

    /** The demo with a file in the reply box of its first chat; the ids of that chat and of another one. */
    private fun chatWithFile(): Pair<String, String> {
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { store.tryDemo() }
        repeat(50) { if (store.tasks.value.count { it.status != "archived" } < 2) settle() }
        val (chat, other) = store.tasks.value.filter { it.status != "archived" }.map { it.id }
        compose.runOnUiThread {
            store.open(chat)
            store.sharedInto.value = chat to Store.Shared("", listOf(Uri.parse("content://files/plan.txt")))
        }
        repeat(50) { if (store.sharedInto.value != null) settle() }
        settle()
        compose.onNodeWithText("plan.txt").assertExists()
        return chat to other
    }

    @Test
    fun aChatKeepsItsFiles() {
        chatWithFile()
        compose.activityRule.scenario.recreate()
        settle()
        compose.onNodeWithText("plan.txt").assertExists()
    }

    /** A notification can open another chat right as the activity restarts. */
    @Test
    fun theFilesStayOutOfAnotherChat() {
        val (_, other) = chatWithFile()
        compose.activityRule.scenario.onActivity { store.open(other) }
        compose.activityRule.scenario.recreate()
        settle()
        compose.onNodeWithText("plan.txt").assertDoesNotExist()
    }
}
