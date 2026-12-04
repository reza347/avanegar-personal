package ir.tipax.receiverbridge;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.ContentProviderOperation;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.ContactsContract;
import android.telephony.SmsManager;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Locale;

public class MainActivity extends Activity {
  final int GREEN=Color.rgb(0,121,94), DARK=Color.rgb(0,79,66), PALE=Color.rgb(226,247,241);
  final Handler handler=new Handler(Looper.getMainLooper());
  LinearLayout root,body; ScrollView scroll; int currentJob=-1; EditText messageField;
  final HashSet<Integer> selected=new HashSet<>();
  final int REQ_SMS=41,REQ_CONTACTS=42,REQ_VCF=43;
  @Override public void onCreate(Bundle b){super.onCreate(b);getWindow().setStatusBarColor(DARK);getWindow().setNavigationBarColor(Color.BLACK);
    getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
    SyncCore.secret(this); SyncCore.schedule(this); showHome(); sync(false);
  }
  int dp(float v){return (int)(getResources().getDisplayMetrics().density*v+0.5f);}
  GradientDrawable bg(int color,int radius){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));return g;}
  TextView label(String t,int sp,boolean bold,int color){TextView v=new TextView(this);v.setText(t);v.setTextColor(color);v.setTextSize(sp);v.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);if(bold)v.setTypeface(null,Typeface.BOLD);return v;}
  LinearLayout column(){LinearLayout c=new LinearLayout(this);c.setOrientation(LinearLayout.VERTICAL);c.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);return c;}
  LinearLayout row(){LinearLayout r=new LinearLayout(this);r.setOrientation(LinearLayout.HORIZONTAL);r.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);r.setGravity(Gravity.CENTER_VERTICAL);return r;}
  void pad(View v,int n){v.setPadding(dp(n),dp(n),dp(n),dp(n));}
  void add(LinearLayout target,View v){target.addView(v,new LinearLayout.LayoutParams(-1,-2));}
  void gap(LinearLayout target,int n){View v=new View(this);target.addView(v,new LinearLayout.LayoutParams(1,dp(n)));}
  LinearLayout card(LinearLayout target){LinearLayout c=column();pad(c,14);c.setBackground(bg(Color.WHITE,16));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,0,0,dp(10));target.addView(c,lp);return c;}
  Button button(String s,Runnable action,boolean filled){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextSize(14);
    b.setTextColor(filled?Color.WHITE:DARK);b.setBackground(bg(filled?GREEN:PALE,14));b.setOnClickListener(v->action.run());return b;}
  void init(String title){root=column();root.setBackgroundColor(Color.rgb(246,249,248));setContentView(root);
    LinearLayout head=column();head.setBackgroundColor(GREEN);pad(head,18);
    add(head,label("تیپاکس | مدیریت پیامک",21,true,Color.WHITE));
    add(head,label(title,13,false,Color.WHITE));add(root,head);
    scroll=new ScrollView(this);body=column();pad(body,14);scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
    LinearLayout nav=row();nav.setBackgroundColor(Color.WHITE);
    for(String name:new String[]{"خانه","گیرندگان","گزارش","تنظیمات"}){Button b=button(name,()->{
        if(name.equals("خانه"))showHome();else if(name.equals("گیرندگان")) {if(currentJob>=0)showJob(currentJob);else showHome();}
        else if(name.equals("گزارش"))report();else settings();},false);
      nav.addView(b,new LinearLayout.LayoutParams(0,dp(54),1));}
    add(root,nav);
  }
  JSONArray jobs(){try{return new JSONArray(SyncCore.prefs(this).getString("jobs","[]"));}catch(Exception e){return new JSONArray();}}
  JSONObject job(int ix){return jobs().optJSONObject(ix);}
  void showHome(){currentJob=-1;init("لیست کارهای دریافتی");String id=SyncCore.prefs(this).getString("device_id","هنوز ثبت نشده");
    LinearLayout c=card(body);add(c,label("شناسه این گوشی: "+id,20,true,DARK));
    add(c,label("شناسه را در افزونه تیپاکس وارد کنید تا لیست به این گوشی برسد.",12,false,Color.DKGRAY));
    add(c,button("دریافت و بررسی لیست‌های جدید",()->sync(true),true));
    JSONArray all=jobs();LinearLayout c2=card(body);add(c2,label("لیست کارها: "+all.length(),18,true,DARK));
    if(all.length()==0)add(c2,label("هنوز لیستی دریافت نشده است. اتصال سرور را در تنظیمات بررسی کنید.",13,false,Color.GRAY));
    for(int i=all.length()-1;i>=0;i--){final int index=i;JSONObject x=all.optJSONObject(i);if(x==null)continue;
      LinearLayout item=card(body);add(item,label(x.optString("title","لیست گیرندگان تیپاکس"),16,true,DARK));
      add(item,label(x.optJSONArray("recipients")==null?"۰ گیرنده":x.optJSONArray("recipients").length()+" گیرنده",13,false,Color.DKGRAY));
      add(item,button("مشاهده گیرندگان",()->showJob(index),true));}
  }
  void sync(boolean showInfo){new Thread(()->{try{JSONObject res=SyncCore.sync(this);runOnUiThread(()->{
      if(showInfo)toast(res.optInt("new_jobs")+" لیست جدید دریافت شد");if(currentJob==-1)showHome();
      JSONArray p=res.optJSONArray("pairs");if(p!=null && p.length()>0)showPairRequests(p);
    });}catch(Exception e){if(showInfo)runOnUiThread(()->dialog("خطا در اتصال",e.getMessage()));}
    }).start();}
  void showPairRequests(JSONArray arr){JSONObject one=arr.optJSONObject(0);if(one==null)return;
    String pairId=one.optString("id");String label=one.optString("label","افزونه جدید");
    new AlertDialog.Builder(this).setTitle("درخواست اتصال افزونه").setMessage("آیا اتصال «"+label+"» به این گوشی را تأیید می‌کنی؟")
      .setPositiveButton("تأیید", (d,w)->approve(pairId,true)).setNegativeButton("رد", (d,w)->approve(pairId,false)).show();}
  void approve(String id,boolean value){new Thread(()->{try{SyncCore.approve(this,id,value);runOnUiThread(()->toast(value?"اتصال تأیید شد":"اتصال رد شد"));}
    catch(Exception e){runOnUiThread(()->dialog("خطا",e.getMessage()));}}).start();}
  void settings(){init("تنظیمات اتصال");LinearLayout c=card(body);
    add(c,label("شناسه اختصاصی دستگاه",17,true,DARK));
    String id=SyncCore.prefs(this).getString("device_id","در انتظار ثبت");
    add(c,label(id,28,true,GREEN));
    add(c,button("کپی شناسه",()->{android.content.ClipboardManager cm=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
      cm.setPrimaryClip(android.content.ClipData.newPlainText("شناسه",id));toast("شناسه کپی شد");},false));
    gap(c,18);add(c,label("آدرس سرویس امن دریافت اطلاعات",14,true,DARK));
    EditText endpoint=new EditText(this);endpoint.setText(SyncCore.base(this));endpoint.setTextSize(13);endpoint.setInputType(17);add(c,endpoint);
    add(c,button("ذخیره و اتصال",()->{String val=endpoint.getText().toString().trim();
      if(!val.startsWith("https://")) {toast("آدرس باید HTTPS باشد");return;}
      SyncCore.prefs(this).edit().putString("endpoint",val).apply();sync(true);toast("آدرس ذخیره شد");},true));
    add(c,label("شناسه ۸ رقمی به‌صورت خودکار از سرور دریافت می‌شود؛ نیازی به ورود توکن نیست. اولین اتصال هر افزونه باید روی گوشی تأیید شود.",12,false,Color.DKGRAY));
    add(c,button("بررسی درخواست‌های اتصال",()->sync(true),false));
  }
  void showJob(int ix){JSONObject j=job(ix);if(j==null){showHome();return;}currentJob=ix;selected.clear();init("گیرندگان");
    JSONArray rec=j.optJSONArray("recipients");if(rec==null)rec=new JSONArray();
    LinearLayout top=card(body);add(top,label(j.optString("title","لیست تیپاکس"),19,true,DARK));
    add(top,label(rec.length()+" گیرنده | "+j.optString("created_at",""),13,false,Color.DKGRAY));
    final JSONArray list=rec; JSONObject status=status();
    for(int i=0;i<list.length();i++){JSONObject r=list.optJSONObject(i);if(r==null)continue;
      String key=makeKey(j,r);if(!"ارسال شد".equals(status.optJSONObject(key)==null?"":status.optJSONObject(key).optString("status")))selected.add(i);}
    add(top,button("انتخاب همه / برداشتن همه",()->{
      if(selected.size()==list.length())selected.clear();else for(int k=0;k<list.length();k++)selected.add(k);
      showRecipientPicker(list,j);},false));
    showRecipientPicker(list,j);
  }
  LinearLayout picker;
  void showRecipientPicker(JSONArray rec,JSONObject j){
    if(picker!=null && picker.getParent()!=null)((ViewGroup)picker.getParent()).removeView(picker);
    picker=card(body);add(picker,label("گیرندگان انتخاب‌شده: "+selected.size(),16,true,DARK));
    JSONObject statuses=status();
    for(int i=0;i<rec.length();i++){JSONObject r=rec.optJSONObject(i);if(r==null)continue;int idx=i;
      CheckBox cb=new CheckBox(this);String full=r.optString("name","بدون نام");
      String phone=r.optString("phone","");String current=statuses.optJSONObject(makeKey(j,r))==null?"":statuses.optJSONObject(makeKey(j,r)).optString("status","");
      cb.setText(full+"  |  "+phone+"\n"+r.optString("date","")+"  "+(!current.isEmpty()?" | "+current:""));
      cb.setTextSize(13);cb.setPadding(dp(2),dp(7),dp(2),dp(7));cb.setChecked(selected.contains(i));
      if("ارسال شد".equals(current))cb.setAlpha(0.5f);
      cb.setOnCheckedChangeListener((v,checked)->{if(checked)selected.add(idx);else selected.remove(idx);});
      add(picker,cb);
    }
    add(picker,button("ذخیره مخاطبین در گوشی",()->saveContacts(),false));
    add(picker,button("ساخت فایل مخاطبین VCF",()->exportVcf(),false));
    gap(picker,8);add(picker,label("متن پیامک",16,true,DARK));
    messageField=new EditText(this);messageField.setMinLines(4);messageField.setGravity(Gravity.TOP|Gravity.RIGHT);
    messageField.setHint("متن پیامک را وارد کنید");
    messageField.setText(SyncCore.prefs(this).getString("last_message",""));add(picker,messageField);
    add(picker,button("تأیید و ارسال پیامک با سیم‌کارت",()->confirmSms(),true));
  }
  JSONObject status(){try{return new JSONObject(SyncCore.prefs(this).getString("statuses","{}"));}catch(Exception e){return new JSONObject();}}
  String makeKey(JSONObject j,JSONObject r){return j.optString("id")+"_"+r.optString("phone");}
  void confirmSms(){if(currentJob<0)return;JSONObject j=job(currentJob);if(j==null)return;
    String text=messageField==null?"":messageField.getText().toString().trim();
    if(text.isEmpty()||selected.isEmpty()){toast("متن پیام و گیرنده‌های انتخاب‌شده را مشخص کن");return;}
    SyncCore.prefs(this).edit().putString("last_message",text).apply();
    new AlertDialog.Builder(this).setTitle("تأیید ارسال واقعی").setMessage("برای "+selected.size()+" گیرنده پیامک از سیم‌کارت گوشی ارسال شود؟ هزینه اپراتور اعمال می‌شود.")
      .setPositiveButton("ارسال", (d,w)->{if(checkSelfPermission(Manifest.permission.SEND_SMS)!=PackageManager.PERMISSION_GRANTED)
        requestPermissions(new String[]{Manifest.permission.SEND_SMS},REQ_SMS);else sendSms();})
      .setNegativeButton("انصراف",null).show();
  }
  void sendSms(){JSONObject j=job(currentJob);if(j==null)return;JSONArray rec=j.optJSONArray("recipients");if(rec==null)return;
    String text=SyncCore.prefs(this).getString("last_message","");ArrayList<Integer> target=new ArrayList<>(selected);
    java.util.Collections.sort(target);SmsManager manager=SmsManager.getDefault();
    JSONObject statuses=status();int scheduled=0;
    for(Integer n:target){JSONObject r=rec.optJSONObject(n);if(r==null)continue;String phone=r.optString("phone","");
      if(!phone.matches("[+]?[0-9]{10,15}"))continue;
      String key=makeKey(j,r);JSONObject prior=statuses.optJSONObject(key);
      if(prior!=null && ("ارسال شد".equals(prior.optString("status"))||"در حال ارسال".equals(prior.optString("status"))))continue;
      try{
        ArrayList<String> parts=manager.divideMessage(text);
        JSONObject st=new JSONObject().put("name",r.optString("name")).put("phone",phone).put("status","در حال ارسال")
          .put("parts",parts.size()).put("parts_done",0).put("updated_at",System.currentTimeMillis());
        statuses.put(key,st);SyncCore.prefs(this).edit().putString("statuses",statuses.toString()).commit();
        ArrayList<PendingIntent> sent=new ArrayList<>(),delivered=new ArrayList<>();
        int request=Math.abs((key+System.nanoTime()).hashCode());
        for(int k=0;k<parts.size();k++){
          Intent si=new Intent(this,SmsStatusReceiver.class).setAction("TIPAX_SENT").putExtra("key",key);
          Intent di=new Intent(this,SmsStatusReceiver.class).setAction("TIPAX_DELIVERED").putExtra("key",key);
          sent.add(PendingIntent.getBroadcast(this,request+k,si,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE));
          delivered.add(PendingIntent.getBroadcast(this,request+k+1000,di,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE));
        }
        manager.sendMultipartTextMessage(phone,null,parts,sent,delivered);scheduled++;
      }catch(Exception e){try{statuses.put(key,new JSONObject().put("phone",phone).put("name",r.optString("name")).put("status","ناموفق").put("error",e.getMessage()));}catch(Exception ignored){}}
    }
    SyncCore.prefs(this).edit().putString("statuses",statuses.toString()).apply();
    toast(scheduled+" پیامک به سرویس ارسال گوشی سپرده شد؛ گزارش را بررسی کن");showJob(currentJob);
  }
  void saveContacts(){if(currentJob<0)return;if(checkSelfPermission(Manifest.permission.WRITE_CONTACTS)!=PackageManager.PERMISSION_GRANTED){
      requestPermissions(new String[]{Manifest.permission.WRITE_CONTACTS},REQ_CONTACTS);return;}
    JSONObject j=job(currentJob);if(j==null)return;JSONArray r=j.optJSONArray("recipients");if(r==null)return;
    HashSet<String> existing=new HashSet<>();
    String cache=SyncCore.prefs(this).getString("saved_phones","");
    for(String p:cache.split(","))existing.add(p);
    int added=0;
    for(int i=0;i<r.length();i++){JSONObject item=r.optJSONObject(i);if(item==null)continue;
      String phone=item.optString("phone","").trim();String name=item.optString("name","").trim();
      if(name.isEmpty()||!phone.matches("[+]?[0-9]{10,15}")||existing.contains(phone))continue;
      ArrayList<ContentProviderOperation> ops=new ArrayList<>();
      ops.add(ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI).withValue(ContactsContract.RawContacts.ACCOUNT_TYPE,null)
        .withValue(ContactsContract.RawContacts.ACCOUNT_NAME,null).build());
      ops.add(ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI).withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID,0)
        .withValue(ContactsContract.Data.MIMETYPE,ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE)
        .withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME,name).build());
      ops.add(ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI).withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID,0)
        .withValue(ContactsContract.Data.MIMETYPE,ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE)
        .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER,phone)
        .withValue(ContactsContract.CommonDataKinds.Phone.TYPE,ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE).build());
      try{getContentResolver().applyBatch(ContactsContract.AUTHORITY,ops);existing.add(phone);added++;}catch(Exception ignored){}
    }
    SyncCore.prefs(this).edit().putString("saved_phones",String.join(",",existing)).apply();
    toast(added+" مخاطب جدید در دفترچه تلفن ثبت شد");
  }
  void exportVcf(){if(currentJob<0)return;Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);
    i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("text/vcard");i.putExtra(Intent.EXTRA_TITLE,"tipax-contacts.vcf");
    startActivityForResult(i,REQ_VCF);
  }
  @Override protected void onActivityResult(int req,int res,Intent data){super.onActivityResult(req,res,data);
    if(req!=REQ_VCF||res!=RESULT_OK||data==null||data.getData()==null||currentJob<0)return;
    try(OutputStream out=getContentResolver().openOutputStream(data.getData())) {
      JSONObject j=job(currentJob);JSONArray arr=j.optJSONArray("recipients");StringBuilder b=new StringBuilder();
      if(arr!=null)for(int n=0;n<arr.length();n++){JSONObject r=arr.optJSONObject(n);if(r==null)continue;
        String name=r.optString("name").replace("\n"," ").replace(";"," ").replace(","," ");
        String phone=r.optString("phone");if(!phone.matches("[+]?[0-9]{10,15}"))continue;
        b.append("BEGIN:VCARD\r\nVERSION:3.0\r\nFN:").append(name).append("\r\nN:").append(name).append(";;;;\r\nTEL;TYPE=CELL:").append(phone)
          .append("\r\nEND:VCARD\r\n");
      }
      if(out!=null)out.write(b.toString().getBytes(StandardCharsets.UTF_8));toast("فایل VCF ذخیره شد");
    }catch(Exception e){dialog("خطا",e.getMessage());}
  }
  void report(){init("گزارش پیامک‌ها");JSONObject all=status();int ok=0,fail=0,pending=0;
    for(java.util.Iterator<String> it=all.keys();it.hasNext();){String key=it.next();JSONObject s=all.optJSONObject(key);if(s==null)continue;String st=s.optString("status");
      if("ارسال شد".equals(st))ok++;else if("ناموفق".equals(st))fail++;else pending++;}
    LinearLayout stats=card(body);add(stats,label("ارسال‌شده: "+ok+"   ناموفق: "+fail+"   در انتظار: "+pending,16,true,DARK));
    for(java.util.Iterator<String> it=all.keys();it.hasNext();){String key=it.next();JSONObject s=all.optJSONObject(key);if(s==null)continue;
      LinearLayout c=card(body);add(c,label(s.optString("name")+" | "+s.optString("phone"),14,true,DARK));
      add(c,label(s.optString("status")+(s.optBoolean("delivered")?" | تحویل به شبکه تأیید شد":""),12,false,Color.DKGRAY));
    }
    add(card(body),label("«ارسال شد» نتیجه تأیید ارسال توسط اندروید است؛ تحویل نهایی به گیرنده همیشه قابل تضمین نیست.",12,false,Color.GRAY));
  }
  void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
  void dialog(String t,String m){new AlertDialog.Builder(this).setTitle(t).setMessage(m).setPositiveButton("باشه",null).show();}
  @Override public void onRequestPermissionsResult(int req,String[] permissions,int[] result){super.onRequestPermissionsResult(req,permissions,result);
    if(result.length==0||result[0]!=PackageManager.PERMISSION_GRANTED){toast("مجوز لازم تأیید نشد");return;}
    if(req==REQ_SMS)sendSms();else if(req==REQ_CONTACTS)saveContacts();
  }
}