package com.drawings.viewer;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import java.io.File;
import java.io.FileOutputStream;
import android.database.Cursor;
import android.provider.OpenableColumns;
import org.json.JSONObject;
import android.webkit.*;
import java.io.InputStream;

public class MainActivity extends Activity {
  private static final String BASE = "https://app.local/";
  private ValueCallback<Uri[]> pending;
  private Uri opened;
  private WebView web;
  private boolean ready;
  private int count;

  private void openInTab() {
    String name = "ملف";
    try (Cursor c = getContentResolver().query(opened, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
      if (c != null && c.moveToFirst()) name = c.getString(0);
    } catch (Exception e) { }
    web.evaluateJavascript("fetch('open.pdf?n=" + (++count) + "').then(r=>r.arrayBuffer()).then(b=>load(b,"
      + JSONObject.quote(name) + "))", null);
  }

  @Override protected void onNewIntent(Intent intent) {
    super.onNewIntent(intent);
    if (intent.getData() == null) return;
    opened = intent.getData();
    if (ready) openInTab();
  }

  @Override protected void onCreate(Bundle state) {
    super.onCreate(state);
    opened = getIntent().getData();
    web = new WebView(this);
    web.getSettings().setJavaScriptEnabled(true);
    web.getSettings().setDomStorageEnabled(true);
    web.addJavascriptInterface(new Object() {
      @JavascriptInterface public void share(String text) {
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_TEXT, text);
        startActivity(Intent.createChooser(send, "EME Viewer"));
      }
      @JavascriptInterface public void shareImage(final String b64, String name) {
        try {
          File dir = new File(getCacheDir(), "share");
          dir.mkdirs();
          File[] old = dir.listFiles();
          if (old != null) for (File o : old) o.delete();
          final File f = new File(dir, "EME-" + System.currentTimeMillis() + ".png");
          try (FileOutputStream o = new FileOutputStream(f)) { o.write(Base64.decode(b64, Base64.DEFAULT)); }
          runOnUiThread(new Runnable() { public void run() {
            Intent s = new Intent(Intent.ACTION_SEND);
            s.setType("image/png");
            s.putExtra(Intent.EXTRA_STREAM, Uri.parse("content://com.drawings.viewer.share/" + f.getName()));
            s.putExtra(Intent.EXTRA_TEXT, "إنشاء مودرن إنجينيرنج (EME)\nhttps://eme-enshaa.com/");
            s.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(s, "مشاركة"));
          } });
        } catch (Exception e) { }
      }
    }, "Android");
    web.setWebViewClient(new WebViewClient() {
      @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest req) {
        String url = req.getUrl().toString();
        if (!url.startsWith(BASE)) return null;
        String name = url.substring(BASE.length());
        try {
          if (name.startsWith("open.pdf") && opened != null) {
            InputStream in = getContentResolver().openInputStream(opened);
            return new WebResourceResponse("application/pdf", null, in);
          }
          String type = name.endsWith(".js") ? "text/javascript" : name.endsWith(".wasm") ? "application/wasm"
              : name.endsWith(".jpg") || name.endsWith(".jpeg") ? "image/jpeg" : name.endsWith(".png") ? "image/png" : "text/html";
          boolean text = type.startsWith("text/");
          return new WebResourceResponse(type, text ? "UTF-8" : null, getAssets().open(name));
        } catch (Exception e) { return null; }
      }
      @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
        if (req.getUrl().toString().startsWith(BASE)) return false;
        try { startActivity(new Intent(Intent.ACTION_VIEW, req.getUrl())); } catch (Exception e) { }
        return true;
      }
      @Override public void onPageFinished(WebView v, String url) {
        ready = true;
        if (opened != null) openInTab();
      }
    });
    web.setWebChromeClient(new WebChromeClient() {
      @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams params) {
        if (pending != null) pending.onReceiveValue(null);
        pending = cb;
        Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
        pick.addCategory(Intent.CATEGORY_OPENABLE);
        pick.setType("*/*");
        pick.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(pick, 1);
        return true;
      }
    });
    setContentView(web);
    web.loadUrl(BASE + "index.html");
  }

  @Override protected void onActivityResult(int request, int result, Intent data) {
    if (pending == null) return;
    Uri[] files = WebChromeClient.FileChooserParams.parseResult(result, data);
    if (result == RESULT_OK && data != null && data.getClipData() != null) {
      files = new Uri[data.getClipData().getItemCount()];
      for (int i = 0; i < files.length; i++) files[i] = data.getClipData().getItemAt(i).getUri();
    }
    pending.onReceiveValue(files);
    pending = null;
  }
}
