package com.zinou.voice

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context

/** فحص دوري (كل 15 دقيقة): إذا أوقف النظام المساعد يُعاد تشغيله */
class KeepAliveJob : JobService() {
    override fun onStartJob(params: JobParameters?): Boolean {
        if (!VoiceService.running) ZinouApp.autoStart(this)
        return false
    }
    override fun onStopJob(params: JobParameters?) = true

    companion object {
        fun schedule(c: Context) {
            val js = c.getSystemService(JobScheduler::class.java) ?: return
            if (js.getPendingJob(77) != null) return
            js.schedule(JobInfo.Builder(77, ComponentName(c, KeepAliveJob::class.java))
                .setPeriodic(15 * 60 * 1000L)
                .setPersisted(true)
                .build())
        }
    }
}
