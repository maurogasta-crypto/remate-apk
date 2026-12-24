package com.maurogasta.casaverde;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

/**
 * Una app de este ecosistema (Casa Verde, BandoMaps…): el sitio dentro de un WebView. Abre la página PUBLICADA, así cada cambio llega sin reinstalar la APK.
 * Sólo cambia la parte de Android (permisos, avisos) cuando hay que instalar una APK nueva.
 * No se muestra sobre el bloqueo: el panel tiene datos de clientes y plata.
 */
public class MainActivity extends Activity {
    private static final String HOST = BuildConfig.HOST;       // de app.properties
    private static final String BASE = BuildConfig.INICIO;      // de app.properties (termina en /)
    private static final int ARCHIVO = 7;
    private WebView web;
    private ValueCallback<Uri[]> alElegir;

    private static boolean esNuestra(Uri u) {
        if (u == null || !"https".equals(u.getScheme())) return false;
        String h = u.getHost();
        return h != null && (h.equals(HOST) || h.equals("www." + HOST));
    }

    private String destino(Intent i) {
        String ruta = i == null ? "" : Avisos.rutaSegura(i.getStringExtra("ruta"));
        return BASE + (ruta.isEmpty() ? BuildConfig.PAGINA : ruta.startsWith("/") ? ruta.substring(1) : ruta);
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        web = new WebView(this);
        setContentView(web);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(false);
        s.setMediaPlaybackRequiresUserGesture(true);
        web.addJavascriptInterface(new Puente(), "CasaNativa");
        Actualizador.buscar(this, false);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (esNuestra(u)) return false;
                // Lo de afuera (WhatsApp, teléfono, mapas, otros sitios) se abre con la app del teléfono, no adentro.
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); }
                catch (ActivityNotFoundException e) { Toast.makeText(MainActivity.this, "No hay con qué abrir ese enlace", Toast.LENGTH_SHORT).show(); }
                return true;
            }
            @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                if (r.isForMainFrame()) {
                    v.loadDataWithBaseURL(null, "<html><body style='font-family:sans-serif;text-align:center;padding:48px 24px'>"
                        + "<h2>Sin conexión</h2><p>No se pudo abrir " + getString(R.string.app_name) + ". Revisá la señal.</p>"
                        + "<p><a href='" + BASE + BuildConfig.PAGINA + "'>Reintentar</a></p></body></html>", "text/html", "utf-8", null);
                }
            }
        });
        // Un <input type="file"> no hace nada dentro de un WebView: se abre el selector del teléfono (galería, archivos, cámara).
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (alElegir != null) alElegir.onReceiveValue(null);
                alElegir = cb;
                try { startActivityForResult(p.createIntent(), ARCHIVO); }
                catch (ActivityNotFoundException e) { alElegir = null; cb.onReceiveValue(null); return false; }
                return true;
            }
        });
        if (b != null) web.restoreState(b);
        Entrada.abrir(this, web, destino(getIntent()), b != null);   // con la sesión que registró Timón, si hay
        pedirPermisoAvisos();
    }

    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); web.saveState(b); }

    /** Tocar un aviso con la app abierta: va a la pantalla que traía. */
    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        Entrada.abrir(this, web, destino(i), false);
    }

    private void pedirPermisoAvisos() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] { Manifest.permission.POST_NOTIFICATIONS }, 1);
        }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == ARCHIVO && alElegir != null) {
            alElegir.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(res, data));
            alElegir = null;
        }
    }

    @Override public void onBackPressed() {
        if (web.canGoBack()) web.goBack(); else super.onBackPressed();
    }

    /** Lo que la página puede pedirle a la app. Sólo se abre una dirección propia, así que sólo el panel lo usa. */
    private class Puente {
        /** La app existe y sabe de avisos (la página lo pregunta antes de usar el resto). */
        @JavascriptInterface public String version() { return "1.0"; }
        /** Número de compilación instalado (sube con cada APK nueva). */
        @JavascriptInterface public int compilacion() { return BuildConfig.VERSION_CODE; }
        /** Botón «Buscar actualización» del panel: avisa si hay APK nueva o dice que ya está al día. */
        @JavascriptInterface public void buscarActualizacion() { Actualizador.buscar(MainActivity.this, true); }

        /** Reemplaza la agenda de avisos fijos de esta persona (JSON). Devuelve cuántos quedaron, o -1 si vino mal. */
        @JavascriptInterface public int agendar(String json) { return Avisos.guardar(MainActivity.this, json == null ? "[]" : json); }

        /** Un aviso ahora (un pedido para esta persona). `id` evita repetir el mismo. */
        @JavascriptInterface public void avisar(int id, String titulo, String texto, String ruta) {
            Avisos.mostrar(MainActivity.this, Avisos.CANAL_PEDIDOS, 5000 + (id & 0xfff), titulo, texto, ruta);
        }

        /** Al salir de la cuenta: se borra la agenda de ese teléfono. */
        @JavascriptInterface public void vaciar() { Avisos.vaciar(MainActivity.this); }

        @JavascriptInterface public boolean permiso() {
            return Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        }
        @JavascriptInterface public void pedirPermiso() { runOnUiThread(new Runnable() { @Override public void run() { pedirPermisoAvisos(); } }); }
    }
}
