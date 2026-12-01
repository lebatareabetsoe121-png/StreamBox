package com.streambox;

import java.io.File;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;

import javafx.scene.media.Media;
import javafx.scene.media.MediaPlayer;

public class SoundManager {
    private MediaPlayer clickPlayer;
    private MediaPlayer hoverPlayer;
    private MediaPlayer openPlayer;

    // Generated digital beeps (used if no MP3 files are found)
    private Clip clickBeep;
    private Clip hoverBeep;
    private Clip openBeep;

    public SoundManager() {
        // 1. Try to load real MP3 files first (best quality)
        try {
            File clickFile = new File("src/main/resources/click.mp3");
            File hoverFile = new File("src/main/resources/hover.mp3");
            File openFile  = new File("src/main/resources/open.mp3");
            if (clickFile.exists()) clickPlayer = new MediaPlayer(new Media(clickFile.toURI().toString()));
            if (hoverFile.exists()) hoverPlayer = new MediaPlayer(new Media(hoverFile.toURI().toString()));
            if (openFile.exists())  openPlayer  = new MediaPlayer(new Media(openFile.toURI().toString()));
        } catch (Exception ignored) {}

        // 2. Generate clean, short digital beeps (no annoying system sounds)
        clickBeep = generateBeep(1000, 50, 0.3);  // 1000Hz, 50ms long, volume 0.3
        hoverBeep = generateBeep(1200, 30, 0.1);  // Slightly higher, shorter, and quieter for hover
        openBeep  = generateBeep(800, 100, 0.3);  // A slightly longer confirmation beep
    }

    public void playClick() {
        if (clickPlayer != null) { clickPlayer.seek(javafx.util.Duration.ZERO); clickPlayer.play(); }
        else playClip(clickBeep);
    }

    public void playHover() {
        if (hoverPlayer != null) { hoverPlayer.seek(javafx.util.Duration.ZERO); hoverPlayer.play(); }
        else playClip(hoverBeep);
    }

    public void playOpen() {
        if (openPlayer != null) { openPlayer.seek(javafx.util.Duration.ZERO); openPlayer.play(); }
        else playClip(openBeep);
    }

    private void playClip(Clip c) {
        if (c != null) { 
            c.setFramePosition(0); 
            c.start(); 
        }
    }

    /** Generates a clean, short digital "beep" sound. */
    private Clip generateBeep(double frequency, int durationMs, double volume) {
        try {
            int sampleRate = 44100;
            int numSamples = sampleRate * durationMs / 1000;
            byte[] buf = new byte[numSamples * 2]; // 16-bit mono audio

            for (int i = 0; i < numSamples; i++) {
                double t = (double) i / sampleRate;
                // Smooth fade out so it doesn't "pop" or click at the end
                double envelope = Math.exp(-t * 40); 
                double sample = Math.sin(2 * Math.PI * frequency * t) * envelope * volume;
                short val = (short) (sample * Short.MAX_VALUE);
                buf[i * 2] = (byte) (val & 0xff);
                buf[i * 2 + 1] = (byte) ((val >> 8) & 0xff);
            }

            AudioFormat format = new AudioFormat(sampleRate, 16, 1, true, false);
            Clip clip = AudioSystem.getClip();
            clip.open(format, buf, 0, buf.length);
            return clip;
        } catch (Exception e) {
            return null; // Silent if audio device is missing
        }
    }
}