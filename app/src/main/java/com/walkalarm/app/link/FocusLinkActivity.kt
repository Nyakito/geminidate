package com.walkalarm.app.link

import android.app.Activity
import android.os.Bundle
import com.walkalarm.app.MainActivity
import com.walkalarm.app.core.Link

/**
 * GeminiDate's way in: "focus on this task" opens NovaMode's setup with the
 * task's title as its name; the session's focused time goes back to the task. Protected by the shared signature permission;
 * shows nothing itself.
 */
class FocusLinkActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val name = Link.focusName(intent.getStringExtra(Link.EXTRA_NAME).orEmpty())
        startActivity(
            MainActivity.intent(this, MainActivity.TAB_TIMER)
                .putExtra(MainActivity.EXTRA_NOVA_SETUP, true)
                .putExtra(MainActivity.EXTRA_NOVA_NAME, name)
                .putExtra(MainActivity.EXTRA_NOVA_TASK, intent.getLongExtra(Link.EXTRA_TASK_ID, -1))
        )
        finish()
    }
}
