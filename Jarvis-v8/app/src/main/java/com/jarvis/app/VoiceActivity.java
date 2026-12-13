package com.jarvis.app;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.widget.Toast;
import java.util.ArrayList;

/** Se abre desde el botón rápido: escucha una orden, la ejecuta y se cierra. */
public class VoiceActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Prefs.lang(this));
        try { startActivityForResult(i, 1); }
        catch (Exception e) {
            Toast.makeText(this, "Tu celular no tiene reconocimiento de voz", Toast.LENGTH_LONG).show();
            finish();
        }
    }

    @Override protected void onActivityResult(int req, int res, Intent d) {
        super.onActivityResult(req, res, d);
        if (res == RESULT_OK && d != null) {
            ArrayList<String> r = d.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (r != null && !r.isEmpty()) {
                String out = Commands.run(this, r.get(0), false);
                if (!out.isEmpty()) {
                    Toast.makeText(this, out, Toast.LENGTH_LONG).show();
                    Speaker.say(this, out);
                }
            }
        }
        finish();
    }
}
