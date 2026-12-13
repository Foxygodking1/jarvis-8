package com.jarvis.app;

import android.content.Context;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import org.json.JSONObject;

/** Secuencias de toques grabadas por la persona. */
public class Macros {
    private static JSONObject load(Context c) {
        try { return new JSONObject(Prefs.getStr(c, "macros", "{}")); } catch (Exception e) { return new JSONObject(); }
    }

    static void save(Context c, String name, List<float[]> pts) {
        try {
            StringBuilder sb = new StringBuilder();
            for (float[] p : pts) sb.append(p[0]).append(',').append(p[1]).append(';');
            JSONObject o = load(c);
            o.put(Commands.squash(name), sb.toString());
            Prefs.putStr(c, "macros", o.toString());
        } catch (Exception ignored) {}
    }

    static List<float[]> get(Context c, String name) {
        String v = load(c).optString(Commands.squash(name), "");
        if (v.isEmpty()) return null;
        List<float[]> out = new ArrayList<>();
        for (String part : v.split(";")) {
            String[] xy = part.split(",");
            if (xy.length != 2) continue;
            try { out.add(new float[]{Float.parseFloat(xy[0]), Float.parseFloat(xy[1])}); } catch (Exception ignored) {}
        }
        return out.isEmpty() ? null : out;
    }

    static boolean delete(Context c, String name) {
        JSONObject o = load(c);
        String k = Commands.squash(name);
        if (!o.has(k)) return false;
        o.remove(k);
        Prefs.putStr(c, "macros", o.toString());
        return true;
    }

    static String names(Context c) {
        StringBuilder sb = new StringBuilder();
        Iterator<String> it = load(c).keys();
        while (it.hasNext()) sb.append(it.next()).append(", ");
        return sb.length() == 0 ? "ninguna todavía" : sb.substring(0, sb.length() - 2);
    }
}
