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
  final int GREEN=Color.rgb(0,122,98), DARK=Color.rgb(0,79,66), PALE=Color.rgb(228,248,241), PAPER=Color.rgb(248,250,251), TEXT=Color.rgb(34,54,60), MUTED=Color.rgb(102,117,122);
  final Handler handler=new Handler(Looper.getMainLooper());
  LinearLayout root,body; ScrollView scroll; int currentJob=-1; EditText messageField; LinearLayout picker; String chosenDate="همه تاریخ‌ها",searchTerm=""; boolean showingSms=false;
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
  LinearLayout card(LinearLayout target){LinearLayout c=column();pad(c,16);c.setElevation(dp(2));c.setBackground(bg(Color.WHITE,20));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(dp(1),dp(1),dp(1),dp(12));target.addView(c,lp);return c;}
  Button button(String s,Runnable action,boolean filled){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextSize(13);b.setTypeface(null,Typeface.BOLD);b.setMinHeight(dp(48));b.setPadding(dp(9),dp(6),dp(9),dp(6));b.setTextColor(filled?Color.WHITE:DARK);b.setBackground(bg(filled?GREEN:PALE,14));b.setOnClickListener(v->action.run());return b;}
  void init(String title){root=column();root.setBackgroundColor(PAPER);setContentView(root);
    LinearLayout head=column();head.setPadding(dp(20),dp(24),dp(20),dp(22));GradientDrawable hg=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{DARK,GREEN});hg.setCornerRadii(new float[]{0,0,0,0,dp(22),dp(22),dp(22),dp(22)});head.setBackground(hg);
    add(head,label("◈   تیپاکس | مدیریت پیامک",21,true,Color.WHITE));gap(head,8);add(head,label(title,13,false,Color.rgb(220,247,236)));add(root,head);
    scroll=new ScrollView(this);scroll.setFillViewport(false);body=column();pad(body,14);scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
    LinearLayout nav=row();nav.setBackground(bg(Color.WHITE,22));nav.setElevation(dp(10));nav.setPadding(dp(3),dp(7),dp(3),dp(7));
    for(String name:new String[]{"خانه","مخاطبین","گزارش","تنظیمات"}){
      String symbol=name.equals("خانه")?"⌂":name.equals("مخاطبین")?"♧":name.equals("گزارش")?"▥":"⚙";
      boolean active=(name.equals("خانه")&&title.contains("کارهای"))||(name.equals("مخاطبین")&&title.equals("گیرندگان"))||(name.equals("گزارش")&&title.contains("گزارش"))||(name.equals("تنظیمات")&&title.contains("تنظیمات"));
      TextView tab=label(symbol+"\n"+name,12,active,active?Color.WHITE:TEXT);tab.setGravity(Gravity.CENTER);tab.setPadding(dp(3),dp(6),dp(3),dp(6));tab.setBackground(bg(active?GREEN:Color.TRANSPARENT,16));
      tab.setOnClickListener(v->{if(name.equals("خانه"))showHome();else if(name.equals("مخاطبین")){if(currentJob>=0)showJob(currentJob);else showHome();}else if(name.equals("گزارش"))report();else settings();});
      nav.addView(tab,new LinearLayout.LayoutParams(0,dp(62),1));}
    add(root,nav);
  }
  JSONArray jobs(){try{return new JSONArray(SyncCore.prefs(this).getString("jobs","[]"));}catch(Exception e){return new JSONArray();}}
  JSONObject job(int ix){return jobs().optJSONObject(ix);}
  void showHome(){currentJob=-1;showingSms=false;init("داشبورد و لیست کارهای دریافتی");
    String id=SyncCore.prefs(this).getString("device_id","");
    LinearLayout connection=card(body);add(connection,label((id.isEmpty()?"◌  در انتظار اتصال به افزونه":"✓  شناسه گوشی: "+id),17,true,DARK));gap(connection,5);
    add(connection,label(id.isEmpty()?"پس از فعال‌سازی سرویس واسط، شناسه اختصاصی این گوشی اینجا نمایش داده می‌شود.":"شناسه را در افزونه تیپاکس انتخاب کنید تا لیست جدید دریافت شود.",12,false,MUTED));
    add(connection,button("↓  دریافت لیست جدید از افزونه",()->sync(true),true));
    JSONArray all=jobs();int count=0;for(int i=0;i<all.length();i++){JSONObject j=all.optJSONObject(i);if(j!=null&&j.optJSONArray("recipients")!=null)count+=j.optJSONArray("recipients").length();}
    LinearLayout stats=row();LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,-2);sp.setMargins(0,0,0,dp(12));body.addView(stats,sp);
    addTile(stats,"♧",String.valueOf(count),"گیرنده");addTile(stats,"▣",String.valueOf(all.length()),"لیست جدید");addTile(stats,"▥","↗","گزارش ارسال");
    LinearLayout heading=row();TextView h=label("☷  لیست کارها",20,true,DARK);heading.addView(h,new LinearLayout.LayoutParams(0,-2,1));TextView sub=label(all.length()+" لیست",12,false,MUTED);heading.addView(sub);add(body,heading);gap(body,8);
    if(all.length()==0){LinearLayout empty=card(body);add(empty,label("هنوز هیچ لیستی دریافت نشده است",16,true,TEXT));gap(empty,6);add(empty,label("پس از اتصال سرویس، لیست‌های ارسالی افزونه در این قسمت نمایش داده می‌شوند.",12,false,MUTED));}
    for(int i=all.length()-1;i>=0;i--){final int ix=i;JSONObject j=all.optJSONObject(i);if(j==null)continue;LinearLayout item=card(body);
      add(item,label("◈  "+j.optString("title","ارسالی تیپاکس"),16,true,DARK));gap(item,6);
      int n=j.optJSONArray("recipients")==null?0:j.optJSONArray("recipients").length();
      add(item,label(n+" گیرنده    •    "+j.optString("created_at",""),12,false,MUTED));
      add(item,button("مشاهده لیست گیرندگان  ‹",()->showJob(ix),false));}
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
  void showJob(int ix){JSONObject j=job(ix);if(j==null){showHome();return;}currentJob=ix;showingSms=false;chosenDate="همه تاریخ‌ها";searchTerm="";selected.clear();init("گیرندگان");
    JSONArray rec=j.optJSONArray("recipients");if(rec==null)rec=new JSONArray();final JSONArray list=rec;
    JSONObject statuses=status();for(int i=0;i<list.length();i++){JSONObject r=list.optJSONObject(i);if(r==null)continue;
      JSONObject st=statuses.optJSONObject(makeKey(j,r));if(st==null||!"ارسال شد".equals(st.optString("status")))selected.add(i);}
    LinearLayout title=card(body);add(title,label(j.optString("title","لیست گیرندگان تیپاکس"),18,true,DARK));add(title,label(rec.length()+" گیرنده • "+j.optString("created_at",""),12,false,MUTED));
    LinearLayout controls=card(body);add(controls,label("انتخاب تاریخ",14,true,TEXT));
    java.util.TreeSet<String> dates=new java.util.TreeSet<>();for(int i=0;i<rec.length();i++){JSONObject x=rec.optJSONObject(i);if(x!=null&&!x.optString("date","").isEmpty())dates.add(x.optString("date"));}
    java.util.ArrayList<String> options=new java.util.ArrayList<>();options.add("همه تاریخ‌ها");options.addAll(dates);
    Spinner spinner=new Spinner(this);spinner.setBackground(bg(PALE,12));
    ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,options);spinner.setAdapter(adapter);add(controls,spinner);
    spinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onNothingSelected(android.widget.AdapterView<?> p){}public void onItemSelected(android.widget.AdapterView<?> p,View v,int pos,long id){chosenDate=options.get(pos);showRecipientPicker(list,j);}});
    EditText search=new EditText(this);search.setSingleLine(true);search.setTextSize(14);search.setHint("⌕  جستجو در نام یا شماره...");search.setBackground(bg(Color.rgb(241,245,246),12));search.setPadding(dp(12),dp(12),dp(12),dp(12));add(controls,search);
    search.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int before,int count){searchTerm=s.toString().trim();showRecipientPicker(list,j);}public void afterTextChanged(android.text.Editable e){}});
    showRecipientPicker(list,j);
  }
  void showRecipientPicker(JSONArray rec,JSONObject j){
    if(picker!=null&&picker.getParent()!=null)((ViewGroup)picker.getParent()).removeView(picker);
    picker=card(body);JSONObject statuses=status();java.util.ArrayList<Integer> visible=new java.util.ArrayList<>();
    for(int i=0;i<rec.length();i++){JSONObject r=rec.optJSONObject(i);if(r==null)continue;
      if(!"همه تاریخ‌ها".equals(chosenDate)&&!chosenDate.equals(r.optString("date")))continue;
      if(!searchTerm.isEmpty()&&!((r.optString("name")+" "+r.optString("phone")).contains(searchTerm)))continue;visible.add(i);}
    LinearLayout header=row();TextView number=label("گیرندگان  •  "+visible.size()+" نفر",15,true,TEXT);header.addView(number,new LinearLayout.LayoutParams(0,-2,1));
    CheckBox all=new CheckBox(this);boolean every=!visible.isEmpty();for(Integer idx:visible)if(!selected.contains(idx)){every=false;break;}all.setChecked(every);all.setText("انتخاب همه");all.setTextSize(12);
    all.setOnCheckedChangeListener((b,on)->{for(Integer i:visible){if(on)selected.add(i);else selected.remove(i);}showRecipientPicker(rec,j);});header.addView(all);add(picker,header);
    View line=new View(this);line.setBackgroundColor(Color.rgb(233,238,238));picker.addView(line,new LinearLayout.LayoutParams(-1,dp(1)));
    for(Integer index:visible){JSONObject r=rec.optJSONObject(index);if(r==null)continue;final int idx=index;
      LinearLayout item=row();item.setPadding(dp(5),dp(11),dp(5),dp(11));
      CheckBox cb=new CheckBox(this);cb.setChecked(selected.contains(idx));item.addView(cb);
      LinearLayout details=column();details.addView(label(r.optString("name","بدون نام"),14,true,TEXT));
      details.addView(label(r.optString("phone","")+"   •   "+r.optString("date",""),12,false,MUTED));
      JSONObject st=statuses.optJSONObject(makeKey(j,r));boolean old=st!=null&&"ارسال شد".equals(st.optString("status"));
      if(old){details.addView(label("قبلاً ارسال شده",11,false,MUTED));item.setAlpha(0.52f);}
      item.addView(details,new LinearLayout.LayoutParams(0,-2,1));
      cb.setOnCheckedChangeListener((b,on)->{if(on)selected.add(idx);else selected.remove(idx);});item.setOnClickListener(v->cb.setChecked(!cb.isChecked()));add(picker,item);
    }
    if(visible.isEmpty())add(picker,label("گیرنده‌ای با این تاریخ یا جستجو پیدا نشد.",13,false,MUTED));
    gap(picker,8);LinearLayout buttons=row();Button save=button("▣  ذخیره مخاطبین",()->saveContacts(),false);buttons.addView(save,new LinearLayout.LayoutParams(0,dp(56),1));
    Button sms=button("✎  نوشتن پیامک",()->composeSms(),true);LinearLayout.LayoutParams smsLp=new LinearLayout.LayoutParams(0,dp(56),1);smsLp.setMargins(dp(8),0,0,0);buttons.addView(sms,smsLp);add(picker,buttons);
    add(picker,button("⇩  خروجی فایل مخاطبین VCF",()->exportVcf(),false));
  }
  JSONObject status(){try{return new JSONObject(SyncCore.prefs(this).getString("statuses","{}"));}catch(Exception e){return new JSONObject();}}
  String makeKey(JSONObject j,JSONObject r){return j.optString("id")+"_"+r.optString("phone");}
  void confirmSms(){if(currentJob<0)return;JSONObject j=job(currentJob);if(j==null)return;
    String text=messageField==null?"":messageField.getText().toString().trim();
    int allowed=0;JSONArray filtered=j.optJSONArray("recipients");if(filtered!=null)for(Integer i:selected){JSONObject r=filtered.optJSONObject(i);if(r!=null&&("همه تاریخ‌ها".equals(chosenDate)||chosenDate.equals(r.optString("date"))))allowed++;}
    if(text.isEmpty()||allowed==0){toast("متن پیام و گیرنده‌های تاریخ انتخابی را مشخص کن");return;}
    SyncCore.prefs(this).edit().putString("last_message",text).apply();
    final int filteredCount=allowed;new AlertDialog.Builder(this).setTitle("تأیید ارسال واقعی").setMessage("برای "+filteredCount+" گیرنده تاریخ انتخابی پیامک از سیم‌کارت گوشی ارسال شود؟ هزینه اپراتور اعمال می‌شود.")
      .setPositiveButton("ارسال", (d,w)->{if(checkSelfPermission(Manifest.permission.SEND_SMS)!=PackageManager.PERMISSION_GRANTED)
        requestPermissions(new String[]{Manifest.permission.SEND_SMS},REQ_SMS);else sendSms();})
      .setNegativeButton("انصراف",null).show();
  }
  void sendSms(){JSONObject j=job(currentJob);if(j==null)return;JSONArray rec=j.optJSONArray("recipients");if(rec==null)return;
    String text=SyncCore.prefs(this).getString("last_message","");ArrayList<Integer> target=new ArrayList<>(selected);
    java.util.Collections.sort(target);SmsManager manager=SmsManager.getDefault();
    JSONObject statuses=status();int scheduled=0;
    for(Integer n:target){JSONObject r=rec.optJSONObject(n);if(r==null)continue;if(!"همه تاریخ‌ها".equals(chosenDate)&&!chosenDate.equals(r.optString("date")))continue;String phone=r.optString("phone","");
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
  void report(){init("گزارش ارسال پیامک‌ها");JSONObject all=status();int ok=0,fail=0,pending=0;
    for(java.util.Iterator<String> it=all.keys();it.hasNext();){JSONObject x=all.optJSONObject(it.next());if(x==null)continue;String v=x.optString("status");if("ارسال شد".equals(v))ok++;else if("ناموفق".equals(v))fail++;else pending++;}
    add(body,label("▥  گزارش ارسال",20,true,DARK));gap(body,10);
    LinearLayout summary=row();addTile(summary,"✓",String.valueOf(ok),"ارسال شده");addTile(summary,"◷",String.valueOf(pending),"در حال ارسال");addTile(summary,"×",String.valueOf(fail),"ناموفق");add(body,summary);gap(body,13);
    add(body,label("جزئیات آخرین ارسال‌ها",16,true,DARK));gap(body,9);
    for(java.util.Iterator<String> it=all.keys();it.hasNext();){JSONObject x=all.optJSONObject(it.next());if(x==null)continue;LinearLayout c=card(body);
      add(c,label(x.optString("name")+"   •   "+x.optString("phone"),14,true,TEXT));
      add(c,label(x.optString("status")+(x.optBoolean("delivered")?"   •   تأیید تحویل به شبکه":""),12,false,MUTED));}
    LinearLayout note=card(body);add(note,label("تأیید ارسال از گوشی به معنی تحویل قطعی پیامک به مخاطب نیست.",12,false,MUTED));
  }
  void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
  void dialog(String t,String m){new AlertDialog.Builder(this).setTitle(t).setMessage(m).setPositiveButton("باشه",null).show();}
  @Override public void onRequestPermissionsResult(int req,String[] permissions,int[] result){super.onRequestPermissionsResult(req,permissions,result);
    if(result.length==0||result[0]!=PackageManager.PERMISSION_GRANTED){toast("مجوز لازم تأیید نشد");return;}
    if(req==REQ_SMS)sendSms();else if(req==REQ_CONTACTS)saveContacts();
  }

  void addTile(LinearLayout host,String sign,String number,String text){
    LinearLayout tile=column();tile.setGravity(Gravity.CENTER);tile.setBackground(bg(Color.WHITE,18));tile.setElevation(dp(2));tile.setPadding(dp(5),dp(12),dp(5),dp(12));
    TextView ico=label(sign,23,true,GREEN);ico.setGravity(Gravity.CENTER);add(tile,ico);
    TextView value=label(number,19,true,DARK);value.setGravity(Gravity.CENTER);add(tile,value);
    TextView small=label(text,11,false,TEXT);small.setGravity(Gravity.CENTER);add(tile,small);
    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(104),1);lp.setMargins(dp(3),0,dp(3),0);host.addView(tile,lp);
  }
  void composeSms(){
    if(currentJob<0)return;JSONObject j=job(currentJob);if(j==null)return;showingSms=true;
    int count=0;JSONArray rec=j.optJSONArray("recipients");if(rec!=null)for(Integer i:selected){
      JSONObject r=rec.optJSONObject(i);if(r!=null&&("همه تاریخ‌ها".equals(chosenDate)||chosenDate.equals(r.optString("date"))))count++;
    }
    final int total=count;init("ارسال پیامک");
    LinearLayout entry=card(body);add(entry,label("▤  متن پیامک",17,true,DARK));gap(entry,8);
    messageField=new EditText(this);messageField.setTextSize(15);messageField.setMinLines(6);messageField.setGravity(Gravity.TOP|Gravity.RIGHT);
    messageField.setPadding(dp(13),dp(13),dp(13),dp(13));messageField.setBackground(bg(Color.rgb(250,252,252),14));
    messageField.setHint("متن پیامک را اینجا بنویسید...");messageField.setText(SyncCore.prefs(this).getString("last_message",""));add(entry,messageField);
    LinearLayout recipients=card(body);add(recipients,label("♧  گیرندگان انتخاب‌شده: "+total+" نفر",16,true,DARK));
    add(recipients,label("پیامک‌ها از سیم‌کارت همین گوشی ارسال می‌شوند.",12,false,MUTED));
    add(recipients,button("➤  تأیید و ارسال پیامک",()->confirmSms(),true));
    LinearLayout report=card(body);add(report,label("▥  گزارش ارسال",17,true,DARK));
    add(report,label("پس از ارسال، وضعیت موفق، ناموفق و در حال ارسال در صفحه گزارش ثبت می‌شود.",12,false,MUTED));
    add(report,button("مشاهده گزارش",()->report(),false));
    add(report,button("▣  خروجی مخاطبین VCF",()->exportVcf(),false));
  }

}