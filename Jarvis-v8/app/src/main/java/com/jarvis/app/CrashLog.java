package com.jarvis.app;

import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Archivos de registro sencillos dentro de la app. */
public class CrashLog {
    static synchronized void append(Context c, String file, String text, int cap) {
        try {
            String all = read(c, file) + text;
            if (all.length() > cap) all = all.substring(all.length() - cap);
            try (FileOutputStream os = new FileOutputStream(new File(c.getFilesDir(), file))) {
                os.write(all.getBytes(StandardCharsets.UTF_8));
            }
        } catch (Throwable ignored) {}
    }

    static synchronized String read(Context c, String file) {
        try {
            File f = new File(c.getFilesDir(), file);
            if (!f.exists()) return "";
            try (FileInputStream is = new FileInputStream(f)) {
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] b = new byte[4096];
                int n;
                while ((n = is.read(b)) > 0) bo.write(b, 0, n);
                return bo.toString("UTF-8");
            }
        } catch (Throwable t) { return ""; }
    }

    static void clear(Context c, String file) {
        try { new File(c.getFilesDir(), file).delete(); } catch (Throwable ignored) {}
    }

    static String now() { return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date()); }

    static void record(Context c, String title, Throwable e) {
        try {
            StringWriter sw = new StringWriter();
            e.printStackTrace(new PrintWriter(sw));
            String st = sw.toString();
            if (st.length() > 1500) st = st.substring(0, 1500);
            append(c, "crash.txt", "=== " + now() + " · " + title + " ===\n" + st + "\n", 6000);
        } catch (Throwable ignored) {}
    }

    static String errors(Context c) { return read(c, "crash.txt"); }
}
