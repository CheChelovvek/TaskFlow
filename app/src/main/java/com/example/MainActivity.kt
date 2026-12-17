package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.ai.configureAppCheck
import com.example.notifications.ReminderScheduler
import com.example.ui.TaskFlowApp

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    configureAppCheck(this, intent)
    enableEdgeToEdge()
    val deepLinkTaskId =
      intent?.getLongExtra(ReminderScheduler.EXTRA_TASK_ID, -1L)?.takeIf { it > 0L }
    setContent {
      TaskFlowApp(initialTaskId = deepLinkTaskId)
    }
  }
}
