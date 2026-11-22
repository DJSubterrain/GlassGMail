package com.glassmail;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;

/** Refreshes the widget's emails every so often, even when the app is closed. */
public class SyncJobService extends JobService {
    private static final int JOB_ID = 1;

    static void schedule(Context c) {
        int idx = Prefs.clamp(Prefs.get(c).getInt(Prefs.KEY_INTERVAL, Prefs.DEF_INTERVAL), 0, Prefs.INTERVALS.length - 1);
        long ms = Prefs.INTERVALS[idx] * 60_000L;
        try {
            if (ms < 15 * 60_000L) {
                cancelJob(c);
                AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
                if (am != null) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC, System.currentTimeMillis() + ms, alarmIntent(c));
                }
                return;
            }
            cancelAlarm(c);
            JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (js == null) {
                return;
            }
            JobInfo old = js.getPendingJob(JOB_ID);
            if (old != null && old.getIntervalMillis() == ms) {
                return;
            }
            js.schedule(new JobInfo.Builder(JOB_ID, new ComponentName(c, SyncJobService.class))
                    .setPeriodic(ms)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPersisted(true)
                    .build());
        } catch (RuntimeException e) {
            CrashLog.record(c, "could not schedule background refresh", e);
        }
    }

    private static PendingIntent alarmIntent(Context c) {
        Intent i = new Intent(c, MailWidget.class).setAction(MailWidget.ACTION_TICK);
        return PendingIntent.getBroadcast(c, 9, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private static void cancelAlarm(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am != null) {
            am.cancel(alarmIntent(c));
        }
    }

    private static void cancelJob(Context c) {
        JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (js != null) {
            js.cancel(JOB_ID);
        }
    }

    static void cancel(Context c) {
        cancelJob(c);
        cancelAlarm(c);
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
