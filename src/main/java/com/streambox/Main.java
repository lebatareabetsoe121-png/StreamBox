package com.streambox;

import java.io.File;

import org.cef.CefApp;

import javafx.application.Application;
import me.friwi.jcefmaven.CefAppBuilder;

public class Main {

    /** Set to true ONLY if you see a black picture while the sound plays. */
    private static final boolean SOFTWARE_RENDERING = true;   // <-- CHANGED to true

    public static void main(String[] args) {
        try {
            System.out.println("Starting StreamBox engine...");
            CefAppBuilder builder = new CefAppBuilder();
            builder.setInstallDir(new File("streambox_cache"));
            builder.getCefSettings().windowless_rendering_enabled = false;

            // lets the trailer start by itself with sound
            builder.addJcefArgs("--autoplay-policy=no-user-gesture-required");

            if (SOFTWARE_RENDERING) {
                builder.addJcefArgs("--disable-gpu");
                builder.addJcefArgs("--disable-gpu-compositing");
                builder.addJcefArgs("--disable-direct-composition");   // <-- ADDED (the real culprit)
            }

            CefApp cefApp = builder.build();
            StreamUI.setCefApp(cefApp);

        } catch (Exception e) {
            e.printStackTrace();
            System.exit(1);
        }

        Application.launch(StreamUI.class, args);
    }
}