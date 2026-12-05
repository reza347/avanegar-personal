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

  static String serverError(String error,int status) {
    String value=error==null?"":error.toLowerCase(java.util.Locale.ROOT);
    if(status==404)return "آدرس سرویس ارتباطی تیپاکس روی سرور پیدا نشد (کد ۴۰۴). آدرس سرویس را در تنظیمات بررسی کنید.";
    if(status==401||status==403)return "دسترسی به سرویس ارتباطی تأیید نشد. اگر گوشی قبلاً ثبت شده، تنظیمات اتصال را بررسی کنید.";
    if(status==429)return "درخواست‌های زیادی به سرور ارسال شده است. کمی بعد دوباره تلاش کنید.";
    if(status>=500)return "سرویس ارتباطی روی سرور با مشکل روبه‌رو است (کد "+status+"). با مدیر سرور تماس بگیرید.";
    if(value.contains("unknown device"))return "شناسه این گوشی در سرویس ارتباطی پیدا نشد. وضعیت ثبت دستگاه را بررسی کنید.";
    if(value.contains("unauthorized")||value.contains("credential"))return "اعتبار اتصال دستگاه تأیید نشد. تنظیمات اتصال را بررسی کنید.";
    if(value.contains("pairing"))return "درخواست اتصال افزونه پیدا نشد یا مهلت تأیید آن تمام شده است.";
    if(value.contains("invalid json"))return "سرور اطلاعات ارسالی را نپذیرفت. نسخه سرویس ارتباطی نیاز به بررسی دارد.";
    if(value.contains("storage")||value.contains("database"))return "فضای ذخیره‌سازی سرویس ارتباطی روی سرور در دسترس نیست.";
    return "درخواست توسط سرویس ارتباطی پذیرفته نشد"+(status>0?" (کد "+status+")":"")+". لطفاً تنظیمات سرور را بررسی کنید.";
  }
  static String humanError(Throwable error){
    if(error==null)return "خطای نامشخص رخ داد. لطفاً دوباره تلاش کنید.";
    Throwable e=error;
    while(e!=null){
      if(e instanceof java.net.UnknownHostException)return "آدرس سرور پیدا نشد. اتصال اینترنت و آدرس سرویس را بررسی کنید.";
      if(e instanceof java.net.SocketTimeoutException)return "پاسخ سرور بیش از حد طول کشید. اینترنت یا وضعیت سرور را بررسی کنید.";
      if(e instanceof java.net.ConnectException)return "ارتباط با سرور برقرار نشد. ممکن است سرویس در دسترس نباشد.";
      if(e instanceof javax.net.ssl.SSLException)return "اتصال امن به سرور برقرار نشد. گواهی امنیتی HTTPS را بررسی کنید.";
      e=e.getCause();
    }
    String msg=error.getMessage()==null?"":error.getMessage();
    String low=msg.toLowerCase(java.util.Locale.ROOT);
    if(low.contains("<!doctype")||low.contains("<html")||low.contains("jsonobject")||low.contains("jsonexception")||low.contains("unexpected character"))
      return "سرور به‌جای اطلاعات مورد انتظار، یک صفحه وب فرستاده است. احتمالاً سرویس ارتباطی تیپاکس روی این آدرس نصب یا فعال نیست.";
    if(low.contains("connection refused"))return "سرور اتصال را نپذیرفت. وضعیت سرویس ارتباطی را بررسی کنید.";
    if(low.contains("unable to resolve host"))return "آدرس سرور پیدا نشد. اتصال اینترنت را بررسی کنید.";
    if(low.contains("failed to connect"))return "ارتباط با سرور برقرار نشد. لطفاً اتصال اینترنت و سرویس را بررسی کنید.";
    if(error instanceof org.json.JSONException)return "اطلاعات دریافتی از سرور معتبر نیست. سرویس ارتباطی نیاز به بررسی دارد.";
    if(msg.matches("(?s).*[؀-ۿ].*"))return msg;
    return "عملیات انجام نشد. اتصال اینترنت و تنظیمات سرویس ارتباطی را بررسی کنید.";
  }
  static JSONObject call(Context c, JSONObject data) throws Exception {
    URL url=new URL(base(c));
    if(!"https".equalsIgnoreCase(url.getProtocol()))throw new IllegalArgumentException("اتصال فقط از طریق HTTPS مجاز است.");
    HttpURLConnection x=(HttpURLConnection)url.openConnection();
    x.setConnectTimeout(12000);
    x.setReadTimeout(20000);
    x.setRequestMethod("POST");
    x.setDoOutput(true);
    x.setRequestProperty("Content-Type","application/json; charset=utf-8");
    x.setRequestProperty("Accept","application/json");
    try {
      byte[] payload=data.toString().getBytes(StandardCharsets.UTF_8);
      try(OutputStream out=x.getOutputStream()){out.write(payload);}
      int status=x.getResponseCode();
      InputStream raw=status>=200&&status<300?x.getInputStream():x.getErrorStream();
      if(raw==null)throw new Exception("سرور پاسخی برنگرداند (کد "+status+").");
      byte[] bytes;
      try(InputStream is=raw){bytes=is.readNBytes(262145);}
      if(bytes.length>262144)throw new Exception("پاسخ دریافتی از سرور بیش از حد بزرگ است و با سرویس ارتباطی سازگار نیست.");
      String content=new String(bytes,StandardCharsets.UTF_8).trim();
      if(status==404||status==401||status==403||status==429||status>=500)
        throw new Exception(serverError("",status));
      if(content.isEmpty())throw new Exception("سرور پاسخ خالی برگرداند. سرویس ارتباطی تیپاکس را بررسی کنید.");
      if(content.startsWith("<")||content.toLowerCase(java.util.Locale.ROOT).startsWith("<!doctype"))
        throw new Exception("سرور به‌جای اطلاعات مورد انتظار، صفحه وب فرستاده است. احتمالاً فایل سرویس ارتباطی تیپاکس روی این آدرس نصب یا فعال نیست.");
      JSONObject parsed;
      try{parsed=new JSONObject(content);}
      catch(org.json.JSONException ex){
        throw new Exception("پاسخ سرور معتبر نیست و با فرمت ارتباطی برنامه هماهنگی ندارد. تنظیمات سرویس ارتباطی را بررسی کنید.");
      }
      if(!parsed.optBoolean("ok",false))
        throw new Exception(serverError(parsed.optString("error",""),status));
      if(status<200||status>=300)throw new Exception(serverError("",status));
      return parsed;
    }finally{x.disconnect();}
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