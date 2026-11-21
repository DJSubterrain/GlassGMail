package com.glassmail;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

/** Refreshes the widget's emails every so often, even when the app is closed. */
public class SyncJobService extends JobService {
    private static final int JOB_ID = 1;

    static void schedule(Context c) {
        JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (js == null) {
            return;
        }
        int idx = Prefs.clamp(Prefs.get(c).getInt(Prefs.KEY_INTERVAL, 1), 0, Prefs.INTERVALS.length - 1);
        long ms = Prefs.INTERVALS[idx] * 60_000L;
        try {
            js.schedule(new JobInfo.Builder(JOB_ID, new ComponentName(c, SyncJobService.class))
                    .setPeriodic(ms)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPersisted(true)
                    .build());
        } catch (RuntimeException e) {
            // Background refresh is a nicety; the refresh arrow and opening the widget still work.
            CrashLog.record(c, "could not schedule background refresh", e);
        }
    }

    static void cancel(Context c) {
        JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (js != null) {
            js.cancel(JOB_ID);
        }
    }

    @Override
    public boolean onStartJob(JobParameters params) {
        Syncer.async(this, (error, count) -> jobFinished(params, false));
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return false;
    }
}
