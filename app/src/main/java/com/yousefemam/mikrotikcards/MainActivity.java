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
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import android.util.Base64;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONArray;
import org.json.JSONObject;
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


    private String cleanRouterHost(String raw) throws Exception {
        String host = raw == null ? "" : raw.trim();
        host = host.replaceFirst("^https?://", "");
        while (host.endsWith("/")) host = host.substring(0, host.length() - 1);
        if (host.isEmpty() || host.contains("/") || host.contains("@") || host.contains("?") || host.contains("#")) {
            throw new IllegalArgumentException("أدخل عنوان IP أو DNS فقط دون مسار.");
        }
        return host;
    }

    private String routerRestRequest(String hostRaw, int port, String username, String password,
                                     String method, String path, JSONObject body) throws Exception {
        String host = cleanRouterHost(hostRaw);
        if (port < 1 || port > 65535) throw new IllegalArgumentException("منفذ HTTPS غير صالح.");
        if (path == null || !path.startsWith("/") || path.contains("..")) throw new IllegalArgumentException("مسار REST غير صالح.");
        URL url = new URL("https://" + host + ":" + port + "/rest" + path);
        HttpsURLConnection connection = (HttpsURLConnection) url.openConnection();
        connection.setRequestMethod(method);
        connection.setConnectTimeout(8000);
        connection.setReadTimeout(20000);
        connection.setUseCaches(false);
        String token = Base64.encodeToString((username + ":" + password).getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
        connection.setRequestProperty("Authorization", "Basic " + token);
        connection.setRequestProperty("Accept", "application/json");
        if (body != null) {
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json");
            byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
            connection.setFixedLengthStreamingMode(bytes.length);
            try (java.io.OutputStream out = connection.getOutputStream()) { out.write(bytes); }
        }
        int status = connection.getResponseCode();
        InputStream stream = status >= 200 && status < 400 ? connection.getInputStream() : connection.getErrorStream();
        StringBuilder response = new StringBuilder();
        if (stream != null) {
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) response.append(line);
            }
        }
        connection.disconnect();
        if (status < 200 || status >= 300) {
            String detail = response.toString();
            if (detail.length() > 280) detail = detail.substring(0, 280);
            throw new java.io.IOException("HTTP " + status + (detail.isEmpty() ? "" : ": " + detail));
        }
        return response.toString();
    }

    @JavascriptInterface
    public String routerRestTest(String host, int port, String username, String password) {
        JSONObject result = new JSONObject();
        try {
            String raw = routerRestRequest(host, port, username, password, "GET", "/system/resource", null);
            JSONObject resource = new JSONObject(raw);
            result.put("ok", true);
            result.put("version", resource.optString("version", "7.x"));
            result.put("board", resource.optString("board-name", resource.optString("architecture-name", "RouterOS")));
            boolean um = false;
            try {
                String umRaw = routerRestRequest(host, port, username, password, "GET", "/user-manager", null);
                if (!umRaw.isEmpty()) {
                    Object value = umRaw.startsWith("[") ? new JSONArray(umRaw).optJSONObject(0) : new JSONObject(umRaw);
                    if (value instanceof JSONObject) um = ((JSONObject) value).optString("enabled", "false").equalsIgnoreCase("true")
                            || ((JSONObject) value).optString("enabled", "false").equalsIgnoreCase("yes");
                }
            } catch (Exception ignored) { um = false; }
            result.put("userManager", um);
            if (!um) result.put("note", "تعذر التحقق من User Manager؛ تأكد من تثبيت الحزمة وتفعيلها وصلاحية read.");
        } catch (Exception e) {
            try { result.put("ok", false); result.put("error", e.getMessage() == null ? "تعذر الاتصال" : e.getMessage()); }
            catch (Exception ignored) { }
        }
        return result.toString();
    }

    @JavascriptInterface
    public String routerRestBatch(String host, int port, String username, String password, String payload) {
        JSONObject result = new JSONObject();
        JSONArray createdIds = new JSONArray();
        int created = 0;
        boolean rolledBack = true;
        try {
            JSONObject request = new JSONObject(payload);
            String group = request.optString("group", "default");
            String profile = request.optString("profile", "");
            JSONArray users = request.optJSONArray("users");
            if (users == null || users.length() == 0) throw new IllegalArgumentException("لا توجد حسابات لإرسالها.");
            for (int i = 0; i < users.length(); i++) {
                JSONObject user = users.getJSONObject(i);
                JSONObject record = new JSONObject();
                record.put("name", user.getString("name"));
                record.put("password", user.getString("password"));
                record.put("comment", user.optString("comment", "MikroTik Cards"));
                record.put("group", group);
                record.put("shared-users", "1");
                String response = routerRestRequest(host, port, username, password, "PUT", "/user-manager/user", record);
                String id = user.getString("name");
                if (!response.isEmpty()) {
                    try {
                        JSONObject createdRecord = new JSONObject(response);
                        id = createdRecord.optString(".id", id);
                    } catch (Exception ignored) { }
                }
                createdIds.put(id);
                created++;
                if (!profile.trim().isEmpty()) {
                    JSONObject assignment = new JSONObject();
                    assignment.put("user", user.getString("name"));
                    assignment.put("profile", profile.trim());
                    routerRestRequest(host, port, username, password, "PUT", "/user-manager/user-profile", assignment);
                }
            }
            result.put("ok", true);
            result.put("created", created);
            result.put("rolledBack", false);
        } catch (Exception e) {
            for (int i = createdIds.length() - 1; i >= 0; i--) {
                try {
                    String id = createdIds.getString(i);
                    String encoded = id.startsWith("*") ? id : URLEncoder.encode(id, "UTF-8").replace("+", "%20");
                    routerRestRequest(host, port, username, password, "DELETE", "/user-manager/user/" + encoded, null);
                } catch (Exception rollbackError) { rolledBack = false; }
            }
            try {
                result.put("ok", false);
                result.put("created", created);
                result.put("rolledBack", rolledBack);
                result.put("error", e.getMessage() == null ? "فشل إرسال الحسابات" : e.getMessage());
            } catch (Exception ignored) { }
        }
        return result.toString();
    }


    // Native RouterOS Binary API transport (RouterOS 6 legacy User Manager).
    private void writeApiLength(java.io.OutputStream out, int n) throws Exception {
        if (n < 0x80) out.write(n);
        else if (n < 0x4000) { n |= 0x8000; out.write((n >> 8) & 255); out.write(n & 255); }
        else if (n < 0x200000) { n |= 0xC00000; out.write((n >> 16) & 255); out.write((n >> 8) & 255); out.write(n & 255); }
        else if (n < 0x10000000) { n |= 0xE0000000; out.write((n >> 24) & 255); out.write((n >> 16) & 255); out.write((n >> 8) & 255); out.write(n & 255); }
        else { out.write(0xF0); out.write((n >> 24) & 255); out.write((n >> 16) & 255); out.write((n >> 8) & 255); out.write(n & 255); }
    }
    private int readApiLength(java.io.InputStream in) throws Exception {
        int c=in.read(); if(c<0) throw new java.io.EOFException("انقطع اتصال MikroTik");
        if((c&0x80)==0) return c;
        if((c&0xC0)==0x80) return ((c&0x3F)<<8)|readApiByte(in);
        if((c&0xE0)==0xC0) return ((c&0x1F)<<16)|(readApiByte(in)<<8)|readApiByte(in);
        if((c&0xF0)==0xE0) return ((c&0x0F)<<24)|(readApiByte(in)<<16)|(readApiByte(in)<<8)|readApiByte(in);
        if(c==0xF0) return (readApiByte(in)<<24)|(readApiByte(in)<<16)|(readApiByte(in)<<8)|readApiByte(in);
        throw new java.io.IOException("ترميز طول API غير صالح");
    }
    private int readApiByte(java.io.InputStream in) throws Exception { int v=in.read(); if(v<0) throw new java.io.EOFException(); return v; }
    private void writeApiSentence(java.io.OutputStream out, String... words) throws Exception {
        for(String word:words){byte[] data=word.getBytes(StandardCharsets.UTF_8);writeApiLength(out,data.length);out.write(data);}
        out.write(0);out.flush();
    }
    private JSONArray readApiReply(java.io.InputStream in) throws Exception {
        JSONArray rows=new JSONArray(); boolean done=false; String trap=null;
        while(!done){
            java.util.ArrayList<String> words=new java.util.ArrayList<>();
            while(true){int len=readApiLength(in);if(len==0)break;if(len>1024*1024)throw new java.io.IOException("رد API كبير جداً");byte[] b=new byte[len];int off=0;while(off<len){int n=in.read(b,off,len-off);if(n<0)throw new java.io.EOFException();off+=n;}words.add(new String(b,StandardCharsets.UTF_8));}
            if(words.isEmpty())continue;
            String type=words.get(0);JSONObject row=new JSONObject();
            for(int i=1;i<words.size();i++){String w=words.get(i);if(w.startsWith("=")){int p=w.indexOf('=',1);if(p>1)row.put(w.substring(1,p),w.substring(p+1));}}
            if("!re".equals(type))rows.put(row);
            else if("!trap".equals(type))trap=row.optString("message",row.optString("category","فشل أمر الراوتر"));
            else if("!done".equals(type))done=true;
            else if("!fatal".equals(type))throw new java.io.IOException("فشل API: "+row.toString());
        }
        if(trap!=null)throw new java.io.IOException(trap);
        return rows;
    }
    private JSONArray routerApiCommand(String hostRaw,int port,String username,String password,boolean ssl,String command,JSONObject attrs) throws Exception {
        String host=cleanRouterHost(hostRaw);
        if(port<1||port>65535)throw new IllegalArgumentException("منفذ API غير صالح");
        java.net.Socket socket;
        if(ssl){javax.net.ssl.SSLSocketFactory sf=(javax.net.ssl.SSLSocketFactory)javax.net.ssl.SSLSocketFactory.getDefault();socket=sf.createSocket();socket.connect(new java.net.InetSocketAddress(host,port),8000);socket.setSoTimeout(15000);}
        else {socket=new java.net.Socket();socket.connect(new java.net.InetSocketAddress(host,port),8000);socket.setSoTimeout(15000);}
        try(java.net.Socket sock=socket){
            java.io.InputStream in=sock.getInputStream();java.io.OutputStream out=sock.getOutputStream();
            writeApiSentence(out,"/login","=name="+username,"=password="+password);readApiReply(in);
            java.util.ArrayList<String> words=new java.util.ArrayList<>();words.add(command);
            if(attrs!=null){java.util.Iterator<String> it=attrs.keys();while(it.hasNext()){String k=it.next();words.add("="+k+"="+attrs.optString(k));}}
            writeApiSentence(out,words.toArray(new String[0]));return readApiReply(in);
        }
    }
    @JavascriptInterface
    public String routerApiTest(String host,int port,String username,String password,boolean ssl){
        JSONObject result=new JSONObject();
        try{
            JSONArray rows=routerApiCommand(host,port,username,password,ssl,"/system/resource/print",null);
            JSONObject resource=rows.length()>0?rows.getJSONObject(0):new JSONObject();
            result.put("ok",true);result.put("version",resource.optString("version","RouterOS 6"));result.put("board",resource.optString("board-name",resource.optString("platform","MikroTik")));
            try{String path=resource.optString("version","").startsWith("7")?"/user-manager/user/print":"/tool/user-manager/user/print";routerApiCommand(host,port,username,password,ssl,path,new JSONObject().put(".proplist",".id"));result.put("userManager",true);}
            catch(Exception e){result.put("userManager",false);result.put("userManagerError",e.getMessage());}
        }catch(Exception e){try{result.put("ok",false);result.put("error",e.getMessage()==null?"تعذر الاتصال":e.getMessage());}catch(Exception ignored){}}
        return result.toString();
    }
    @JavascriptInterface
    public String routerApiBatch(String host,int port,String username,String password,boolean ssl,String payload){
        JSONObject result=new JSONObject();JSONArray made=new JSONArray();int count=0;boolean rollback=true;boolean legacy=true;
        try{
            JSONObject req=new JSONObject(payload);legacy=req.optBoolean("legacy",true);String customer=req.optString("group","admin");JSONArray users=req.optJSONArray("users");
            if(users==null||users.length()==0)throw new IllegalArgumentException("لا توجد حسابات للإرسال.");
            for(int i=0;i<users.length();i++){
                JSONObject u=users.getJSONObject(i);JSONObject a=new JSONObject();
                if(legacy){a.put("customer",customer);a.put("username",u.getString("name"));}else{a.put("group",customer);a.put("name",u.getString("name"));}a.put("password",u.getString("password"));a.put("comment",u.optString("comment","MikroTik Cards"));
                String userPath=legacy?"/tool/user-manager/user":"/user-manager/user";
                JSONArray created=routerApiCommand(host,port,username,password,ssl,userPath+"/add",a);
                String id=created.length()>0?created.getJSONObject(0).optString("ret",""): "";
                if(id.isEmpty()){
                    JSONObject q=new JSONObject();
                    JSONArray verify=routerApiCommand(host,port,username,password,ssl,userPath+"/print",q);
                    if(verify.length()==0)throw new java.io.IOException("لم يتم التحقق من المستخدم "+u.getString("name"));
                    id=verify.getJSONObject(0).optString(".id","");
                }
                if(id.isEmpty())throw new java.io.IOException("تعذر تحديد معرف المستخدم المنشأ لإمكانية التراجع.");
                made.put(id);count++;
            }
            result.put("ok",true);result.put("created",count);result.put("rolledBack",false);
        }catch(Exception e){
            for(int i=made.length()-1;i>=0;i--){try{routerApiCommand(host,port,username,password,ssl,(legacy?"/tool/user-manager/user":"/user-manager/user")+"/remove",new JSONObject().put(".id",made.getString(i)));}catch(Exception x){rollback=false;}}
            try{result.put("ok",false);result.put("created",count);result.put("rolledBack",rollback);result.put("error",e.getMessage()==null?"فشل إرسال الحسابات":e.getMessage());}catch(Exception ignored){}
        }
        return result.toString();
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
