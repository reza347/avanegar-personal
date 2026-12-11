package com.reza347.installments;
import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.content.SharedPreferences;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.JavascriptInterface;
import android.graphics.Color;
public class MainActivity extends Activity {
 private WebView web;
 private SharedPreferences prefs;
 @Override public void onCreate(Bundle b) {
  super.onCreate(b);
  getWindow().setStatusBarColor(Color.rgb(4,20,49));
  getWindow().setNavigationBarColor(Color.rgb(4,20,49));
  prefs=getSharedPreferences("installments",MODE_PRIVATE);
  web=new WebView(this);
  web.setBackgroundColor(Color.rgb(4,20,49));
  web.getSettings().setJavaScriptEnabled(true);
  web.getSettings().setDomStorageEnabled(true);
  web.getSettings().setAllowFileAccessFromFileURLs(false);
  web.getSettings().setAllowUniversalAccessFromFileURLs(false);
  web.setWebViewClient(new WebViewClient());
  web.addJavascriptInterface(new Bridge(),"Native");
  setContentView(web);
  web.loadUrl("file:///android_asset/index.html");
 }
 @Override public void onBackPressed(){web.evaluateJavascript("backToForm()",null);}
 final class Bridge {
  @JavascriptInterface public void save(String key,String data){if(key.equals("draft")||key.equals("result"))prefs.edit().putString(key,data).apply();}
  @JavascriptInterface public String load(String key){return prefs.getString(key,"");}
  @JavascriptInterface public void share(String data){runOnUiThread(()->{Intent i=new Intent(Intent.ACTION_SEND);i.setType("text/plain");i.putExtra(Intent.EXTRA_TEXT,data);startActivity(Intent.createChooser(i,"اشتراک‌گذاری"));});}
 }
}
