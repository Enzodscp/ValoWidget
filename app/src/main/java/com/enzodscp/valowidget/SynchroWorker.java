package com.enzodscp.valowidget;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import java.io.IOException;

public class SynchroWorker extends Worker {

    public SynchroWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    // Exécutée par WorkManager en arrière-plan, toutes les ~30 minutes
    @NonNull
    @Override
    public Result doWork() {
        try {
            Synchronisation.executerMaintenant(getApplicationContext());
            return Result.success();
        } catch (IOException e) {
            // Problème réseau : WorkManager réessaiera un peu plus tard
            return Result.retry();
        } catch (Exception e) {
            Log.e("SYNC", "Erreur de la synchro auto", e);
            return Result.failure();
        }
    }
}