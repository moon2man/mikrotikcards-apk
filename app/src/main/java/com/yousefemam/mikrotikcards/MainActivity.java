package com.yousefemam.mikrotikcards;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.print.PrintAttributes;
import android.print.PrintManager;
import android.webkit.JavascriptInterface;
import android.webkit.JsResult;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

public class MainActivity extends AppCompatActivity {
    private WebView webView;
    private ValueCallback<Uri[]> fileCb;

    private final ActivityResultLauncher<Intent> picker =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), r -> {
                if (fileCb == null) return;
                Uri[] res = (r.getResultCode() == Activity.RESULT_OK && r.getData() != null && r.getData().getData() != null)
                        ? new Uri[]{r.getData().getData()} : null;
                fileCb.onReceiveValue(res);
                fileCb = null;
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        webView = new WebView(this);
        setContentView(webView);

        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setAllowFileAccessFromFileURLs(true);
        s.setAllowUniversalAccessFromFileURLs(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);

        webView.addJavascriptInterface(new AndroidBridge(), "AndroidBridge");

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView v, String url) {
                super.onPageFinished(v, url);
                v.evaluateJavascript(
                        "(function(){if(window.__ok)return;window.__ok=1;" +
                        "window.print=function(){document.querySelectorAll('.page').forEach(p=>p.style.zoom='1');setTimeout(()=>AndroidBridge.printPage(),150);};" +
                        "var st=document.createElement('style');st.textContent='body{padding-bottom:62px!important}.check-row{display:flex!important;flex-direction:row!important;align-items:center!important;gap:8px!important}.check-row input{width:20px!important;height:20px!important}input[type=color]{min-height:36px!important;width:100%!important}#mkB{position:fixed;bottom:0;left:0;right:0;z-index:99999;background:#0f172a;border-top:1px solid #334155;padding:7px;display:flex;justify-content:center;gap:6px}#mkB button{background:#1e293b;color:#fff;border:1px solid #475569;border-radius:6px;padding:6px 10px;font-weight:bold}#mkB .f{background:#0d9488}#mkP{color:#38bdf8;font-weight:bold;padding:6px}@media print{#mkB{display:none!important}body{padding-bottom:0!important}.page{zoom:1!important}}';document.head.appendChild(st);" +
                        "var z=0.42;function sz(x){z=Math.max(0.25,Math.min(1.1,x));document.querySelectorAll('.page,.page-label').forEach(e=>e.style.zoom=z);var l=document.getElementById('mkP');if(l)l.textContent=Math.round(z*100)+'%';}" +
                        "function fz(){var p=document.querySelector('.page');sz(p&&p.offsetWidth>0?(window.innerWidth-28)/p.offsetWidth:0.42);}" +
                        "var b=document.createElement('div');b.id='mkB';b.innerHTML='<button class=\"f\" id=\"bF\">Fit</button><button id=\"bO\">-</button><span id=\"mkP\">42%</span><button id=\"bI\">+</button><button id=\"b1\">100%</button>';document.body.appendChild(b);" +
                        "bF.onclick=fz;bO.onclick=()=>sz(z-0.07);bI.onclick=()=>sz(z+0.07);b1.onclick=()=>sz(1);" +
                        "var pg=document.getElementById('pages');if(pg)new MutationObserver(()=>sz(z)).observe(pg,{childList:true});setTimeout(fz,400);})();", null);
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView w, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (fileCb != null) fileCb.onReceiveValue(null);
                fileCb = cb;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                String[] t = p.getAcceptTypes();
                if (t != null && t.length > 0 && t[0] != null && t[0].contains("image")) i.setType("image/*");
                try { picker.launch(Intent.createChooser(i, "Select File")); } catch (Exception e) { fileCb = null; return false; }
                return true;
            }
            @Override
            public boolean onJsAlert(WebView v, String u, String m, JsResult r) {
                new AlertDialog.Builder(MainActivity.this).setMessage(m).setPositiveButton("OK", (d, w) -> r.confirm()).show();
                return true;
            }
        });

        webView.loadUrl("file:///android_asset/index.html");
    }

    public class AndroidBridge {
        @JavascriptInterface
        public void saveFile(String name, String content) {
            runOnUiThread(() -> {
                try {
                    File d = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
                    if (d != null && !d.exists()) d.mkdirs();
                    File f = new File(d, name);
                    try (FileOutputStream fos = new FileOutputStream(f)) { fos.write(content.getBytes(StandardCharsets.UTF_8)); }
                    Uri u = FileProvider.getUriForFile(MainActivity.this, getPackageName() + ".fileprovider", f);
                    startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share"));
                } catch (Exception e) { Toast.makeText(MainActivity.this, e.getMessage(), Toast.LENGTH_LONG).show(); }
            });
        }
        @JavascriptInterface
        public void printPage() {
            runOnUiThread(() -> {
                PrintManager pm = (PrintManager) getSystemService(Context.PRINT_SERVICE);
                if (pm != null) pm.print("MikroTik_Cards", webView.createPrintDocumentAdapter("MikroTik_Cards"), new PrintAttributes.Builder().build());
            });
        }
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) webView.goBack();
        else super.onBackPressed();
    }
}
