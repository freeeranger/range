package dev.freeranger.range.ui.update

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

/**
 * Checks for updates in the background: once a day, and soon after the app starts if it hasn't
 * checked in a while. Both wait for a network connection.
 */
class UpdateJobService : JobService() {
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        work = RangeUpdates.scope.launch {
            if (params.jobId == DAILY || RangeUpdates.isStale(applicationContext)) {
                RangeUpdates.checkInBackground(applicationContext)
            }
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        work?.cancel()
        return true
    }

    companion object {
        private const val DAILY = 0x5a6e_0001
        private const val ON_START = 0x5a6e_0002

        fun schedule(context: Context) {
            val scheduler = context.getSystemService(JobScheduler::class.java)
            val service = ComponentName(context, UpdateJobService::class.java)
            if (scheduler.getPendingJob(DAILY) == null) {
                scheduler.schedule(
                    JobInfo.Builder(DAILY, service)
                        .setPeriodic(TimeUnit.DAYS.toMillis(1), TimeUnit.HOURS.toMillis(6))
                        .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                        .setPersisted(true)
                        .build(),
                )
            }
            scheduler.schedule(
                JobInfo.Builder(ON_START, service)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .build(),
            )
        }
    }
}
