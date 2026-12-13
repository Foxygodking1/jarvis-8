package com.jarvis.app;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

/** Rutinas: una frase que ejecuta varias órdenes seguidas. Se editan en Ajustes. */
public class Routines {
    private static final Handler h = new Handler(Looper.getMainLooper());

    static void cancel() { h.removeCallbacksAndMessages(null); }

    private static String strip(String s) {
        return Commands.norm(s).replaceAll("^(rutina|modo)\\s+", "").replaceAll("[^a-z0-9 ]", "").trim();
    }

    /** Devuelve el mensaje, o null si no existe esa rutina. */
    static String run(Context ctx, String said) {
        final Context c = ctx.getApplicationContext();
        String want = strip(said);
        for (String line : Prefs.routines(c).split("\n")) {
            int k = line.indexOf(':');
            if (k < 0 || !strip(line.substring(0, k)).equals(want)) continue;
            int n = 0;
            for (String cmd : line.substring(k + 1).split(";")) {
                final String cm = cmd.trim();
                if (cm.isEmpty() || Commands.norm(cm).matches("^(rutina|modo) .*")) continue;
                h.postDelayed(() -> {
                    String r = Commands.run(c, cm, false);
                    if (!r.isEmpty()) Toast.makeText(c, r, Toast.LENGTH_SHORT).show();
                }, n * 2500L);
                n++;
            }
            return "Ejecutando «" + want + "» (" + n + " pasos)";
        }
        return null;
    }
}
