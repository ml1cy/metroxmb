package com.metrolist.android.xmb

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.metrolist.shared.xmb.logs.XmbLogs
import com.metrolist.shared.xmb.logs.xmbLogFileName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Android's logs for the XMB's Logs page: the report is saved where the user picks (Android keeps no log files of its own). */
@Composable
internal fun rememberAndroidXmbLogs(): XmbLogs {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<Pair<String, (Boolean?) -> Unit>?>(null) }
    val save =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
            val (report, done) = pending ?: return@rememberLauncherForActivityResult
            pending = null
            if (uri == null) return@rememberLauncherForActivityResult done(null)
            scope.launch {
                val saved =
                    withContext(Dispatchers.IO) {
                        runCatching {
                            context.contentResolver.openOutputStream(uri)?.use { it.write(report.encodeToByteArray()) } != null
                        }.getOrDefault(false)
                    }
                done(saved)
            }
        }
    return remember(save) {
        object : XmbLogs {
            override val platform: String =
                "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), ${Build.MANUFACTURER} ${Build.MODEL}"

            override fun export(
                report: String,
                done: (Boolean?) -> Unit,
            ) {
                pending = report to done
                runCatching { save.launch(xmbLogFileName(System.currentTimeMillis())) }.onFailure {
                    pending = null
                    done(false)
                }
            }
        }
    }
}
