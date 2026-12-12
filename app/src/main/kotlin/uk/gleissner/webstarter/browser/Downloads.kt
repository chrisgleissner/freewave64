package uk.gleissner.webstarter.browser

import android.app.AlertDialog
import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.webkit.URLUtil
import uk.gleissner.webstarter.ui.toast

/** Asks before handing a web download to the system download service. */
internal fun confirmDownload(context: Context, url: String, disposition: String?, mime: String?) {
    if (!WebAddress.isValid(url)) { context.toast("This download requires a direct web link"); return }
    val name = URLUtil.guessFileName(url, disposition, mime)
    AlertDialog.Builder(context).setTitle("Download file").setMessage(name)
        .setPositiveButton("Download") { _, _ ->
            try {
                val request = DownloadManager.Request(Uri.parse(url)).setTitle(name)
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                context.getSystemService(DownloadManager::class.java).enqueue(request)
                context.toast("Download queued")
            } catch (_: RuntimeException) { context.toast("The system download service is unavailable") }
        }.setNegativeButton("Cancel", null).show()
}
