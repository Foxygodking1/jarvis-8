package com.jarvis.app;

import android.content.Context;
import android.content.SharedPreferences;

public class Prefs {
    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("jarvis", Context.MODE_PRIVATE);
    }
    static String wakeWord(Context c) {
        String w = sp(c).getString("wake_word", "jarvis");
        return (w == null || w.trim().isEmpty()) ? "jarvis" : w.trim();
    }
    static void setWakeWord(Context c, String w) { sp(c).edit().putString("wake_word", w).apply(); }
    static boolean speak(Context c) { return sp(c).getBoolean("speak", true); }
    static void setSpeak(Context c, boolean v) { sp(c).edit().putBoolean("speak", v).apply(); }
    static boolean saver(Context c) { return sp(c).getBoolean("saver", true); }
    static void setSaver(Context c, boolean v) { sp(c).edit().putBoolean("saver", v).apply(); }
    static String lang(Context c) { return sp(c).getString("lang", "es-CO"); }
    static void setLang(Context c, String v) { sp(c).edit().putString("lang", v).apply(); }
    static String apiKey(Context c) { String k = sp(c).getString("api_key", ""); return k == null ? "" : k.trim(); }
    static void setApiKey(Context c, String v) { sp(c).edit().putString("api_key", v == null ? "" : v.trim()).apply(); }
    static String model(Context c) {
        String m = sp(c).getString("model", "gemini-3.5-flash-lite");
        return (m == null || m.trim().isEmpty()) ? "gemini-3.5-flash-lite" : m.trim();
    }
    static void setModel(Context c, String v) { sp(c).edit().putString("model", v == null ? "" : v.trim()).apply(); }
    static int getInt(Context c, String k, int d) { return sp(c).getInt(k, d); }
    static void putInt(Context c, String k, int v) { sp(c).edit().putInt(k, v).apply(); }
    static String getStr(Context c, String k, String d) { return sp(c).getString(k, d); }
    static void putStr(Context c, String k, String v) { sp(c).edit().putString(k, v).apply(); }
    static String routines(Context c) {
        return sp(c).getString("routines", "modo dormir: baja el volumen ; pausa ; apaga la linterna\nmodo musica: sube el volumen ; continúa");
    }
    static void setRoutines(Context c, String v) { sp(c).edit().putString("routines", v).apply(); }
    static String city(Context c) {
        String v = sp(c).getString("city", "Bogotá");
        return (v == null || v.trim().isEmpty()) ? "Bogotá" : v.trim();
    }
    static void setCity(Context c, String v) { sp(c).edit().putString("city", v).apply(); }
    static boolean readNotifs(Context c) { return sp(c).getBoolean("read_notifs", false); }
    static void setReadNotifs(Context c, boolean v) { sp(c).edit().putBoolean("read_notifs", v).apply(); }
    static boolean gameMode(Context c) { return sp(c).getBoolean("game_mode", true); }
    static void setGameMode(Context c, boolean v) { sp(c).edit().putBoolean("game_mode", v).apply(); }
    static String games(Context c) { return sp(c).getString("games", "fortnite,epicgames"); }
    static void setGames(Context c, String v) { sp(c).edit().putString("games", v).apply(); }
}
