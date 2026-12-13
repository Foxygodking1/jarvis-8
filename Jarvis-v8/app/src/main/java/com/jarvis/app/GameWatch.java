package com.jarvis.app;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Build;
import android.os.PowerManager;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Vigila cuándo entras y sales de los juegos y anota cómo estaba el celular. */
public class GameWatch {
    private static String current = "";
    private static long since = 0, lastExit = 0;

    static boolean isGame(Context c, String pkg) {
        String p = pkg.toLowerCase(Locale.ROOT);
        for (String t : Prefs.games(c).toLowerCase(Locale.ROOT).split("[,;\\s]+"))
            if (!t.isEmpty() && p.contains(t)) return true;
        return false;
    }

    static boolean inGame(Context c) { return !current.isEmpty() && isGame(c, current); }

    private static boolean ignored(Context c, String pkg) {
        String p = pkg.toLowerCase(Locale.ROOT);
        return p.equals("android") || p.equals(c.getPackageName()) || p.contains("systemui") || p.contains("inputmethod")
            || p.contains("keyboard") || p.contains("swiftkey") || p.contains("honeyboard") || p.contains("permissioncontroller");
    }

    static void onForeground(Context c, String pkg) {
        if (pkg == null || ignored(c, pkg) || pkg.equals(current)) return;
        long now = System.currentTimeMillis();
        boolean prevGame = !current.isEmpty() && isGame(c, current);
        boolean newGame = isGame(c, pkg);
        if (prevGame) {
            line(c, "SALIÓ de " + current + " tras " + ((now - since) / 1000) + " s → " + pkg + " | " + conditions(c));
            lastExit = now;
            WakeService.setGame(false);
        }
        if (newGame) {
            boolean restart = lastExit > 0 && now - lastExit < 45000;
            line(c, (restart ? "REINICIO: volvió a " : "ENTRÓ a ") + pkg + " | " + conditions(c));
            if (Prefs.gameMode(c)) WakeService.setGame(true);
        }
        current = pkg;
        since = now;
    }

    private static void line(Context c, String text) {
        CrashLog.append(c, "game.txt", CrashLog.now() + " · " + text + "\n", 9000);
    }

    private static String conditions(Context c) {
        StringBuilder sb = new StringBuilder();
        try {
            ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            sb.append("RAM libre ").append(mi.availMem / 1048576).append('/').append(mi.totalMem / 1048576).append(" MB");
            if (mi.lowMemory) sb.append(" (MEMORIA BAJA)");
            PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
            int th = Build.VERSION.SDK_INT >= 29 ? pm.getCurrentThermalStatus() : -1;
            sb.append(", térmica ").append(th);
            Intent b = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (b != null) {
                sb.append(", batería ").append(b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)).append("% ")
                  .append(b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10).append("°C");
            }
            if (pm.isPowerSaveMode()) sb.append(", ahorro ON");
        } catch (Throwable t) { sb.append("(sin datos)"); }
        sb.append(", voz ").append(WakeService.running && !WakeService.gamePaused ? "ON" : "off");
        return sb.toString();
    }

    private static String analysis(Context c, String log) {
        int n = 0, shortN = 0, low = 0, hot = 0, saver = 0, voice = 0, restarts = 0;
        for (String l : log.split("\n")) {
            if (l.contains("REINICIO")) restarts++;
            if (!l.contains("SALIÓ de")) continue;
            n++;
            Matcher m = Pattern.compile("tras (\\d+) s").matcher(l);
            if (m.find() && Integer.parseInt(m.group(1)) < 180) shortN++;
            m = Pattern.compile("RAM libre (\\d+)/").matcher(l);
            boolean lowRam = m.find() && Integer.parseInt(m.group(1)) < 700;
            if (lowRam || l.contains("MEMORIA BAJA")) low++;
            m = Pattern.compile("térmica (-?\\d+)").matcher(l);
            if (m.find() && Integer.parseInt(m.group(1)) >= 2) hot++;
            if (l.contains("ahorro ON")) saver++;
            if (l.contains("voz ON")) voice++;
        }
        StringBuilder sb = new StringBuilder();
        if (n == 0) return "Todavía no registré ninguna salida del juego.\n";
        sb.append("Salidas del juego: ").append(n).append(" (").append(shortN).append(" en menos de 3 min), reinicios: ").append(restarts).append('\n');
        boolean cause = false;
        if (low * 2 >= n) { cause = true; sb.append("• Probable causa: MEMORIA. En ").append(low).append(" de ").append(n)
            .append(" salidas el celular tenía poca RAM libre. Cierra otras apps, baja los gráficos o reinicia el celular antes de jugar.\n"); }
        if (hot > 0) { cause = true; sb.append("• El celular estaba caliente en ").append(hot)
            .append(" salidas. Quítale la funda, no lo uses cargando y baja los gráficos.\n"); }
        if (saver > 0) { cause = true; sb.append("• El ahorro de batería estaba activo en ").append(saver)
            .append(" salidas. Apágalo mientras juegas.\n"); }
        if (voice > 0) { cause = true; sb.append("• Jarvis tenía la voz activa en ").append(voice)
            .append(" salidas. Deja activado el «Modo juego» en Ajustes o apaga la voz al jugar.\n"); }
        if (!cause) sb.append("• El celular no muestra memoria baja, calor ni ahorro de batería. Lo más probable es el propio juego o su antitrampas: borra la caché de Fortnite, actualízalo o reinstálalo.\n");
        sb.append("• Prueba clave: apaga Jarvis en Ajustes → Accesibilidad y juega. Si ya no se cierra, el juego detecta la accesibilidad.\n");
        sb.append("Nota: no puedo distinguir si saliste tú o se cerró solo. Las salidas muy cortas o seguidas de un REINICIO son las sospechosas.\n");
        return sb.toString();
    }

    static String report(Context c) {
        String log = CrashLog.read(c, "game.txt");
        StringBuilder sb = new StringBuilder();
        sb.append("Celular: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
          .append(" · Android ").append(Build.VERSION.RELEASE).append('\n');
        if (log.isEmpty()) {
            sb.append("\nTodavía no hay datos. Deja Jarvis activo en Accesibilidad, juega y vuelve aquí cuando se cierre el juego.");
        } else {
            sb.append('\n').append(analysis(c, log)).append("\nÚLTIMOS EVENTOS\n");
            String[] lines = log.trim().split("\n");
            for (int i = Math.max(0, lines.length - 12); i < lines.length; i++) sb.append(lines[i]).append('\n');
        }
        String err = CrashLog.errors(c);
        if (!err.isEmpty()) sb.append("\nERRORES DE JARVIS\n").append(err.length() > 1500 ? err.substring(err.length() - 1500) : err);
        return sb.toString();
    }

    static String summary(Context c) {
        String log = CrashLog.read(c, "game.txt");
        if (log.isEmpty()) return "Aún no tengo datos. Juega con Jarvis activo en Accesibilidad y pídeme el diagnóstico cuando se cierre el juego";
        String a = analysis(c, log);
        String[] p = a.split("\n");
        String out = p[0] + (p.length > 1 ? ". " + p[1] : "");
        return out + ". Mira la tarjeta Diagnóstico de juegos en la pantalla principal";
    }

    static void clear(Context c) { CrashLog.clear(c, "game.txt"); CrashLog.clear(c, "crash.txt"); }
}
