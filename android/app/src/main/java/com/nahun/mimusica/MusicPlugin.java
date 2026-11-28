package com.nahun.mimusica;

import android.Manifest;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.MediaStore;
import android.util.Base64;
import android.util.Size;
import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;

@CapacitorPlugin(
    name = "Music",
    permissions = {
        @Permission(alias = "audio", strings = { Manifest.permission.READ_MEDIA_AUDIO }),
        @Permission(alias = "storage", strings = { Manifest.permission.READ_EXTERNAL_STORAGE })
    }
)
public class MusicPlugin extends Plugin {

    private MediaPlayer player;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            emit();
            if (player != null && player.isPlaying()) {
                handler.postDelayed(this, 500);
            }
        }
    };

    private String alias() {
        return Build.VERSION.SDK_INT >= 33 ? "audio" : "storage";
    }

    private boolean granted() {
        return getPermissionState(alias()) == PermissionState.GRANTED;
    }

    @PluginMethod
    public void requestAccess(PluginCall call) {
        if (granted()) {
            JSObject r = new JSObject();
            r.put("granted", true);
            call.resolve(r);
            return;
        }
        requestPermissionForAlias(alias(), call, "accessCallback");
    }

    @PermissionCallback
    private void accessCallback(PluginCall call) {
        JSObject r = new JSObject();
        r.put("granted", granted());
        call.resolve(r);
    }

    @PluginMethod
    public void getSongs(PluginCall call) {
        if (!granted()) {
            call.reject("Sin permiso para leer la música");
            return;
        }
        new Thread(() -> {
            JSArray songs = new JSArray();
            String[] proj = {
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.ALBUM,
                MediaStore.Audio.Media.ALBUM_ID,
                MediaStore.Audio.Media.DURATION
            };
            String sel = MediaStore.Audio.Media.IS_MUSIC + " != 0";
            try (
                Cursor c = getContext()
                    .getContentResolver()
                    .query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, proj, sel, null, MediaStore.Audio.Media.TITLE + " ASC")
            ) {
                if (c != null) {
                    while (c.moveToNext()) {
                        JSObject o = new JSObject();
                        o.put("id", String.valueOf(c.getLong(0)));
                        o.put("title", clean(c.getString(1), "Sin título"));
                        o.put("artist", clean(c.getString(2), "Artista desconocido"));
                        o.put("album", clean(c.getString(3), "Sin álbum"));
                        o.put("albumId", String.valueOf(c.getLong(4)));
                        o.put("duration", c.getLong(5));
                        songs.put(o);
                    }
                }
                JSObject r = new JSObject();
                r.put("songs", songs);
                call.resolve(r);
            } catch (Exception e) {
                call.reject(e.getMessage());
            }
        }).start();
    }

    private String clean(String s, String fallback) {
        if (s == null || s.trim().isEmpty() || s.equals("<unknown>")) return fallback;
        return s;
    }

    @PluginMethod
    public void getArt(PluginCall call) {
        String id = call.getString("id");
        String albumId = call.getString("albumId");
        new Thread(() -> {
            JSObject r = new JSObject();
            Bitmap b = null;
            ContentResolver cr = getContext().getContentResolver();
            try {
                if (Build.VERSION.SDK_INT >= 29 && id != null) {
                    Uri u = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, Long.parseLong(id));
                    b = cr.loadThumbnail(u, new Size(256, 256), null);
                } else if (albumId != null) {
                    Uri u = ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), Long.parseLong(albumId));
                    try (InputStream is = cr.openInputStream(u)) {
                        b = BitmapFactory.decodeStream(is);
                    }
                    if (b != null) b = Bitmap.createScaledBitmap(b, 256, 256, true);
                }
            } catch (Exception ignored) {}
            if (b != null) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                b.compress(Bitmap.CompressFormat.JPEG, 80, out);
                r.put("art", "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP));
            }
            call.resolve(r);
        }).start();
    }

    @PluginMethod
    public void play(PluginCall call) {
        String id = call.getString("id");
        if (id == null) {
            call.reject("Falta el id");
            return;
        }
        handler.post(() -> {
            try {
                release();
                player = new MediaPlayer();
                player.setAudioAttributes(
                    new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                );
                player.setWakeMode(getContext(), PowerManager.PARTIAL_WAKE_LOCK);
                player.setDataSource(
                    getContext(),
                    ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, Long.parseLong(id))
                );
                player.setOnPreparedListener(mp -> {
                    mp.start();
                    handler.removeCallbacks(tick);
                    handler.post(tick);
                });
                player.setOnCompletionListener(mp -> {
                    emit();
                    notifyListeners("ended", new JSObject());
                });
                player.setOnErrorListener((mp, what, extra) -> {
                    notifyListeners("error", new JSObject());
                    return true;
                });
                player.prepareAsync();
                call.resolve();
            } catch (Exception e) {
                call.reject(e.getMessage());
            }
        });
    }

    @PluginMethod
    public void pause(PluginCall call) {
        handler.post(() -> {
            if (player != null && player.isPlaying()) player.pause();
            emit();
            call.resolve();
        });
    }

    @PluginMethod
    public void resume(PluginCall call) {
        handler.post(() -> {
            if (player != null && !player.isPlaying()) {
                player.start();
                handler.removeCallbacks(tick);
                handler.post(tick);
            }
            call.resolve();
        });
    }

    @PluginMethod
    public void seek(PluginCall call) {
        Double ms = call.getDouble("ms", 0.0);
        handler.post(() -> {
            if (player != null) {
                try {
                    player.seekTo(ms.intValue());
                } catch (Exception ignored) {}
            }
            emit();
            call.resolve();
        });
    }

    private void emit() {
        JSObject o = new JSObject();
        boolean playing = false;
        int pos = 0;
        int dur = 0;
        if (player != null) {
            try {
                playing = player.isPlaying();
                pos = player.getCurrentPosition();
                dur = player.getDuration();
            } catch (Exception ignored) {}
        }
        o.put("playing", playing);
        o.put("position", pos);
        o.put("duration", Math.max(dur, 0));
        notifyListeners("state", o);
    }

    private void release() {
        handler.removeCallbacks(tick);
        if (player != null) {
            try {
                player.release();
            } catch (Exception ignored) {}
            player = null;
        }
    }

    @Override
    protected void handleOnDestroy() {
        release();
    }
}
