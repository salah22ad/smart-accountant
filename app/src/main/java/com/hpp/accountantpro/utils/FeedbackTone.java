package com.hpp.accountantpro.utils;

import android.content.Context;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.*;

public final class FeedbackTone {
    private static long last;
    public static void play(Context ctx, boolean warning) {
        AudioManager audio=ctx.getSystemService(AudioManager.class);
        long now=SystemClock.elapsedRealtime();
        if (audio==null || audio.getRingerMode()!=AudioManager.RINGER_MODE_NORMAL ||
                audio.getStreamVolume(AudioManager.STREAM_NOTIFICATION)==0 || now-last<1500) return;
        last=now;
        try {
            ToneGenerator generator=new ToneGenerator(AudioManager.STREAM_NOTIFICATION,55);
            new Handler(Looper.getMainLooper()).postDelayed(generator::release,600);
            generator.startTone(warning?ToneGenerator.TONE_PROP_NACK:ToneGenerator.TONE_PROP_ACK,220);
        } catch (RuntimeException ignored) { /* Audio unavailable. */ }
    }
}
