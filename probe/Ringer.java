package dev.test.ringer;

import android.app.*;
import android.content.*;
import android.media.*;
import android.media.session.*;
import android.os.*;
import android.util.Log;
import android.view.KeyEvent;

/** Stand-in for a ringing Adhan: an alarm sound (silence), and a volume session in one of several ways. RING --es v <variant>, STOP. */
public class Ringer extends Service {
    static final String TAG = "Ringer";
    private AudioTrack track; private MediaSession session; private AudioFocusRequest focus; private String v = "none";
    private final Handler main = new Handler(Looper.getMainLooper());

    public static class Button extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            KeyEvent k = i.getParcelableExtra(Intent.EXTRA_KEY_EVENT);
            Log.i(TAG, "own receiver button " + (k == null ? "?" : k.getKeyCode() + " action " + k.getAction()));
            // What an ordinary app can do with it: hand the event to the other app's receiver itself.
            Intent on = new Intent(Intent.ACTION_MEDIA_BUTTON).setComponent(new ComponentName("dev.test.otherplayer", "dev.test.otherplayer.OtherPlayer$Button")).putExtra(Intent.EXTRA_KEY_EVENT, k);
            try { c.sendBroadcast(on); Log.i(TAG, "handed on"); } catch (Exception e) { Log.i(TAG, "handing on failed: " + e); }
        }
    }

    @Override public IBinder onBind(Intent i) { return null; }

    private void open(boolean playing) {
        session = new MediaSession(this, "Ringer");
        session.setCallback(new MediaSession.Callback() {
            @Override public boolean onMediaButtonEvent(Intent i) { Log.i(TAG, "session got the media button"); return true; }
        }, main);
        if (v.equals("mbr-other")) try {
            session.setMediaButtonReceiver(PendingIntent.getBroadcast(this, 0, new Intent(Intent.ACTION_MEDIA_BUTTON).setComponent(new ComponentName("dev.test.otherplayer", "dev.test.otherplayer.OtherPlayer$Button")), PendingIntent.FLAG_MUTABLE));
            Log.i(TAG, "mbr-other accepted");
        } catch (Exception e) { Log.i(TAG, "mbr-other refused: " + e); }
        if (v.equals("mbr-own")) session.setMediaButtonReceiver(PendingIntent.getBroadcast(this, 0, new Intent(Intent.ACTION_MEDIA_BUTTON).setClass(this, Button.class), PendingIntent.FLAG_MUTABLE));
        session.setPlaybackToRemote(new VolumeProvider(VolumeProvider.VOLUME_CONTROL_RELATIVE, 1, 0) {
            @Override public void onAdjustVolume(int d) { Log.i(TAG, "volume key " + d); }
        });
        if (playing) state(v.equals("buffering") ? PlaybackState.STATE_BUFFERING : PlaybackState.STATE_PLAYING);
        session.setActive(true);
    }
    private void state(int s) { session.setPlaybackState(new PlaybackState.Builder().setState(s, -1, 1f).build()); }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("r", "Ring", NotificationManager.IMPORTANCE_LOW));
        startForeground(1, new Notification.Builder(this, "r").setSmallIcon(android.R.drawable.ic_lock_idle_alarm).setContentTitle("Ring").build());
        AudioManager am = getSystemService(AudioManager.class);
        if ("STOP".equals(i.getAction())) {
            if (v.equals("release-late")) { quiet(am); main.postDelayed(this::drop, 1500); main.postDelayed(this::stopSelf, 2000); }
            else { drop(); quiet(am); stopSelf(); }
            Log.i(TAG, "stopped " + v);
            return START_NOT_STICKY;
        }
        v = i.getStringExtra("v") == null ? "none" : i.getStringExtra("v");
        try { Log.i(TAG, "holder of the button, asked by an ordinary app: '" + MediaSessionManager.class.getMethod("getMediaKeyEventSessionPackageName").invoke(getSystemService(MediaSessionManager.class)) + "'"); }
        catch (Throwable e) { Log.i(TAG, "holder of the button: " + e + " / " + e.getCause()); }
        try { Log.i(TAG, "the last receiver, read by an ordinary app: '" + android.provider.Settings.Secure.getString(getContentResolver(), "media_button_receiver") + "'"); }
        catch (Throwable e) { Log.i(TAG, "the last receiver: " + e); }
        boolean before = v.equals("before") || v.equals("buffering") || v.startsWith("mbr") || v.equals("release-late") || v.equals("short");
        if (before) open(true);
        if (v.equals("late-state")) open(false);
        focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(alarm()).setOnAudioFocusChangeListener(c -> {}).build();
        am.requestAudioFocus(focus);
        int size = 88200;
        track = new AudioTrack.Builder().setAudioAttributes(alarm())
            .setAudioFormat(new AudioFormat.Builder().setSampleRate(44100).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(size).build();
        track.write(new byte[size], 0, size); track.setLoopPoints(0, size / 2, -1); track.play();
        if (v.equals("after")) main.postDelayed(() -> open(true), 1000);
        if (v.equals("late-state")) main.postDelayed(() -> state(PlaybackState.STATE_PLAYING), 1000);
        if (v.equals("short")) main.postDelayed(this::drop, 1500);
        Log.i(TAG, "rings " + v);
        return START_NOT_STICKY;
    }
    private AudioAttributes alarm() { return new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(); }
    private void drop() { if (session != null) { session.release(); session = null; } }
    private void quiet(AudioManager am) { if (track != null) { track.stop(); track.release(); track = null; } if (focus != null) am.abandonAudioFocusRequest(focus); focus = null; }
}
