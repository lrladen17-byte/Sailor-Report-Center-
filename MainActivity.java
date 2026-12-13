package com.sailor.reportcenter;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.print.PrintAttributes;
import android.print.PrintManager;
import android.provider.MediaStore;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.HashMap;
import java.util.Map;

public class MainActivity extends Activity {
    private static final String HOST = "appassets.local";
    private static final int PICK = 1, CAM = 2, STORE = 3;
    private WebView web;
    private WebView printer;
    private ValueCallback<Uri[]> picker;
    private PermissionRequest camera;
    private final Map<String, ByteArrayOutputStream> files = new HashMap<String, ByteArrayOutputStream>();
    private final Map<String, String[]> info = new HashMap<String, String[]>();
    private int nextId = 0;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(0xFF0A1330);
        getWindow().getDecorView().setSystemUiVisibility(0);
        web = new WebView(this);
        setContentView(web);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setTextZoom(100);
        web.addJavascriptInterface(new Bridge(), "AndroidBridge");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                return local(r.getUrl());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                if (HOST.equals(r.getUrl().getHost())) return false;
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, r.getUrl()));
                } catch (Exception e) {
                    toast("Cannot open link");
                }
                return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (picker != null) picker.onReceiveValue(null);
                picker = cb;
                boolean images = true;
                String[] types = p.getAcceptTypes();
                for (String t : types) if (!t.startsWith("image/")) images = false;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType(images && types.length > 0 ? "image/*" : "*/*");
                i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, p.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE);
                try {
                    startActivityForResult(Intent.createChooser(i, "Select files"), PICK);
                } catch (Exception e) {
                    picker = null;
                    return false;
                }
                return true;
            }

            @Override
            public void onPermissionRequest(PermissionRequest request) {
                if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                    request.grant(request.getResources());
                } else {
                    camera = request;
                    requestPermissions(new String[]{Manifest.permission.CAMERA}, CAM);
                }
            }
        });
        if (Build.VERSION.SDK_INT < 29
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, STORE);
        }
        web.loadUrl("https://" + HOST + "/index.html");
    }

    /* App pages and libraries are served from inside the APK */
    private WebResourceResponse local(Uri u) {
        String host = u.getHost();
        String name = u.getLastPathSegment();
        if (name == null || !(HOST.equals(host) || "cdnjs.cloudflare.com".equals(host))) return null;
        try {
            InputStream in = getAssets().open(name);
            String mime = name.endsWith(".js") ? "application/javascript" : "text/html";
            WebResourceResponse r = new WebResourceResponse(mime, "UTF-8", in);
            Map<String, String> h = new HashMap<String, String>();
            h.put("Access-Control-Allow-Origin", "*");
            r.setResponseHeaders(h);
            return r;
        } catch (IOException e) {
            return null;
        }
    }

    @Override
    protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code != PICK || picker == null) return;
        Uri[] out = null;
        if (result == RESULT_OK && data != null) {
            ClipData clip = data.getClipData();
            if (clip != null) {
                out = new Uri[clip.getItemCount()];
                for (int i = 0; i < out.length; i++) out[i] = clip.getItemAt(i).getUri();
            } else if (data.getData() != null) {
                out = new Uri[]{data.getData()};
            }
        }
        picker.onReceiveValue(out);
        picker = null;
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        if (code != CAM || camera == null) return;
        if (res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED) camera.grant(camera.getResources());
        else camera.deny();
        camera = null;
    }

    @Override
    public void onBackPressed() {
        web.evaluateJavascript("(function(){if(location.hash.length>1){location.hash='';return 1}return 0})()",
                new ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String v) {
                        if (!"1".equals(v)) moveTaskToBack(true);
                    }
                });
    }

    private void toast(final String m) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                Toast.makeText(MainActivity.this, m, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void saveFile(String name, String mime, byte[] bytes) {
        name = name.replaceAll("[\\\\/:*?\"<>|]+", "_");
        if (name.endsWith(".xlsx")) mime = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
        else if (name.endsWith(".pdf")) mime = "application/pdf";
        else if (name.endsWith(".csv")) mime = "text/csv";
        if (mime.length() == 0) mime = "application/octet-stream";
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues v = new ContentValues();
                v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                v.put(MediaStore.MediaColumns.MIME_TYPE, mime);
                v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
                if (uri == null) throw new IOException("no file");
                OutputStream o = getContentResolver().openOutputStream(uri);
                o.write(bytes);
                o.close();
                saved(name, mime, uri);
            } else {
                File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                dir.mkdirs();
                File f = new File(dir, System.currentTimeMillis() + "_" + name);
                FileOutputStream o = new FileOutputStream(f);
                o.write(bytes);
                o.close();
                MediaScannerConnection.scanFile(this, new String[]{f.getPath()}, new String[]{mime}, null);
                toast("Saved to Downloads: " + f.getName());
            }
        } catch (Exception e) {
            toast("Save failed: " + e.getMessage());
        }
    }

    private void saved(final String name, final String mime, final Uri uri) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (isFinishing()) return;
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("Saved to Downloads")
                        .setMessage(name)
                        .setPositiveButton("Open", (d, w) -> send(Intent.ACTION_VIEW, mime, uri))
                        .setNeutralButton("Share", (d, w) -> send(Intent.ACTION_SEND, mime, uri))
                        .setNegativeButton("Close", null)
                        .show();
            }
        });
    }

    private void send(String action, String mime, Uri uri) {
        Intent i = new Intent(action);
        if (Intent.ACTION_SEND.equals(action)) {
            i.setType(mime);
            i.putExtra(Intent.EXTRA_STREAM, uri);
            i.setClipData(ClipData.newRawUri("", uri));
        } else {
            i.setDataAndType(uri, mime);
        }
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(Intent.createChooser(i, "Choose app"));
        } catch (Exception e) {
            toast("No app can open this file");
        }
    }

    private class Bridge {
        @JavascriptInterface
        public synchronized String beginFile(String name, String mime) {
            String id = String.valueOf(++nextId);
            files.put(id, new ByteArrayOutputStream());
            info.put(id, new String[]{name, mime});
            return id;
        }

        @JavascriptInterface
        public synchronized void addChunk(String id, String base64) {
            ByteArrayOutputStream o = files.get(id);
            if (o == null) return;
            byte[] b = Base64.decode(base64, Base64.DEFAULT);
            o.write(b, 0, b.length);
        }

        @JavascriptInterface
        public synchronized void endFile(String id) {
            ByteArrayOutputStream o = files.remove(id);
            String[] i = info.remove(id);
            if (o != null && i != null) saveFile(i[0], i[1], o.toByteArray());
        }

        @JavascriptInterface
        public void printPage(final String html, final String title) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    printer = new WebView(MainActivity.this);
                    printer.getSettings().setJavaScriptEnabled(false);
                    printer.setWebViewClient(new WebViewClient() {
                        private boolean done;

                        @Override
                        public void onPageFinished(WebView v, String url) {
                            if (done) return;
                            done = true;
                            PrintManager pm = (PrintManager) getSystemService(PRINT_SERVICE);
                            pm.print(title, v.createPrintDocumentAdapter(title),
                                    new PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build());
                        }
                    });
                    printer.loadDataWithBaseURL("https://" + HOST + "/", html, "text/html", "UTF-8", null);
                }
            });
        }
    }
}
