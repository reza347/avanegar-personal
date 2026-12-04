package ir.tipax.receiverbridge;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.Manifest;
import android.content.pm.PackageManager;
import org.json.JSONArray;
import org.json.JSONObject;
import java.net.HttpURLConnection;
import java.net.URL;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;

public final class SyncCore {
  private SyncCore() {}
  static SharedPreferences prefs(Context c) { return c.getSharedPreferences("tipax_receiver",Context.MODE_PRIVATE); }
  static String secret(Context c) {
    SharedPreferences p=prefs(c); String s=p.getString("secret","");
    if (!s.isEmpty()) return s;
    byte[] b=new byte[32]; new SecureRandom().nextBytes(b); StringBuilder out=new StringBuilder();
    for(byte v:b) out.append(String.format(java.util.Locale.ROOT,"%02x",v & 255));
    s=out.toString(); p.edit().putString("secret",s).apply(); return s;
  }
  static String base(Context c) {return prefs(c).getString("endpoint","https://adresyar.ir/sms/api/tipax_bridge.php");}
  static JSONObject call(Context c, JSONObject data) throws Exception {
    URL url = new URL(base(c));
    if (!"https".equalsIgnoreCase(url.getProtocol())) throw new IllegalArgumentException("اتصال فقط با HTTPS مجاز است");
    HttpURLConnection x=(HttpURLConnection)url.openConnection();
    x.setConnectTimeout(12000);x.setReadTimeout(20000);x.setRequestMethod("POST");x.setDoOutput(true);
    x.setRequestProperty("Content-Type","application/json; charset=utf-8");
    try {
      byte[] b=data.toString().getBytes(StandardCharsets.UTF_8);
      try(OutputStream o=x.getOutputStream()) {o.write(b);}
      int status=x.getResponseCode();
      InputStream raw=(status>=200 && status<300)?x.getInputStream():x.getErrorStream();
      if (raw==null) throw new Exception("پاسخی از سرور دریافت نشد: "+status);
      String result;try(InputStream is=raw) {result=new String(is.readAllBytes(),StandardCharsets.UTF_8);}
      JSONObject parsed=new JSONObject(result);
      if(status>=400 || !parsed.optBoolean("ok",false)) throw new Exception(parsed.optString("error","خطای سرور: "+status));
      return parsed;
    } finally {x.disconnect();}
  }
  public static JSONObject sync(Context c) throws Exception {
    SharedPreferences p=prefs(c);
    String id=p.getString("device_id","");
    if (id.isEmpty()) {
      JSONObject reg=new JSONObject().put("op","register").put("secret",secret(c));
      JSONObject result=call(c,reg); id=result.getString("device_id");
      p.edit().putString("device_id",id).apply();
    }
    JSONObject response=call(c,new JSONObject().put("op","poll").put("device_id",id).put("secret",secret(c)));
    JSONArray existing=new JSONArray(p.getString("jobs","[]"));
    JSONArray incoming=response.optJSONArray("jobs");
    int added=0;
    if(incoming!=null) for(int i=0;i<incoming.length();i++) {
      JSONObject job=incoming.optJSONObject(i); if(job==null) continue;
      String jobId=job.optString("id"); boolean found=false;
      for(int j=0;j<existing.length();j++) if(jobId.equals(existing.optJSONObject(j).optString("id"))) {found=true;break;}
      if(!found) {existing.put(job); added++;}
      try{call(c,new JSONObject().put("op","ack").put("device_id",id).put("secret",secret(c)).put("job_id",jobId));}catch(Exception ignored){}
    }
    p.edit().putString("jobs",existing.toString()).putString("pairs",response.optJSONArray("pair_requests")==null?"[]":response.optJSONArray("pair_requests").toString()).apply();
    if(added>0) notifyJobs(c,added);
    return new JSONObject().put("new_jobs",added).put("pairs",response.optJSONArray("pair_requests")==null?new JSONArray():response.optJSONArray("pair_requests"));
  }
  static void approve(Context c,String pairId,boolean allow) throws Exception {
    call(c,new JSONObject().put("op","approve_pair").put("device_id",prefs(c).getString("device_id",""))
      .put("secret",secret(c)).put("pair_id",pairId).put("allow",allow));
  }
  public static void schedule(Context c) {
    JobScheduler js=(JobScheduler)c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
    if(js==null)return;
    JobInfo job=new JobInfo.Builder(4711,new ComponentName(c,SyncJobService.class))
      .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(false).setPeriodic(15*60*1000L).build();
    js.schedule(job);
  }
  static void notifyJobs(Context c,int n) {
    NotificationManager nm=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);if(nm==null)return;
    if(Build.VERSION.SDK_INT>=33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return;
    String channel="tipax_jobs";nm.createNotificationChannel(new NotificationChannel(channel,"لیست‌های دریافتی",NotificationManager.IMPORTANCE_DEFAULT));
    Notification notification=new Notification.Builder(c,channel).setSmallIcon(android.R.drawable.ic_dialog_email)
      .setContentTitle("تیپاکس").setContentText(n+" لیست کار جدید دریافت شد").setAutoCancel(true).build();
    nm.notify(4711,notification);
  }
}