package com.yourname.got.screens;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Music;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Texture;
import com.yourname.got.logic.util.GameLog;
import com.yourname.got.logic.util.MusicManager;
import com.yourname.got.logic.util.UserSettings;

import java.util.ArrayList;
import java.util.List;

/**
 * Plays animated frame-sequence clips (converted from MP4/GIF) or high-res cinematic artwork,
 * synchronized with optional English voiceover (.mp3) and automatic background music ducking.
 * Works both in IDE and inside a packaged JAR, and falls back gracefully if files are absent.
 */
public class CinematicMediaPlayer {
    private static final float CLIP_FPS = 15f;
    private static final int MAX_CLIP_FRAMES = 150;

    private final List<Texture> clipFrames = new ArrayList<>();
    private Texture stillTexture;
    private Music voiceTrack;
    private String loadedMediaKey = "";
    private String loadedVoiceKey = "";

    private float clipTime = 0f;
    private boolean voiceEnabled = true;
    private boolean paused = false;

    private boolean voiceFinished = true;

    /** Loads the visual (clip frames first, then still cinematic artwork) and optional voiceover for one scene. */
    public void loadScene(String mediaKey, String fallbackMediaKey, String voiceKey, MusicManager musicManager) {
        String key = (mediaKey == null) ? "" : mediaKey;
        if (!key.equals(loadedMediaKey)) {
            disposeVisuals();
            loadedMediaKey = key;
            if (!tryLoadClip(key)) {
                stillTexture = tryLoadStill(key);
                if (stillTexture == null && fallbackMediaKey != null && !fallbackMediaKey.isEmpty()) {
                    if (!tryLoadClip(fallbackMediaKey)) {
                        stillTexture = tryLoadStill(fallbackMediaKey);
                    }
                }
            }
            clipTime = 0f;
        }

        String vKey = (voiceKey == null) ? "" : voiceKey;
        if (!vKey.equals(loadedVoiceKey)) {
            disposeVoice(musicManager);
            loadedVoiceKey = vKey;
            if (!vKey.isEmpty()) {
                startVoice(vKey, musicManager);
            }
        }
    }

    private boolean tryLoadClip(String key) {
        if (key == null || key.isEmpty()) return false;
        // Probe sequential frames (frame_001.jpg ..) so this works even inside a packaged JAR.
        FileHandle first = Gdx.files.internal("cinematic/clips/" + key + "/frame_001.jpg");
        if (!first.exists()) return false;
        for (int i = 1; i <= MAX_CLIP_FRAMES; i++) {
            String path = String.format("cinematic/clips/%s/frame_%03d.jpg", key, i);
            FileHandle fh = Gdx.files.internal(path);
            if (!fh.exists()) break;
            try {
                Texture t = new Texture(fh);
                t.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
                clipFrames.add(t);
            } catch (RuntimeException e) {
                GameLog.error("Skipping unreadable clip frame " + path + ": " + e);
                break;
            }
        }
        return !clipFrames.isEmpty();
    }

    private Texture tryLoadStill(String key) {
        if (key == null || key.isEmpty()) return null;
        String path = "images/cinematic/" + key + ".jpg";
        try {
            FileHandle fh = Gdx.files.internal(path);
            if (!fh.exists()) return null;
            Texture t = new Texture(fh);
            t.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
            return t;
        } catch (RuntimeException e) {
            GameLog.error("Could not load cinematic image " + path + ": " + e);
            return null;
        }
    }

    private void startVoice(String voiceKey, MusicManager musicManager) {
        String path = "audio/voice/" + voiceKey + ".wav";
        try {
            FileHandle fh = Gdx.files.internal("audio/voice/" + voiceKey + ".wav");
            if (!fh.exists()) fh = Gdx.files.internal("audio/voice/" + voiceKey + ".mp3");
            if (!fh.exists()) return;
            voiceTrack = Gdx.audio.newMusic(fh);
            voiceTrack.setLooping(false);
            voiceTrack.setVolume(voiceEnabled ? UserSettings.getSfxVolume() : 0f);
            voiceTrack.setOnCompletionListener(m -> {
                voiceFinished = true;
                restoreMusicVolume(musicManager);
            });
            if (voiceEnabled && !paused) {
                duckMusicVolume(musicManager);
                voiceFinished = false;
                voiceTrack.play();
            }
        } catch (RuntimeException e) {
            GameLog.error("Could not start voiceover " + path + ": " + e);
            voiceTrack = null;
        }
    }

    public void update(float delta) {
        if (!paused && !clipFrames.isEmpty()) {
            clipTime += delta;
        }
    }

    public Texture getCurrentTexture() {
        if (!clipFrames.isEmpty()) {
            int idx = (int) (clipTime * CLIP_FPS) % clipFrames.size();
            return clipFrames.get(idx);
        }
        return stillTexture;
    }

    public boolean isPlayingAnimatedClip() {
        return !clipFrames.isEmpty();
    }

    public boolean hasCustomVisual() {
        return !clipFrames.isEmpty() || stillTexture != null;
    }

    public void setPaused(boolean paused, MusicManager musicManager) {
        this.paused = paused;
        if (voiceTrack != null) {
            if (paused && voiceTrack.isPlaying()) {
                voiceTrack.pause();
                restoreMusicVolume(musicManager);
            } else if (!paused && voiceEnabled && !voiceTrack.isPlaying()) {
                duckMusicVolume(musicManager);
                voiceTrack.play();
            }
        }
    }

    public boolean isVoiceEnabled() {
        return voiceEnabled;
    }

    public void setVoiceEnabled(boolean enabled, MusicManager musicManager) {
        this.voiceEnabled = enabled;
        if (voiceTrack != null) {
            voiceTrack.setVolume(enabled ? UserSettings.getSfxVolume() : 0f);
            if (!enabled) {
                restoreMusicVolume(musicManager);
            } else if (!paused && voiceTrack.isPlaying()) {
                duckMusicVolume(musicManager);
            }
        }
    }

    public void stopVoice(MusicManager musicManager) {
        disposeVoice(musicManager);
        loadedVoiceKey = "";
    }

    private void duckMusicVolume(MusicManager mm) {
        if (mm != null) mm.setVolume(UserSettings.getMusicVolume() * 0.35f);
    }

    private void restoreMusicVolume(MusicManager mm) {
        if (mm != null) mm.setVolume(UserSettings.getMusicVolume());
    }

    private void disposeVisuals() {
        for (Texture t : clipFrames) t.dispose();
        clipFrames.clear();
        if (stillTexture != null) {
            stillTexture.dispose();
            stillTexture = null;
        }
    }

    private void disposeVoice(MusicManager musicManager) {
        if (voiceTrack != null) {
            try {
                voiceTrack.stop();
                voiceTrack.dispose();
            } catch (RuntimeException ignored) {}
            voiceTrack = null;
        }
        restoreMusicVolume(musicManager);
        voiceFinished = true;
    }

    public void dispose(MusicManager musicManager) {
        disposeVisuals();
        disposeVoice(musicManager);
        loadedMediaKey = "";
        loadedVoiceKey = "";
    }

    public boolean isVoicePlaying() {
        return voiceEnabled && voiceTrack != null && !voiceFinished && voiceTrack.isPlaying();
    }
}

