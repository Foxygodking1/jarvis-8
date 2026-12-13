package com.jarvis.app;

import android.app.Notification;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import java.util.regex.Pattern;

/** Lee en voz alta los mensajes nuevos (solo si la persona lo activó). */
public class NotifService extends NotificationListenerService {
    private static final Pattern MSG = Pattern.compile("(?i)(whatsapp|telegram|messaging|\\.mms|sms|messenger|thoughtcrime)");
    private String lastMsg = "";
    private long lastTime = 0;

    @Override public void onNotificationPosted(StatusBarNotification sbn) {
        try {
            if (!Prefs.readNotifs(this)) return;
            String pkg = sbn.getPackageName();
            if (pkg.equals(getPackageName()) || !MSG.matcher(pkg).find()) return;
            Notification n = sbn.getNotification();
            if ((n.flags & (Notification.FLAG_GROUP_SUMMARY | Notification.FLAG_ONGOING_EVENT)) != 0) return;
            Bundle e = n.extras;
            CharSequence title = e.getCharSequence(Notification.EXTRA_TITLE);
            CharSequence text = e.getCharSequence(Notification.EXTRA_TEXT);
            if (text == null || text.length() == 0) return;
            String msg = (title == null ? "" : title + ": ") + text;
            if (msg.length() > 200) msg = msg.substring(0, 200);
            long now = System.currentTimeMillis();
            if (msg.equals(lastMsg) && now - lastTime < 3000) return;
            lastMsg = msg;
            lastTime = now;
            Speaker.say(this, "Mensaje de " + msg, true);
        } catch (Exception ignored) {}
    }
}
