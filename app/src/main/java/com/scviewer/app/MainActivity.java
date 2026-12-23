package com.scviewer.app;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

public class MainActivity extends Activity {
    private static final int PICK = 1, SAVE = 2;
    private WebView web;
    private ValueCallback<Uri[]> picker;
    private FileOutputStream pending;

    private File temp() { return new File(getCacheDir(), "export.tmp"); }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        web = new WebView(this);
        setContentView(web);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setAllowFileAccess(true);
        web.addJavascriptInterface(new Saver(), "AndroidSave");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                return true; // only the bundled page is ever shown
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (picker != null) picker.onReceiveValue(null);
                picker = callback;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                startActivityForResult(i, PICK);
                return true;
            }
        });
        web.loadUrl("file:///android_asset/index.html");
    }

    private class Saver {
        @JavascriptInterface
        public void begin(String name) throws IOException {
            getPreferences(MODE_PRIVATE).edit().putString("name", name).apply();
            pending = new FileOutputStream(temp());
        }

        @JavascriptInterface
        public void chunk(String data) throws IOException {
            pending.write(Base64.decode(data, Base64.DEFAULT));
        }

        @JavascriptInterface
        public void end() throws IOException {
            pending.close();
            runOnUiThread(() -> {
                Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("application/octet-stream");
                i.putExtra(Intent.EXTRA_TITLE, getPreferences(MODE_PRIVATE).getString("name", "export.bin"));
                startActivityForResult(i, SAVE);
            });
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (request == PICK && picker != null) {
            Uri[] uris = null;
            if (result == RESULT_OK && data != null) {
                ClipData clip = data.getClipData();
                if (clip != null) {
                    uris = new Uri[clip.getItemCount()];
                    for (int i = 0; i < uris.length; i++) uris[i] = clip.getItemAt(i).getUri();
                } else if (data.getData() != null) {
                    uris = new Uri[] { data.getData() };
                }
            }
            picker.onReceiveValue(uris);
            picker = null;
        } else if (request == SAVE && result == RESULT_OK && data != null) {
            try (InputStream in = new FileInputStream(temp());
                 OutputStream out = getContentResolver().openOutputStream(data.getData())) {
                byte[] buffer = new byte[65536];
                for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
                Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show();
            } catch (IOException e) {
                Toast.makeText(this, "Could not save: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        }
    }
}
