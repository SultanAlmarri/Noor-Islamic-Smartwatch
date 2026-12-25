package dev.test.otherplayer;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.IBinder;
import android.util.Log;
import android.view.KeyEvent;

/**
 * Another app's music player, for tests of Minhad's alerts only (tools/devicetest/net_and_keys.sh): it "plays" silence as
 * music, has a media session and a media button receiver as music apps have, pauses when it loses the audio for a while
 * and goes on when it gets it back. It logs what it is told and does (tag OtherPlayer).
 * Actions: PLAY, PAUSE.
 */
public class OtherPlayer extends Service {
    static final String TAG = "OtherPlayer";
    private AudioTrack track;
    private MediaSession session;
    private AudioManager audio;
    private AudioFocusRequest focus;
    private boolean pausedByFocus;

    /** The headset's button while no session of ours has it: as music apps do, the service is started for it. */
    public static class Button extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            KeyEvent k = i.getParcelableExtra(Intent.EXTRA_KEY_EVENT);
            Log.i(TAG, "receiver button " + (k == null ? "?" : k.getKeyCode() + " action " + k.getAction()));
            if (k != null && k.getAction() == KeyEvent.ACTION_DOWN) c.startForegroundService(new Intent(c, OtherPlayer.class).setAction("PLAY"));
        }
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        audio = getSystemService(AudioManager.class);
        getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("p", "Player", NotificationManager.IMPORTANCE_LOW));
        int rate = 44100, size = rate * 2 * 2;
        track = new AudioTrack.Builder()
            .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(new AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(size).build();
        track.write(new byte[size], 0, size);
        track.setLoopPoints(0, size / 2, -1);
        focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
            .setOnAudioFocusChangeListener(change -> {
                Log.i(TAG, "focus " + change);
                if (change == AudioManager.AUDIOFOCUS_GAIN) { if (pausedByFocus) play("focus"); }
                else if (track.getPlayState() == AudioTrack.PLAYSTATE_PLAYING) { pause("focus"); pausedByFocus = true; }
            }).build();
        session = new MediaSession(this, "OtherPlayer");
        session.setMediaButtonReceiver(PendingIntent.getBroadcast(this, 0, new Intent(Intent.ACTION_MEDIA_BUTTON).setClass(this, Button.class), PendingIntent.FLAG_MUTABLE));
        session.setMetadata(new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, "Other").build());
        session.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { play("button"); }
            @Override public void onPause() { pause("button"); }
        });
        session.setActive(true);
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        startForeground(1, new Notification.Builder(this, "p").setSmallIcon(android.R.drawable.ic_media_play).setContentTitle("Other player")
            .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken())).build());
        if (i != null && "PAUSE".equals(i.getAction())) pause("command"); else play("command");
        return START_NOT_STICKY;
    }

    private void state(int s) {
        session.setPlaybackState(new PlaybackState.Builder().setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE)
            .setState(s, 0, s == PlaybackState.STATE_PLAYING ? 1f : 0f).build());
    }

    private void play(String why) {
        int got = pausedByFocus && why.equals("focus") ? 1 : audio.requestAudioFocus(focus);
        pausedByFocus = false;
        track.play(); state(PlaybackState.STATE_PLAYING);
        Log.i(TAG, "plays by " + why + " focus=" + got + " volume=" + audio.getStreamVolume(AudioManager.STREAM_MUSIC));
    }

    private void pause(String why) {
        track.pause(); state(PlaybackState.STATE_PAUSED);
        if (!why.equals("focus")) { pausedByFocus = false; }
        Log.i(TAG, "pauses by " + why);
    }

    @Override public void onDestroy() { track.release(); session.release(); super.onDestroy(); }
}
