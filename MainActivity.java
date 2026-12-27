package com.bir.labeldiag;

import android.app.Activity;
import android.bluetooth.*;
import android.os.*;
import android.util.Base64;
import android.webkit.*;
import org.json.*;
import java.io.*;
import java.util.UUID;
import java.util.concurrent.*;

public class MainActivity extends Activity {
  private static final UUID SPP = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");
  private final ExecutorService io = Executors.newSingleThreadExecutor();
  private BluetoothSocket socket;
  private WebView web;

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    web = new WebView(this);
    web.getSettings().setJavaScriptEnabled(true);
    web.getSettings().setDomStorageEnabled(true);
    web.setWebChromeClient(new WebChromeClient());
    web.addJavascriptInterface(this, "Android");
    setContentView(web);
    if (Build.VERSION.SDK_INT >= 31 && checkSelfPermission("android.permission.BLUETOOTH_CONNECT") != 0)
      requestPermissions(new String[]{"android.permission.BLUETOOTH_CONNECT"}, 1);
    else load();
  }
  @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) { load(); }
  private void load() { web.loadUrl("file:///android_asset/index.html"); }
  private void js(String s) { runOnUiThread(() -> web.evaluateJavascript(s, null)); }
  private void show(String t) { js("show(" + JSONObject.quote(t) + ")"); }

  @JavascriptInterface public void share(String text) {
    startActivity(android.content.Intent.createChooser(new android.content.Intent(android.content.Intent.ACTION_SEND)
      .setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text), "Share settings"));
  }
  @JavascriptInterface public String devices() {
    JSONArray a = new JSONArray();
    try {
      for (BluetoothDevice d : BluetoothAdapter.getDefaultAdapter().getBondedDevices())
        a.put(new JSONObject().put("name", String.valueOf(d.getName())).put("mac", d.getAddress()));
    } catch (Exception e) { show("Allow Bluetooth and turn it on"); }
    return a.toString();
  }
  @JavascriptInterface public void connect(String mac) {
    io.execute(() -> {
      try {
        if (socket != null) socket.close();
        socket = BluetoothAdapter.getDefaultAdapter().getRemoteDevice(mac).createRfcommSocketToServiceRecord(SPP);
        try { socket.connect(); }
        catch (IOException first) {
          socket.close();
          socket = BluetoothAdapter.getDefaultAdapter().getRemoteDevice(mac).createInsecureRfcommSocketToServiceRecord(SPP);
          socket.connect();
        }
        show("Connected");
      } catch (Exception e) { socket = null; show("Failed: " + e.getMessage()); }
    });
  }
  @JavascriptInterface public void send(String data) {
    io.execute(() -> {
      try {
        OutputStream o = socket.getOutputStream();
        o.write(Base64.decode(data, Base64.DEFAULT));
        o.flush();
        show("Command sent");
      } catch (Exception e) { show("Not connected"); }
    });
  }
  @JavascriptInterface public void status() {
    io.execute(() -> {
      int code = -1;
      try {
        InputStream in = socket.getInputStream();
        while (in.available() > 0) in.read();
        socket.getOutputStream().write(new byte[]{27, '!', '?'});
        for (int i = 0; i < 20 && in.available() == 0; i++) Thread.sleep(100);
        if (in.available() > 0) code = in.read();
      } catch (Exception e) { }
      js("onStatus(" + code + ")");
    });
  }
}
