package com.checkpointalerts.app

import android.app.Application
import com.checkpointalerts.app.work.HourlyReminderWorker
import com.checkpointalerts.app.work.NotificationHelper
import com.checkpointalerts.app.work.RefreshWorker
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

class CheckpointApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // pdfbox-android cannot read a PDF until its bundled resources
        // (glyphlist.txt, cmap files) are loaded. Without this call
        // PDDocument.load / PDFTextStripper fail, the parse returns
        // nothing, and the list stays empty even though the download
        // worked — the v1.3/1.3.1 empty-list bug. Must run before any
        // PDF work, including the background worker (same process, so
        // Application.onCreate always runs first).
        PDFBoxResourceLoader.init(this)
        NotificationHelper.createChannel(this)
        RefreshWorker.enqueuePeriodic(this)
        // Hourly reminders run only when the toggle is on; sync makes the
        // scheduled work match the setting (e.g. after an update).
        HourlyReminderWorker.sync(this)
    }
}
