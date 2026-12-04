package com.example.funhub_dev;

import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Small background/UI-thread helper used by every screen. */
public final class AppExecutors {
    private static final ExecutorService IO = Executors.newFixedThreadPool(4);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private AppExecutors() {
    }

    public static void io(Runnable work) {
        IO.execute(work);
    }

    public static void main(Runnable work) {
        MAIN.post(work);
    }
}
