package com.maurogasta.casaverde;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Calendar;

/**
 * Avisos de la app, sin servidor: la página (el panel) le pasa a la app la AGENDA de esa persona
 * ({id, h, m, dias, titulo, texto, ruta}) y la app deja una alarma por cada aviso, que se repite sola.
 * Los pedidos personales llegan por otro lado: la página los ve al abrir y llama a avisar().
 * Nada de lo que viaja acá es secreto: sólo títulos, textos y rutas del propio panel.
 */
final class Avisos {
    static final String CANAL_RECORRIDOS = "cv_recorridos";
    static final String CANAL_PEDIDOS = "cv_pedidos";
    private static final String PREFS = "avisos";
    private static final String CLAVE = "agenda";
    private static final int MAX = 40;

    private Avisos() {}

    static void canales(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        NotificationChannel r = new NotificationChannel(CANAL_RECORRIDOS, "Recorridos y tareas fijas", NotificationManager.IMPORTANCE_HIGH);
        r.setDescription("Avisos a la hora de cada recorrido o tarea que te toca");
        NotificationChannel p = new NotificationChannel(CANAL_PEDIDOS, "Pedidos para vos", NotificationManager.IMPORTANCE_HIGH);
        p.setDescription("Lo que alguien del equipo te pide");
        nm.createNotificationChannel(r);
        nm.createNotificationChannel(p);
    }

    /** Sólo rutas del propio panel: nada de direcciones de afuera. */
    static String rutaSegura(String ruta) {
        if (ruta == null) return "";
        if (!ruta.matches("[A-Za-z0-9_./?=&#%-]{0,200}") || ruta.contains("//") || ruta.contains("..")) return "";
        return ruta;
    }

    private static PendingIntent abrir(Context c, int codigo, String ruta) {
        Intent i = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        i.putExtra("ruta", rutaSegura(ruta));
        return PendingIntent.getActivity(c, codigo, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Muestra un aviso ahora. `canal` es CANAL_RECORRIDOS o CANAL_PEDIDOS; `id` evita repetir el mismo. */
    static void mostrar(Context c, String canal, int id, String titulo, String texto, String ruta) {
        canales(c);
        Notification.Builder b = (Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, canal) : new Notification.Builder(c))
            .setSmallIcon(R.drawable.ic_stat_casa)
            .setContentTitle(titulo == null || titulo.isEmpty() ? c.getString(R.string.app_name) : titulo)
            .setContentText(texto == null ? "" : texto)
            .setStyle(new Notification.BigTextStyle().bigText(texto == null ? "" : texto))
            .setContentIntent(abrir(c, 1000 + (id & 0xffff), ruta))
            .setAutoCancel(true)
            .setPriority(Notification.PRIORITY_HIGH)
            .setCategory(Notification.CATEGORY_REMINDER);
        try { c.getSystemService(NotificationManager.class).notify(id, b.build()); } catch (SecurityException ignorado) { }
    }

    /** Guarda la agenda (la reemplaza entera) y programa las alarmas. Devuelve cuántos avisos quedaron. */
    static int guardar(Context c, String json) {
        JSONArray limpia = new JSONArray();
        try {
            JSONArray a = new JSONArray(json);
            for (int i = 0; i < a.length() && limpia.length() < MAX; i++) {
                JSONObject o = a.getJSONObject(i);
                int h = o.getInt("h"), m = o.getInt("m");
                if (h < 0 || h > 23 || m < 0 || m > 59) continue;
                JSONObject l = new JSONObject();
                l.put("id", o.optString("id", "a" + i));
                l.put("h", h);
                l.put("m", m);
                l.put("dias", o.optJSONArray("dias") == null ? new JSONArray() : o.getJSONArray("dias"));
                l.put("titulo", recortar(o.optString("titulo", c.getString(R.string.app_name)), 80));
                l.put("texto", recortar(o.optString("texto", ""), 240));
                l.put("ruta", rutaSegura(o.optString("ruta", "")));
                limpia.put(l);
            }
        } catch (Exception e) {
            return -1;
        }
        cancelar(c);
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(CLAVE, limpia.toString()).apply();
        programar(c);
        return limpia.length();
    }

    private static String recortar(String s, int n) { return s.length() > n ? s.substring(0, n) : s; }

    private static JSONArray leer(Context c) {
        try { return new JSONArray(c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(CLAVE, "[]")); }
        catch (Exception e) { return new JSONArray(); }
    }

    private static PendingIntent alarma(Context c, int i) {
        Intent in = new Intent(c, AvisoReceiver.class).putExtra("i", i);
        return PendingIntent.getBroadcast(c, 500 + i, in, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Sin alarmas pendientes (se usa antes de reemplazar la agenda y al salir de la cuenta). */
    static void cancelar(Context c) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        for (int i = 0; i < MAX; i++) am.cancel(alarma(c, i));
    }

    static void vaciar(Context c) {
        cancelar(c);
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(CLAVE).apply();
    }

    /** ¿Toca ese día? `dias` vacío = todos; si no, 1 = lunes … 7 = domingo. */
    private static boolean toca(JSONArray dias, Calendar t) {
        if (dias == null || dias.length() == 0) return true;
        int dow = t.get(Calendar.DAY_OF_WEEK);               // 1 = domingo … 7 = sábado
        int iso = dow == Calendar.SUNDAY ? 7 : dow - 1;
        for (int k = 0; k < dias.length(); k++) if (dias.optInt(k) == iso) return true;
        return false;
    }

    private static long proxima(JSONObject o) {
        Calendar t = Calendar.getInstance();
        t.set(Calendar.HOUR_OF_DAY, o.optInt("h"));
        t.set(Calendar.MINUTE, o.optInt("m"));
        t.set(Calendar.SECOND, 0);
        t.set(Calendar.MILLISECOND, 0);
        for (int k = 0; k < 8; k++) {
            if (t.getTimeInMillis() > System.currentTimeMillis() + 1000 && toca(o.optJSONArray("dias"), t)) break;
            t.add(Calendar.DAY_OF_YEAR, 1);
        }
        return t.getTimeInMillis();
    }

    /** Deja programada la próxima vez de cada aviso. Cada vez que suena, se reprograma el siguiente. */
    static void programar(Context c) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        JSONArray a = leer(c);
        for (int i = 0; i < a.length() && i < MAX; i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, proxima(o), alarma(c, i));
        }
    }

    /** Suena el aviso `i` de la agenda guardada. */
    static void sono(Context c, int i) {
        JSONObject o = leer(c).optJSONObject(i);
        if (o == null) return;
        mostrar(c, CANAL_RECORRIDOS, 200 + i, o.optString("titulo"), o.optString("texto"), o.optString("ruta"));
    }
}
