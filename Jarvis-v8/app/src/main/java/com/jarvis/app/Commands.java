package com.jarvis.app;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.provider.AlarmClock;
import android.provider.CalendarContract;
import java.text.Normalizer;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Commands {
    private static final String NEED_ACCESS = "Falta activar el permiso de Accesibilidad (mira la sección Permisos)";

    static String norm(String s) {
        return Normalizer.normalize(s == null ? "" : s, Normalizer.Form.NFD)
            .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).trim();
    }
    static String squash(String s) { return norm(s).replaceAll("[^a-z0-9]", ""); }
    static boolean has(String o, String w) { return Pattern.compile("\\b" + w + "\\b").matcher(o).find(); }

    /** typed=true: la persona está en Jarvis y necesita unos segundos para cambiar de app. */
    static String run(Context ctx, String raw, boolean typed) {
        try { return runInner(ctx, raw, typed); }
        catch (Throwable t) {
            CrashLog.record(ctx.getApplicationContext(), "Orden «" + raw + "»", t);
            return "Algo falló al ejecutar eso. Quedó guardado en el reporte de errores.";
        }
    }

    private static String runInner(Context ctx, String raw, boolean typed) {
        Context c = ctx.getApplicationContext();
        String o0 = norm(raw);
        if (o0.isEmpty()) return "";
        String o = o0.replaceAll("[¿?¡!.,;:]", " ").replaceAll("\\s+", " ").trim();
        JarvisService s = JarvisService.instance;
        long d1 = typed ? 4000 : 600;
        long d2 = typed ? 5000 : 800;
        int count = Prefs.getInt(c, "scroll_count", 5);
        long gap = Prefs.getInt(c, "scroll_secs", 5) * 1000L;

        boolean ai = Agent.hasKey(c);
        if (o.equals("para") || o.equals("stop") || has(o, "detente") || has(o, "cancela")) {
            Agent.stop();
            Routines.cancel();
            if (s != null) s.cancelAll();
            return "Cancelado";
        }
        if (o.split(" ").length <= 4) {
            String st = smallTalk(c, o);
            if (st != null) return st;
        }
        if (o0.startsWith("mensaje")) return mensaje(c, o0, raw);

        if (o.startsWith("busca ") || o.startsWith("buscar ")) {
            String t = raw.trim();
            String q = t.substring(t.indexOf(' ') + 1).trim();
            if (q.isEmpty()) return "¿Qué busco?";
            if (ai && o.contains(" en ")) return agent(c, raw);
            return open(c, new Intent(Intent.ACTION_VIEW,
                Uri.parse("https://www.google.com/search?q=" + Uri.encode(q))), "Buscando «" + q + "»");
        }
        if (has(o, "linterna") || has(o, "flash")) {
            boolean off = has(o, "apaga") || has(o, "apagar") || has(o, "desactiva");
            return torch(c, !off);
        }
        if (has(o, "volumen")) {
            AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
            boolean down = has(o, "baja") || has(o, "bajar") || has(o, "menos") || has(o, "disminuye");
            int dir = down ? AudioManager.ADJUST_LOWER : AudioManager.ADJUST_RAISE;
            for (int i = 0; i < 3; i++)
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, i == 2 ? AudioManager.FLAG_SHOW_UI : 0);
            return down ? "Volumen abajo" : "Volumen arriba";
        }
        String x2 = extras2(c, raw, o, typed, ai, s);
        if (x2 != null) return x2;

        // --- Extras que no necesitan IA ---
        if (has(o, "bateria")) {
            BatteryManager bm = (BatteryManager) c.getSystemService(Context.BATTERY_SERVICE);
            return "Tienes " + bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) + "% de batería";
        }
        if (has(o, "fecha") || o.contains("que dia es")) {
            return "Hoy es " + new SimpleDateFormat("EEEE d 'de' MMMM 'de' yyyy", new Locale("es", "CO")).format(new Date());
        }
        if (has(o, "temporizador")) return timer(c, o);
        if (has(o, "alarma") || has(o, "despiertame")) return alarm(c, o);
        for (String p : new String[]{"llevame a ", "navega a ", "como llego a ", "ruta a "}) {
            if (o.startsWith(p)) {
                String q = o.substring(p.length()).trim();
                if (q.isEmpty()) return "¿A dónde?";
                Intent nav = new Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + Uri.encode(q)));
                nav.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try { c.startActivity(nav); return "Abriendo la ruta a " + q; }
                catch (Exception e) {
                    return open(c, new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(q))), "Buscando «" + q + "» en el mapa");
                }
            }
        }
        if (o.startsWith("llama a ") || o.startsWith("llama al ") || o.startsWith("llamar a ") || o.startsWith("llamar al ")) {
            return call(c, o.replaceFirst("^llama(r)? al? ", "").trim());
        }
        boolean musicWord = has(o, "cancion") || has(o, "tema") || has(o, "musica");
        if (has(o, "pausa") || has(o, "pausar") || (has(o, "deten") && musicWord)) return Music.control(c, "pause");
        if (has(o, "reanuda") || has(o, "continua") || has(o, "continuar") || o.equals("play") || (has(o, "sigue") && musicWord))
            return Music.control(c, "play");
        if ((has(o, "siguiente") || has(o, "proxima") || has(o, "otra")) && musicWord) return Music.control(c, "next");
        if (has(o, "anterior") && musicWord) return Music.control(c, "prev");
        Matcher pm = Pattern.compile("^(pon|poner|ponme|reproduce|reproducir|toca|tocame|escuchar|quiero escuchar|quiero oir|play)\\s+(.+)$").matcher(o);
        if (pm.find()) {
            String q = pm.group(2).trim();
            boolean explicitApp = Pattern.compile(" en (youtube|you tube|spotify|tiktok|tik tok|deezer|soundcloud)").matcher(q).find();
            if (explicitApp || has(q, "video")) {
                if (ai) return agent(c, raw);
                String yq = Music.cleanQuery(q.replaceAll(" en (youtube|you tube|spotify|tiktok|tik tok|deezer|soundcloud)", ""));
                return open(c, new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(yq))),
                    "Buscando «" + yq + "» en YouTube");
            }
            if (!Music.hasPermission(c)) {
                if (ai) return agent(c, "Reproduce la canción «" + q + "» en la app de música instalada (YouTube Music, Spotify o YouTube)",
                    "No tengo permiso para ver tu música; la busco en internet…");
                return "Falta el permiso de Música (mira Permisos) para buscar tus canciones";
            }
            String res = Music.playLocal(c, q);
            if (res != null) return res;
            if (ai) return agent(c, "Reproduce la canción «" + q + "» en la app de música instalada (YouTube Music, Spotify o YouTube)",
                "No la tengo descargada; la busco en internet…");
            String yq = Music.cleanQuery(q);
            return open(c, new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(yq))),
                "No la tengo descargada; la busco en YouTube");
        }

        if (has(o, "hora")) {
            return "Son las " + new SimpleDateFormat("h:mm a", Locale.getDefault()).format(new Date());
        }
        if (o.startsWith("abre ") || o.startsWith("abrir ") || o.startsWith("abreme ")) {
            String rest = o.substring(o.indexOf(' ') + 1).trim();
            String name = rest.split(" y ")[0].trim();
            if (name.startsWith("la ") || name.startsWith("el ")) name = name.substring(3);
            boolean scroll = rest.contains(" y baja") || rest.contains(" y scroll") || rest.contains(" y pasa");
            if (ai && rest.contains(" y ") && !scroll) return agent(c, raw);
            Intent i = findApp(c, name);
            if (i == null) return "No encontré la app «" + name + "»";
            String r = open(c, i, "Abriendo " + name);
            if (scroll) {
                if (s == null) return r + ", pero para bajar falta el permiso de Accesibilidad";
                s.scroll(count, 6000, gap, true);
                return "Abriendo " + name + " y bajando";
            }
            return r;
        }

        // Preguntas y cálculos: respuesta directa de la IA, sin tocar el celular
        if (ai && Pattern.compile("^(que es|quien es|quien fue|quien era|cuanto|cuantos|cuantas|como se dice|traduce|traducir|cual es|cuando|donde queda|por que|explica|define|dime|cuentame|calcula)\\b").matcher(o).find()) {
            if (Agent.quick(c, raw.trim())) return "Pensando…";
            return "Ya estoy haciendo una tarea. Di «para» para cancelarla.";
        }

        // Frases largas: las entiende la IA
        if (ai && o.split(" ").length > 4) return agent(c, raw);

        // --- Lo que necesita el servicio de Accesibilidad ---
        boolean up = has(o, "sube") || has(o, "subir");
        boolean down = has(o, "baja") || has(o, "bajar") || has(o, "scroll") || has(o, "desliza") || has(o, "pasa");
        boolean home = has(o, "inicio") || has(o, "home");
        boolean back = has(o, "volver") || has(o, "vuelve") || has(o, "regresa");
        boolean recents = has(o, "recientes");
        boolean notif = has(o, "notificaciones");
        boolean shot = has(o, "captura") || has(o, "pantallazo");
        boolean lock = has(o, "bloquea") || has(o, "bloquear");
        String dir = null;
        for (String d : new String[]{"adelante", "atras", "izquierda", "derecha"})
            if (has(o, d)) { dir = d; break; }

        if (up || down || home || back || recents || notif || shot || lock || dir != null) {
            if (s == null) return NEED_ACCESS;
            if (home) { s.home(); return "Inicio"; }
            if (back) { s.back(); return "Atrás"; }
            if (recents) { s.recents(); return "Apps recientes"; }
            if (notif) { s.notifications(); return "Notificaciones"; }
            if (shot) {
                if (Build.VERSION.SDK_INT < 28) return "Tu Android no permite capturas desde Jarvis";
                return s.screenshot() ? "Captura hecha" : "No pude hacer la captura";
            }
            if (lock) {
                if (Build.VERSION.SDK_INT < 28) return "Tu Android no permite bloquear desde Jarvis";
                return s.lock() ? "Pantalla bloqueada" : "No pude bloquear";
            }
            if (up) { s.scroll(count, d1, gap, false); return typed ? "Subiendo en 4 s: cambia a la app" : "Subiendo"; }
            if (down) { s.scroll(count, d1, gap, true); return typed ? "Bajando en 4 s: cambia a la app" : "Bajando"; }
            s.move(dir, d2);
            return typed ? "Moviéndome " + dir + " en 5 s: cambia al juego" : "Moviéndome " + dir;
        }
        if (ai) return agent(c, raw);
        return "No entendí «" + raw.trim() + "». Mira la lista de comandos, o pon tu clave de Gemini en Ajustes para que entienda cualquier orden.";
    }

    private static final Random RND = new Random();
    private static String pick(String... a) { return a[RND.nextInt(a.length)]; }

    /** Charla básica sin IA. Devuelve null si no es charla. */
    private static String smallTalk(Context c, String o) {
        if (o.equals("desactivate") || o.equals("desactiva") || has(o, "apagate") || has(o, "duermete")
            || has(o, "deja de escuchar") || has(o, "no me escuches")) {
            c.stopService(new Intent(c, WakeService.class));
            return "Listo, me desactivo. Para volver a activarme, enciende el interruptor en la app";
        }
        if (has(o, "no hables") || has(o, "callate") || o.equals("silencio")) {
            Prefs.setSpeak(c, false);
            return "Está bien, me callo. Escribe «habla» o actívalo en Ajustes para que vuelva a hablar";
        }
        if (o.equals("habla") || has(o, "hablame") || has(o, "puedes hablar")) {
            Prefs.setSpeak(c, true);
            return "Aquí estoy, ya puedo hablar";
        }
        if (has(o, "gracias") || has(o, "thanks")) return pick("De nada", "Con gusto", "Para eso estoy", "Un placer");
        if (has(o, "buenos dias")) return "Buenos días, ¿en qué te ayudo?";
        if (has(o, "buenas tardes")) return "Buenas tardes, ¿en qué te ayudo?";
        if (has(o, "buenas noches")) return "Buenas noches, ¿en qué te ayudo?";
        if (has(o, "hola") || has(o, "buenas") || has(o, "hey") || has(o, "hello")) return pick("Hola, ¿en qué te ayudo?", "Hola, dime", "Aquí estoy, dime");
        if (has(o, "como estas") || has(o, "que tal") || has(o, "como andas")) return "Todo en orden y listo para ayudarte";
        if (has(o, "quien eres") || has(o, "como te llamas") || has(o, "que eres")) return "Soy Jarvis, tu asistente en el celular";
        if (has(o, "que puedes hacer") || o.equals("ayuda") || has(o, "ayudame")) {
            return "Puedo abrir apps, buscar, poner música, alarmas, llamadas, mapas y, con la IA, casi cualquier cosa. En la pantalla principal tienes la lista de comandos";
        }
        if (has(o, "adios") || has(o, "chao") || has(o, "hasta luego") || has(o, "nos vemos")) return pick("Hasta luego", "Nos vemos", "Chao, aquí estaré");
        if (has(o, "buen trabajo") || has(o, "bien hecho") || has(o, "genial") || has(o, "excelente")) return pick("Gracias", "Me alegra servirte", "Para eso estoy");
        if (has(o, "chiste")) {
            return pick("¿Qué le dice un zero a un ocho? Bonito cinturón.",
                "¿Por qué los programadores confunden Halloween con Navidad? Porque 31 de octubre es igual a 25 de diciembre.",
                "¿Qué hace una abeja en el gimnasio? Zumba.",
                "Mi celular y yo tenemos mucho en común: los dos nos quedamos sin batería a la mitad del día.");
        }
        return null;
    }

    private static String agent(Context c, String raw) { return agent(c, raw, "Entendido, voy a encargarme…"); }

    private static String agent(Context c, String goal, String msg) { return agent(c, goal, msg, 0); }

    private static String agent(Context c, String goal, String msg, long delay) {
        if (JarvisService.instance == null) return NEED_ACCESS;
        if (Agent.running) return "Ya estoy haciendo una tarea. Di «para» para cancelarla.";
        Agent.start(c, goal.trim(), delay);
        return msg;
    }

    private static String timer(Context c, String o) {
        int secs = 0;
        Matcher m = Pattern.compile("(\\d+)\\s*(segundos?|seg|minutos?|min|horas?)").matcher(o);
        while (m.find()) {
            int n = Integer.parseInt(m.group(1));
            String u = m.group(2);
            secs += u.startsWith("h") ? n * 3600 : (u.startsWith("m") ? n * 60 : n);
        }
        if (o.contains("media hora")) secs += 1800;
        if (secs <= 0) return "¿De cuánto? Di por ejemplo: temporizador de 10 minutos";
        Intent i = new Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, secs)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true).putExtra(AlarmClock.EXTRA_MESSAGE, "Jarvis");
        String t = (secs >= 3600 ? (secs / 3600) + " h " : "") + ((secs % 3600) / 60 > 0 ? ((secs % 3600) / 60) + " min " : "")
            + (secs % 60 > 0 ? (secs % 60) + " s" : "");
        return open(c, i, "Temporizador de " + t.trim());
    }

    private static String alarm(Context c, String o) {
        Matcher m = Pattern.compile("(?:a las|a la|para las|para la)\\s*(\\d{1,2})(?:[:.\\s]?(\\d{2}))?").matcher(o);
        if (!m.find()) return "¿A qué hora? Di por ejemplo: alarma a las 6:30";
        int h = Integer.parseInt(m.group(1));
        int min = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
        String after = o.substring(m.end());
        if (m.group(2) == null) {
            if (after.startsWith(" y media")) min = 30;
            else if (after.startsWith(" y cuarto")) min = 15;
            else if (after.startsWith(" menos cuarto")) { h -= 1; min = 45; }
        }
        boolean pm = o.contains("tarde") || o.contains("noche") || o.contains(" pm") || o.contains("p m");
        if (pm && h < 12) h += 12;
        if (h < 0 || h > 23 || min > 59) return "Esa hora no es válida";
        Intent i = new Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, h)
            .putExtra(AlarmClock.EXTRA_MINUTES, min).putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            .putExtra(AlarmClock.EXTRA_MESSAGE, "Jarvis");
        return open(c, i, "Alarma puesta a las " + h + ":" + (min < 10 ? "0" : "") + min);
    }

    private static String call(Context c, String rest) {
        String digits = rest.replaceAll("[^0-9]", "");
        String number;
        String who;
        if (digits.length() >= 7 && rest.replaceAll("[0-9 .\\-]", "").isEmpty()) { number = digits; who = digits; }
        else {
            if (!Contacts.hasPermission(c)) return "Falta el permiso de Contactos (mira Permisos) para llamar por nombre";
            number = Contacts.findNumber(c, rest);
            who = rest;
            if (number == null) return "No encontré a «" + rest + "» en tus contactos";
        }
        return open(c, new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number))),
            "Abriendo el marcador para llamar a " + who + ". Toca el botón verde");
    }

    private static String mensajeContacto(Context c, String[] ot, String[] rt) {
        if (!Contacts.hasPermission(c)) return "Falta el permiso de Contactos (mira Permisos) para escribir por nombre";
        for (int k = 1; k <= 3 && 1 + k < ot.length; k++) {
            StringBuilder name = new StringBuilder();
            for (int j = 2; j < 2 + k; j++) name.append(ot[j]).append(' ');
            String number = Contacts.findNumber(c, name.toString().trim());
            if (number == null) continue;
            StringBuilder txt = new StringBuilder();
            for (int j = 2 + k; j < rt.length; j++) txt.append(rt[j]).append(' ');
            Uri u = Uri.parse("https://wa.me/" + Contacts.forWhatsApp(number) + "?text=" + Uri.encode(txt.toString().trim()));
            return open(c, new Intent(Intent.ACTION_VIEW, u), "Mensaje listo para " + name.toString().trim() + ": revisa y toca Enviar");
        }
        return "No encontré ese contacto. Di: mensaje a, el nombre y el texto";
    }

    private static String mensaje(Context c, String o0, String raw) {
        String[] ot = o0.split("\\s+");
        String[] rt = raw.trim().split("\\s+");
        if (ot.length > 2 && ot[1].equals("a") && rt.length == ot.length) return mensajeContacto(c, ot, rt);
        StringBuilder num = new StringBuilder();
        int i = 1;
        while (i < ot.length) {
            String t = ot[i].replaceAll("[.,\\-]", "");
            if (!t.matches("\\d+")) break;
            num.append(t);
            i++;
        }
        if (num.length() < 8 || rt.length != ot.length)
            return "Di: mensaje, el número con código de país (sin +) y el texto";
        StringBuilder txt = new StringBuilder();
        for (int k = i; k < rt.length; k++) txt.append(rt[k]).append(' ');
        Uri u = Uri.parse("https://wa.me/" + num + "?text=" + Uri.encode(txt.toString().trim()));
        return open(c, new Intent(Intent.ACTION_VIEW, u), "Mensaje listo: revisa y toca Enviar");
    }

    private static String open(Context c, Intent i, String ok) {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { c.startActivity(i); return ok; }
        catch (Exception e) { return "Android no me dejó abrirlo. Activa «Mostrar sobre otras apps» en Permisos."; }
    }

    static Intent findApp(Context c, String name) {
        PackageManager pm = c.getPackageManager();
        Intent q = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> l = pm.queryIntentActivities(q, 0);
        String want = squash(name);
        if (want.length() < 2) return null;
        ResolveInfo best = null;
        for (ResolveInfo r : l) {
            String label = squash(r.loadLabel(pm).toString());
            if (label.equals(want)) { best = r; break; }
            if (best == null && label.length() > 2 && (label.contains(want) || want.contains(label))) best = r;
        }
        if (best == null) return null;
        return pm.getLaunchIntentForPackage(best.activityInfo.packageName);
    }

    private static String torch(Context c, boolean on) {
        try {
            CameraManager cm = (CameraManager) c.getSystemService(Context.CAMERA_SERVICE);
            for (String id : cm.getCameraIdList()) {
                Boolean f = cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if (f != null && f) { cm.setTorchMode(id, on); return on ? "Linterna encendida" : "Linterna apagada"; }
            }
            return "Este celular no tiene linterna";
        } catch (Exception e) { return "No pude usar la linterna"; }
    }

    static boolean notifAccess(Context c) {
        String s = android.provider.Settings.Secure.getString(c.getContentResolver(), "enabled_notification_listeners");
        return s != null && s.contains(c.getPackageName());
    }

    /** Rutinas, macros, pantalla, mensajes, recordatorios y clima. Devuelve null si no aplica. */
    private static String extras2(Context c, String raw, String o, boolean typed, boolean ai, JarvisService s) {
        long delay = typed ? 4000 : 600;

        if (has(o, "diagnostico") || o.contains("por que se cierra") || o.contains("se cierra el juego") || o.contains("reporte de juegos"))
            return GameWatch.summary(c);

        // Rutinas
        String ro = o.replaceFirst("^(ejecuta|inicia|activa|lanza) ", "");
        if (ro.startsWith("rutina ") || ro.startsWith("modo ")) {
            String r = Routines.run(c, ro);
            if (r != null) return r;
            if (ro.startsWith("rutina ")) return "No tengo esa rutina. Créala en Ajustes → Rutinas";
        }

        // Macros
        Matcher mm = Pattern.compile("^(graba|grabar|crea|crear) (una |un )?macro (.+)$").matcher(o);
        if (mm.find()) {
            if (s == null) return NEED_ACCESS;
            s.startRecording(mm.group(3).trim(), typed ? 4000 : 400);
            return "Toca en la pantalla los puntos en orden y luego «Guardar»";
        }
        mm = Pattern.compile("^(ejecuta|ejecutar|repite|repetir|corre|lanza|inicia|reproduce) (la )?macro (.+)$").matcher(o);
        if (mm.find()) {
            String rest = mm.group(3);
            int times = 1;
            Matcher tm = Pattern.compile("(\\d+) veces?").matcher(rest);
            if (tm.find()) times = Integer.parseInt(tm.group(1));
            if (rest.contains("sin parar") || rest.contains("siempre") || rest.contains("bucle") || rest.contains("infinito")) times = 0;
            String name = rest.replaceAll("\\d+ veces?|sin parar|siempre|en bucle|bucle|infinito", " ").trim();
            List<float[]> pts = Macros.get(c, name);
            if (pts == null) return "No tengo la macro «" + name + "». Mis macros: " + Macros.names(c);
            if (s == null) return NEED_ACCESS;
            s.playMacro(pts, times, Prefs.getInt(c, "macro_gap10", 7) * 100L, delay);
            return times == 0 ? "Repitiendo «" + name + "» sin parar. Di «para» para detenerla" : "Ejecutando «" + name + "»";
        }
        if (o.startsWith("borra macro ") || o.startsWith("elimina macro ")) {
            String n = o.substring(o.indexOf("macro ") + 6).trim();
            return Macros.delete(c, n) ? "Macro borrada" : "No encontré esa macro";
        }
        if (o.equals("macros") || o.equals("mis macros") || o.contains("lista de macros")) return "Mis macros: " + Macros.names(c);

        // Leer notificaciones en voz alta
        if (has(o, "notificaciones")) {
            boolean off = has(o, "deja de leer") || has(o, "deja de decir") || (has(o, "no") && (has(o, "leas") || has(o, "leer")));
            boolean on = !off && (has(o, "lee") || has(o, "leer") || has(o, "leeme") || has(o, "dime") || has(o, "avisame"));
            if (off) { Prefs.setReadNotifs(c, false); return "Dejo de leer las notificaciones"; }
            if (on) {
                Prefs.setReadNotifs(c, true);
                if (!notifAccess(c)) {
                    open(c, new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"), "");
                    return "Activa «Jarvis» en la lista para poder leerlas";
                }
                return "Leeré en voz alta tus mensajes nuevos (WhatsApp, Telegram, SMS)";
            }
        }

        // Leer o resumir la pantalla
        boolean scr = has(o, "pantalla");
        boolean askScreen = (o.startsWith("resume") && !o.startsWith("resumen")) || o.startsWith("explicame esto")
            || o.startsWith("traduce esto") || o.startsWith("que significa esto") || o.startsWith("que dice esto")
            || (scr && (has(o, "resume") || has(o, "explica") || has(o, "traduce")));
        if (askScreen && ai) {
            if (s == null) return NEED_ACCESS;
            if (!Agent.screenTask(c, raw.trim(), delay)) return "Ya estoy haciendo una tarea. Di «para» para cancelarla.";
            return "Mirando la pantalla…";
        }
        if (scr && (has(o, "dice") || has(o, "lee") || has(o, "leeme") || has(o, "leer"))) {
            if (s == null) return NEED_ACCESS;
            if (!Agent.screenTask(c, null, delay)) return "Ya estoy haciendo una tarea. Di «para» para cancelarla.";
            return "Leyendo la pantalla…";
        }

        // Responder un mensaje (nunca lo envía)
        if (ai && (o.startsWith("responde") || o.startsWith("contesta") || o.startsWith("responder") || o.startsWith("contestar"))
            && (has(o, "mensaje") || has(o, "chat") || has(o, "esto") || has(o, "este") || has(o, "ese") || has(o, "le"))) {
            String goal = "En el chat que está abierto, lee los últimos mensajes y escribe en el campo de texto una respuesta breve, "
                + "natural y apropiada, siguiendo esta instrucción del usuario: «" + raw.trim() + "». "
                + "NO la envíes: cuando esté escrita, termina con done y di que la revise y toque Enviar.";
            return agent(c, goal, "Leyendo el chat…", typed ? 4000 : 0);
        }

        // Recordatorios
        if (o.startsWith("recuerdame") || o.startsWith("recordatorio") || o.startsWith("ponme un recordatorio")) return reminder(c, o);

        // Clima
        if (has(o, "clima") || has(o, "va a llover") || o.contains("que tiempo hace")
            || (has(o, "temperatura") && (has(o, "hoy") || has(o, "afuera") || has(o, "hace")))) {
            String city = Prefs.city(c);
            if (!ai) {
                String place = o.contains(" en ") ? o.substring(o.indexOf(" en ") + 4) : city;
                return open(c, new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode("clima " + place))),
                    "Buscando el clima");
            }
            String q = o.contains(" en ") ? raw.trim()
                : "¿Qué clima hay hoy en " + city + "? Dime la temperatura, si va a llover y la sensación térmica.";
            if (!Agent.quick(c, q)) return "Ya estoy haciendo una tarea. Di «para» para cancelarla.";
            return "Consultando el clima…";
        }
        return null;
    }

    private static String reminder(Context c, String o) {
        String rest = o.replaceFirst("^(recuerdame que|recuerdame|recordatorio de|recordatorio para|recordatorio|ponme un recordatorio de|ponme un recordatorio para|ponme un recordatorio)\\s*", "");
        Calendar cal = Calendar.getInstance();
        Calendar now = Calendar.getInstance();
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        int dayAdd = -1;
        if (rest.contains("pasado manana")) { dayAdd = 2; rest = rest.replace("pasado manana", " "); }
        else if (rest.contains("manana")) { dayAdd = 1; rest = rest.replace("manana", " "); }
        else if (has(rest, "hoy")) { dayAdd = 0; rest = rest.replaceAll("\\bhoy\\b", " "); }
        String[] days = {"domingo", "lunes", "martes", "miercoles", "jueves", "viernes", "sabado"};
        for (int i = 0; i < days.length; i++) {
            if (has(rest, days[i])) {
                int diff = (i + 1 - cal.get(Calendar.DAY_OF_WEEK) + 7) % 7;
                dayAdd = diff == 0 ? 7 : diff;
                rest = rest.replaceAll("\\b(el )?" + days[i] + "\\b", " ");
                break;
            }
        }
        int hour = 9, min = 0;
        Matcher tm = Pattern.compile("(?:a las|a la)\\s*(\\d{1,2})(?:[:.](\\d{2}))?(\\s*y media|\\s*y cuarto)?").matcher(rest);
        if (tm.find()) {
            hour = Integer.parseInt(tm.group(1));
            if (tm.group(2) != null) min = Integer.parseInt(tm.group(2));
            else if (tm.group(3) != null) min = tm.group(3).contains("media") ? 30 : 15;
            boolean pm = rest.contains("tarde") || rest.contains("noche") || rest.contains(" pm");
            if (pm && hour < 12) hour += 12;
            rest = rest.replace(tm.group(), " ");
        }
        rest = rest.replaceAll("\\b(de la tarde|de la noche|de la madrugada|por la tarde|por la noche|pm|am)\\b", " ");
        if (hour > 23 || min > 59) return "Esa hora no es válida";
        cal.set(Calendar.HOUR_OF_DAY, hour);
        cal.set(Calendar.MINUTE, min);
        cal.add(Calendar.DAY_OF_YEAR, dayAdd < 0 ? 0 : dayAdd);
        if (dayAdd < 0 && cal.before(now)) cal.add(Calendar.DAY_OF_YEAR, 1);
        String title = rest.replaceAll("\\s+", " ").trim();
        if (title.startsWith("que ")) title = title.substring(4);
        if (title.isEmpty()) title = "Recordatorio";
        title = Character.toUpperCase(title.charAt(0)) + title.substring(1);
        Intent i = new Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.Events.TITLE, title)
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, cal.getTimeInMillis())
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, cal.getTimeInMillis() + 30 * 60 * 1000L);
        String when = new SimpleDateFormat("EEEE d, h:mm a", new Locale("es", "CO")).format(cal.getTime());
        return open(c, i, "Recordatorio «" + title + "» para el " + when + ". Revisa y toca Guardar");
    }
}
