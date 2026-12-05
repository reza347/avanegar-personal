package ir.tipax.receiverbridge;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.ContentProviderOperation;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.content.res.ColorStateList;
import android.text.TextUtils;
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
  private Typeface fontRegular, fontBold;
  final Handler handler=new Handler(Looper.getMainLooper());
  LinearLayout root,body; ScrollView scroll; int currentJob=-1; EditText messageField; LinearLayout picker; String chosenDate="همه تاریخ‌ها",searchTerm=""; boolean showingSms=false;
  final HashSet<Integer> selected=new HashSet<>();
  final int REQ_SMS=41,REQ_CONTACTS=42,REQ_VCF=43;
  @Override public void onCreate(Bundle b){super.onCreate(b);getWindow().setStatusBarColor(DARK);getWindow().setNavigationBarColor(Color.BLACK);
    getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
    loadFonts(); SyncCore.secret(this); SyncCore.schedule(this); showHome(); sync(false);
  }
  int dp(float v){return (int)(getResources().getDisplayMetrics().density*v+0.5f);}
  GradientDrawable bg(int color,int radius){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));return g;}

  TextView label(String t,int sp,boolean bold,int color){
    TextView v=new TextView(this);
    v.setText(t);v.setTextColor(color);v.setTextSize(sp);
    v.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
    v.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
    v.setIncludeFontPadding(false);v.setLineSpacing(dp(3),1f);
    v.setTypeface(bold?fontBold:fontRegular);
    return v;
  }
  LinearLayout column(){LinearLayout c=new LinearLayout(this);c.setOrientation(LinearLayout.VERTICAL);c.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);return c;}
  LinearLayout row(){LinearLayout r=new LinearLayout(this);r.setOrientation(LinearLayout.HORIZONTAL);r.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);r.setGravity(Gravity.CENTER_VERTICAL);return r;}
  void pad(View v,int n){v.setPadding(dp(n),dp(n),dp(n),dp(n));}
  void add(LinearLayout target,View v){target.addView(v,new LinearLayout.LayoutParams(-1,-2));}
  void gap(LinearLayout target,int n){View v=new View(this);target.addView(v,new LinearLayout.LayoutParams(1,dp(n)));}

  LinearLayout card(LinearLayout target){
    LinearLayout c=column();c.setPadding(dp(18),dp(18),dp(18),dp(18));
    c.setElevation(dp(2));c.setBackground(bg(Color.WHITE,20));
    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
    lp.setMargins(dp(4),dp(2),dp(4),dp(16));
    target.addView(c,lp);return c;
  }

  Button button(String s,Runnable action,boolean filled){
    Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextSize(13);
    b.setTypeface(fontBold);b.setMinHeight(dp(50));b.setMinimumHeight(0);
    b.setPadding(dp(10),dp(9),dp(10),dp(9));b.setTextColor(filled?Color.WHITE:DARK);
    b.setBackground(bg(filled?GREEN:PALE,14));
    b.setElevation(0);b.setStateListAnimator(null);
    b.setOnClickListener(v->action.run());return b;
  }

  void init(String title){
    root=column();root.setBackgroundColor(PAPER);setContentView(root);
    LinearLayout head=column();head.setPadding(dp(22),dp(26),dp(22),dp(25));
    GradientDrawable gradient=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{DARK,GREEN});
    float rd=dp(22);gradient.setCornerRadii(new float[]{0,0,0,0,rd,rd,rd,rd});
    head.setBackground(gradient);
    LinearLayout headline=row();headline.setGravity(Gravity.CENTER_VERTICAL);
    headline.addView(icon("package",Color.WHITE,29),new LinearLayout.LayoutParams(dp(32),dp(32)));
    TextView name=label("تیپاکس | مدیریت پیامک",20,true,Color.WHITE);
    name.setSingleLine(true);name.setEllipsize(TextUtils.TruncateAt.END);
    LinearLayout.LayoutParams np=new LinearLayout.LayoutParams(0,-2,1);np.setMargins(dp(8),0,0,0);headline.addView(name,np);add(head,headline);
    gap(head,8);add(head,label(title,13,false,Color.rgb(224,248,241)));add(root,head);
    scroll=new ScrollView(this);scroll.setFillViewport(false);scroll.setClipToPadding(false);
    body=column();body.setClipChildren(false);body.setClipToPadding(false);
    body.setPadding(dp(14),dp(18),dp(14),dp(15));
    scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
    LinearLayout nav=row();nav.setClipChildren(false);
    nav.setPadding(dp(5),dp(7),dp(5),dp(7));nav.setBackground(bg(Color.WHITE,22));nav.setElevation(dp(5));
    navItem(nav,"خانه","home",title.contains("کارهای")||title.contains("داشبورد"),()->showHome());
    navItem(nav,"مخاطبین","users",title.equals("گیرندگان"),()->{if(currentJob>=0)showJob(currentJob);else showHome();});
    navItem(nav,"گزارش","chart",title.contains("گزارش"),()->report());
    navItem(nav,"تنظیمات","settings",title.contains("تنظیمات"),()->settings());
    LinearLayout.LayoutParams navLp=new LinearLayout.LayoutParams(-1,-2);
    navLp.setMargins(dp(10),dp(3),dp(10),dp(8));root.addView(nav,navLp);
  }
  JSONArray jobs(){try{return new JSONArray(SyncCore.prefs(this).getString("jobs","[]"));}catch(Exception e){return new JSONArray();}}
  JSONObject job(int ix){return jobs().optJSONObject(ix);}

  void showHome(){
    currentJob=-1;showingSms=false;init("داشبورد و لیست کارهای دریافتی");
    String id=SyncCore.prefs(this).getString("device_id","");
    LinearLayout connection=card(body);headerLine(connection,"device",id.isEmpty()?"در انتظار اتصال به افزونه":"شناسه دستگاه: "+id,17);
    gap(connection,10);
    add(connection,label(id.isEmpty()?
      "بعد از فعال‌سازی سرویس واسط، شناسه اختصاصی این گوشی اینجا نمایش داده می‌شود.":
      "برای ارسال لیست، شناسه این گوشی را در افزونه تیپاکس وارد کنید.",13,false,MUTED));
    gap(connection,16);
    add(connection,button("دریافت و بررسی لیست‌های جدید",()->sync(true),true));
    JSONArray all=jobs();int count=0;
    for(int i=0;i<all.length();i++){JSONObject j=all.optJSONObject(i);if(j!=null&&j.optJSONArray("recipients")!=null)count+=j.optJSONArray("recipients").length();}
    JSONObject states=status();int successful=0;
    for(java.util.Iterator<String> it=states.keys();it.hasNext();){JSONObject x=states.optJSONObject(it.next());if(x!=null&&"ارسال شد".equals(x.optString("status")))successful++;}
    LinearLayout stats=row();stats.setClipChildren(false);stats.setClipToPadding(false);
    stats.setPadding(dp(0),dp(3),dp(0),dp(6));
    LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,-2);sp.setMargins(dp(0),0,dp(0),dp(20));body.addView(stats,sp);
    addTile(stats,"users",String.valueOf(count),"گیرنده");
    addTile(stats,"package",String.valueOf(all.length()),"لیست جدید");
    addTile(stats,"chart",String.valueOf(successful),"گزارش ارسال");
    LinearLayout heading=row();TextView h=label("لیست کارها",19,true,DARK);
    heading.addView(icon("list",GREEN,22),new LinearLayout.LayoutParams(dp(24),dp(24)));
    LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(0,-2,1);hp.setMargins(dp(8),0,0,0);heading.addView(h,hp);
    heading.addView(label(all.length()+" لیست",12,false,MUTED));add(body,heading);gap(body,14);
    if(all.length()==0){
      LinearLayout empty=card(body);headerLine(empty,"clipboard","هنوز لیستی دریافت نشده است",15);
      gap(empty,9);add(empty,label("پس از اتصال سرویس، لیست‌های ارسالی افزونه در این قسمت نمایش داده می‌شوند.",13,false,MUTED));
    }
    for(int i=all.length()-1;i>=0;i--){
      final int ix=i;JSONObject j=all.optJSONObject(i);if(j==null)continue;LinearLayout item=card(body);
      headerLine(item,"package",j.optString("title","ارسالی تیپاکس"),15);
      gap(item,8);int n=j.optJSONArray("recipients")==null?0:j.optJSONArray("recipients").length();
      add(item,label(n+" گیرنده    •    "+j.optString("created_at",""),12,false,MUTED));
      gap(item,13);add(item,button("مشاهده گیرندگان",()->showJob(ix),false));
    }
  }
  void sync(boolean showInfo){new Thread(()->{try{JSONObject res=SyncCore.sync(this);runOnUiThread(()->{
      if(showInfo)toast(res.optInt("new_jobs")+" لیست جدید دریافت شد");if(currentJob==-1)showHome();
      JSONArray p=res.optJSONArray("pairs");if(p!=null && p.length()>0)showPairRequests(p);
    });}catch(Exception e){if(showInfo)runOnUiThread(()->dialog("خطا در اتصال",SyncCore.humanError(e)));}
    }).start();}
  void showPairRequests(JSONArray arr){JSONObject one=arr.optJSONObject(0);if(one==null)return;
    String pairId=one.optString("id");String label=one.optString("label","افزونه جدید");
    new AlertDialog.Builder(this).setTitle("درخواست اتصال افزونه").setMessage("آیا اتصال «"+label+"» به این گوشی را تأیید می‌کنی؟")
      .setPositiveButton("تأیید", (d,w)->approve(pairId,true)).setNegativeButton("رد", (d,w)->approve(pairId,false)).show();}
  void approve(String id,boolean value){new Thread(()->{try{SyncCore.approve(this,id,value);runOnUiThread(()->toast(value?"اتصال تأیید شد":"اتصال رد شد"));}
    catch(Exception e){runOnUiThread(()->dialog("خطا",SyncCore.humanError(e)));}}).start();}
  void settings(){init("تنظیمات اتصال");LinearLayout c=card(body);
    add(c,label("شناسه اختصاصی دستگاه",17,true,DARK));
    String id=SyncCore.prefs(this).getString("device_id","در انتظار ثبت");
    add(c,label(id,28,true,GREEN));
    add(c,button("کپی شناسه",()->{android.content.ClipboardManager cm=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
      cm.setPrimaryClip(android.content.ClipData.newPlainText("شناسه",id));toast("شناسه کپی شد");},false));
    gap(c,18);add(c,label("آدرس سرویس امن دریافت اطلاعات",14,true,DARK));
    EditText endpoint=new EditText(this);endpoint.setText(SyncCore.base(this));endpoint.setTextSize(13);endpoint.setInputType(17);endpoint.setTypeface(fontRegular);add(c,endpoint);
    add(c,button("ذخیره و اتصال",()->{String val=endpoint.getText().toString().trim();
      if(!val.startsWith("https://")) {toast("آدرس باید HTTPS باشد");return;}
      SyncCore.prefs(this).edit().putString("endpoint",val).apply();sync(true);toast("آدرس ذخیره شد");},true));
    add(c,label("شناسه ۸ رقمی به‌صورت خودکار از سرور دریافت می‌شود؛ نیازی به ورود توکن نیست. اولین اتصال هر افزونه باید روی گوشی تأیید شود.",12,false,Color.DKGRAY));
    add(c,button("بررسی درخواست‌های اتصال",()->sync(true),false));
  }

  void showJob(int ix){
    JSONObject j=job(ix);if(j==null){showHome();return;}
    currentJob=ix;showingSms=false;chosenDate="همه تاریخ‌ها";searchTerm="";selected.clear();init("گیرندگان");
    JSONArray rec=j.optJSONArray("recipients");if(rec==null)rec=new JSONArray();final JSONArray list=rec;
    JSONObject statuses=status();
    for(int i=0;i<list.length();i++){JSONObject r=list.optJSONObject(i);if(r==null)continue;
      JSONObject st=statuses.optJSONObject(makeKey(j,r));
      if(st==null||!"ارسال شد".equals(st.optString("status")))selected.add(i);
    }
    LinearLayout top=card(body);headerLine(top,"package",j.optString("title","لیست گیرندگان تیپاکس"),17);
    gap(top,9);add(top,label(rec.length()+" گیرنده   •   "+j.optString("created_at",""),13,false,MUTED));
    LinearLayout controls=card(body);
    headerLine(controls,"calendar","انتخاب تاریخ",14);gap(controls,9);
    java.util.TreeSet<String> dates=new java.util.TreeSet<>();
    for(int i=0;i<rec.length();i++){JSONObject x=rec.optJSONObject(i);if(x!=null&&!x.optString("date","").isEmpty())dates.add(x.optString("date"));}
    java.util.ArrayList<String> options=new java.util.ArrayList<>();options.add("همه تاریخ‌ها");options.addAll(dates);
    Spinner spinner=new Spinner(this);spinner.setBackground(bgStroke(Color.WHITE,12,Color.rgb(217,227,225)));
    spinner.setPadding(dp(12),dp(6),dp(12),dp(6));
    ArrayAdapter<String> adapter=new ArrayAdapter<String>(this,android.R.layout.simple_spinner_item,options){
      @Override public View getView(int position,View convertView,ViewGroup parent){
        TextView tv=(TextView)super.getView(position,convertView,parent);tv.setTypeface(fontRegular);tv.setTextSize(14);tv.setTextColor(TEXT);return tv;
      }
      @Override public View getDropDownView(int position,View convertView,ViewGroup parent){
        TextView tv=(TextView)super.getDropDownView(position,convertView,parent);tv.setTypeface(fontRegular);tv.setTextSize(14);return tv;
      }
    };
    adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);spinner.setAdapter(adapter);
    controls.addView(spinner,new LinearLayout.LayoutParams(-1,dp(52)));
    spinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
      public void onNothingSelected(android.widget.AdapterView<?> p){}
      public void onItemSelected(android.widget.AdapterView<?> p,View v,int pos,long id){
        chosenDate=options.get(pos);showRecipientPicker(list,j);
      }
    });
    gap(controls,14);EditText search=new EditText(this);search.setSingleLine(true);search.setTextSize(14);
    search.setTypeface(fontRegular);search.setHint("جستجو در نام یا شماره موبایل...");
    search.setBackground(bg(Color.rgb(244,247,247),13));search.setPadding(dp(14),dp(12),dp(14),dp(12));
    controls.addView(search,new LinearLayout.LayoutParams(-1,dp(53)));
    search.addTextChangedListener(new android.text.TextWatcher(){
      public void beforeTextChanged(CharSequence s,int st,int c,int a){}
      public void onTextChanged(CharSequence s,int st,int before,int count){searchTerm=s.toString().trim();showRecipientPicker(list,j);}
      public void afterTextChanged(android.text.Editable e){}
    });
    showRecipientPicker(list,j);
  }

  void showRecipientPicker(JSONArray rec,JSONObject j){
    if(picker!=null&&picker.getParent()!=null)((ViewGroup)picker.getParent()).removeView(picker);
    picker=card(body);JSONObject statuses=status();java.util.ArrayList<Integer> visible=new java.util.ArrayList<>();
    for(int i=0;i<rec.length();i++){
      JSONObject r=rec.optJSONObject(i);if(r==null)continue;
      if(!"همه تاریخ‌ها".equals(chosenDate)&&!chosenDate.equals(r.optString("date")))continue;
      if(!searchTerm.isEmpty()&&!(r.optString("name")+" "+r.optString("phone")).contains(searchTerm))continue;
      visible.add(i);
    }
    LinearLayout header=row();TextView number=label("گیرندگان • "+visible.size()+" نفر",15,true,DARK);
    header.addView(number,new LinearLayout.LayoutParams(0,-2,1));
    CheckBox all=new CheckBox(this);all.setButtonTintList(ColorStateList.valueOf(GREEN));
    all.setText("انتخاب همه");all.setTypeface(fontRegular);all.setTextSize(12);
    boolean every=!visible.isEmpty();for(Integer idx:visible)if(!selected.contains(idx)){every=false;break;}all.setChecked(every);
    all.setOnCheckedChangeListener((b,on)->{
      for(Integer idx:visible){if(on)selected.add(idx);else selected.remove(idx);}showRecipientPicker(rec,j);
    });
    header.addView(all);add(picker,header);
    gap(picker,5);divider(picker);
    for(Integer index:visible){
      JSONObject r=rec.optJSONObject(index);if(r==null)continue;final int idx=index;
      LinearLayout item=row();item.setGravity(Gravity.CENTER_VERTICAL);item.setPadding(dp(1),dp(13),dp(1),dp(13));
      CheckBox cb=new CheckBox(this);cb.setButtonTintList(ColorStateList.valueOf(GREEN));cb.setChecked(selected.contains(idx));
      item.addView(cb,new LinearLayout.LayoutParams(dp(44),dp(48)));
      LinearLayout details=column();add(details,label(r.optString("name","بدون نام"),14,true,TEXT));gap(details,5);
      add(details,label(r.optString("phone","")+"   •   "+r.optString("date",""),12,false,MUTED));
      JSONObject st=statuses.optJSONObject(makeKey(j,r));
      boolean old=st!=null&&"ارسال شد".equals(st.optString("status"));
      if(old){gap(details,3);add(details,label("قبلاً پیامک ارسال شده",11,false,MUTED));item.setAlpha(0.55f);}
      item.addView(details,new LinearLayout.LayoutParams(0,-2,1));
      cb.setOnCheckedChangeListener((b,on)->{if(on)selected.add(idx);else selected.remove(idx);});
      item.setOnClickListener(v->cb.setChecked(!cb.isChecked()));add(picker,item);divider(picker);
    }
    if(visible.isEmpty())add(picker,label("گیرنده‌ای با این تاریخ یا جستجو پیدا نشد.",13,false,MUTED));
    gap(picker,16);
    LinearLayout actions=row();actions.setGravity(Gravity.CENTER_VERTICAL);
    Button save=button("ذخیره مخاطبین",()->saveContacts(),false);
    actions.addView(save,new LinearLayout.LayoutParams(0,dp(54),1));
    Button sms=button("نوشتن پیامک",()->composeSms(),true);
    LinearLayout.LayoutParams smsLp=new LinearLayout.LayoutParams(0,dp(54),1);smsLp.setMargins(dp(9),0,0,0);actions.addView(sms,smsLp);
    add(picker,actions);gap(picker,7);
    add(picker,button("ساخت فایل مخاطبین VCF",()->exportVcf(),false));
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
      }catch(Exception e){try{statuses.put(key,new JSONObject().put("phone",phone).put("name",r.optString("name")).put("status","ناموفق").put("error",SyncCore.humanError(e)));}catch(Exception ignored){}}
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

  void report(){
    init("گزارش پیامک‌های ارسالی");JSONObject all=status();int ok=0,fail=0,pending=0;
    for(java.util.Iterator<String> it=all.keys();it.hasNext();){
      JSONObject x=all.optJSONObject(it.next());if(x==null)continue;String v=x.optString("status");
      if("ارسال شد".equals(v))ok++;else if("ناموفق".equals(v))fail++;else pending++;
    }
    LinearLayout h=row();h.addView(icon("chart",GREEN,25),new LinearLayout.LayoutParams(dp(29),dp(29)));
    TextView tt=label("گزارش ارسال",19,true,DARK);LinearLayout.LayoutParams hlp=new LinearLayout.LayoutParams(-2,-2);hlp.setMargins(dp(9),0,0,0);h.addView(tt,hlp);
    add(body,h);gap(body,13);
    LinearLayout summary=row();summary.setClipChildren(false);
    addTile(summary,"check",String.valueOf(ok),"ارسال شده");
    addTile(summary,"clock",String.valueOf(pending),"در انتظار");
    addTile(summary,"close",String.valueOf(fail),"ناموفق");
    add(body,summary);gap(body,20);
    add(body,label("جزئیات پیامک‌ها",16,true,DARK));gap(body,11);
    for(java.util.Iterator<String> it=all.keys();it.hasNext();){
      JSONObject x=all.optJSONObject(it.next());if(x==null)continue;LinearLayout c=card(body);
      add(c,label(x.optString("name")+"    •    "+x.optString("phone"),14,true,TEXT));gap(c,7);
      add(c,label(x.optString("status")+(x.optBoolean("delivered")?" • تأیید تحویل به شبکه":""),12,false,MUTED));
    }
    LinearLayout note=card(body);add(note,label("تأیید ارسال از گوشی به معنی تحویل قطعی پیامک به مخاطب نیست.",12,false,MUTED));
  }
  void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
  void dialog(String t,String m){String message=SyncCore.humanError(new Exception(m));new AlertDialog.Builder(this).setTitle(t).setMessage(message).setPositiveButton("باشه",null).show();}
  @Override public void onRequestPermissionsResult(int req,String[] permissions,int[] result){super.onRequestPermissionsResult(req,permissions,result);
    if(result.length==0||result[0]!=PackageManager.PERMISSION_GRANTED){toast("مجوز لازم تأیید نشد");return;}
    if(req==REQ_SMS)sendSms();else if(req==REQ_CONTACTS)saveContacts();
  }


  void addTile(LinearLayout host,String symbol,String number,String text){
    LinearLayout tile=column();tile.setGravity(Gravity.CENTER);tile.setBackground(bg(Color.WHITE,18));
    tile.setElevation(dp(2));tile.setPadding(dp(4),dp(14),dp(4),dp(13));
    LinearLayout.LayoutParams iconP=new LinearLayout.LayoutParams(dp(24),dp(24));iconP.gravity=Gravity.CENTER;
    tile.addView(icon(symbol,GREEN,24),iconP);
    gap(tile,9);TextView value=label(number,19,true,DARK);value.setGravity(Gravity.CENTER);add(tile,value);
    gap(tile,7);TextView subtitle=label(text,11,false,TEXT);subtitle.setGravity(Gravity.CENTER);subtitle.setMaxLines(1);subtitle.setEllipsize(TextUtils.TruncateAt.END);add(tile,subtitle);
    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(128),1);
    lp.setMargins(dp(5),dp(3),dp(5),dp(7));host.addView(tile,lp);
    if("گزارش ارسال".equals(text))tile.setOnClickListener(v->report());
  }

  void composeSms(){
    if(currentJob<0)return;JSONObject j=job(currentJob);if(j==null)return;showingSms=true;
    int count=0;JSONArray rec=j.optJSONArray("recipients");
    if(rec!=null)for(Integer i:selected){JSONObject r=rec.optJSONObject(i);if(r!=null&&("همه تاریخ‌ها".equals(chosenDate)||chosenDate.equals(r.optString("date"))))count++;}
    final int total=count;init("ارسال پیامک");
    LinearLayout entry=card(body);headerLine(entry,"message","متن پیامک",16);gap(entry,12);
    messageField=new EditText(this);messageField.setTextSize(15);messageField.setTypeface(fontRegular);
    messageField.setMinLines(6);messageField.setGravity(Gravity.TOP|Gravity.RIGHT);
    messageField.setPadding(dp(15),dp(16),dp(15),dp(16));
    messageField.setBackground(bgStroke(Color.rgb(251,252,252),14,Color.rgb(213,226,223)));
    messageField.setHint("متن پیامک را اینجا بنویسید...");
    messageField.setText(SyncCore.prefs(this).getString("last_message",""));add(entry,messageField);
    LinearLayout recipients=card(body);headerLine(recipients,"users","گیرندگان انتخاب‌شده: "+total+" نفر",15);
    gap(recipients,10);add(recipients,label("پیامک‌ها از سیم‌کارت همین گوشی ارسال می‌شوند.",12,false,MUTED));
    gap(recipients,12);add(recipients,button("تأیید و ارسال پیامک",()->confirmSms(),true));
    LinearLayout recCard=card(body);headerLine(recCard,"chart","گزارش ارسال",16);gap(recCard,11);
    add(recCard,label("پس از ارسال، وضعیت موفق، ناموفق و در حال ارسال در بخش گزارش نمایش داده می‌شود.",12,false,MUTED));
    gap(recCard,10);add(recCard,button("مشاهده گزارش",()->report(),false));
    gap(recCard,8);add(recCard,button("ساخت فایل مخاطبین VCF",()->exportVcf(),false));
  }


  void loadFonts(){
    try{
      fontRegular=Typeface.createFromAsset(getAssets(),"fonts/vazirmatn.ttf");
      fontBold=new Typeface.Builder(getAssets(),"fonts/vazirmatn.ttf").setFontVariationSettings("'wght' 700").build();
    }catch(Exception e){
      fontRegular=Typeface.create("sans-serif",Typeface.NORMAL);
      fontBold=Typeface.create("sans-serif",Typeface.BOLD);
    }
  }
  GradientDrawable bgStroke(int fill,int radius,int stroke){
    GradientDrawable d=bg(fill,radius);d.setStroke(dp(1),stroke);return d;
  }
  void divider(LinearLayout target){
    View v=new View(this);v.setBackgroundColor(Color.rgb(237,241,241));
    target.addView(v,new LinearLayout.LayoutParams(-1,dp(1)));
  }
  View icon(String kind,int color,int size){return new LineIcon(kind,color,size);}
  void headerLine(LinearLayout container,String glyph,String title,int size){
    LinearLayout line=row();line.setGravity(Gravity.CENTER_VERTICAL);
    line.addView(icon(glyph,GREEN,24),new LinearLayout.LayoutParams(dp(27),dp(27)));
    TextView text=label(title,size,true,DARK);text.setMaxLines(2);text.setEllipsize(TextUtils.TruncateAt.END);
    LinearLayout.LayoutParams textLp=new LinearLayout.LayoutParams(0,-2,1);textLp.setMargins(dp(11),0,0,0);
    line.addView(text,textLp);add(container,line);
  }
  void navItem(LinearLayout nav,String title,String kind,boolean active,Runnable onClick){
    LinearLayout tab=column();tab.setGravity(Gravity.CENTER);
    tab.setPadding(dp(3),dp(8),dp(3),dp(8));
    tab.setBackground(bg(active?GREEN:Color.TRANSPARENT,16));
    LinearLayout.LayoutParams iconLp=new LinearLayout.LayoutParams(dp(22),dp(22));iconLp.gravity=Gravity.CENTER;
    tab.addView(icon(kind,active?Color.WHITE:TEXT,22),iconLp);
    gap(tab,7);TextView t=label(title,12,active,active?Color.WHITE:TEXT);t.setGravity(Gravity.CENTER);
    t.setMaxLines(1);tab.addView(t,new LinearLayout.LayoutParams(-1,-2));
    tab.setOnClickListener(v->onClick.run());
    nav.addView(tab,new LinearLayout.LayoutParams(0,dp(69),1));
  }
  class LineIcon extends View{
    final String type;final int ink;
    LineIcon(String type,int ink,int size){super(MainActivity.this);this.type=type;this.ink=ink;setMinimumWidth(dp(size));setMinimumHeight(dp(size));}
    @Override protected void onDraw(Canvas raw){
      super.onDraw(raw);float scale=Math.min(getWidth(),getHeight())/24f;
      if(scale<=0)return;raw.save();raw.translate((getWidth()-scale*24)/2f,(getHeight()-scale*24)/2f);raw.scale(scale,scale);
      Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setColor(ink);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.85f);
      p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
      Path path=new Path();
      switch(type){
        case "home":
          path.moveTo(3,10);path.lineTo(12,3);path.lineTo(21,10);raw.drawPath(path,p);
          path.reset();path.moveTo(5,9);path.lineTo(5,21);path.lineTo(19,21);path.lineTo(19,9);raw.drawPath(path,p);
          raw.drawRoundRect(10,14,14,21,0.5f,0.5f,p);break;
        case "users":
          raw.drawCircle(9,7,3,p);raw.drawCircle(18,9,2,p);
          raw.drawArc(new RectF(2,12,16,24),186,168,false,p);
          raw.drawArc(new RectF(14,13,24,23),230,130,false,p);break;
        case "chart":
          raw.drawLine(4,20,20,20,p);raw.drawRoundRect(5,12,8,19,1,1,p);
          raw.drawRoundRect(11,7,14,19,1,1,p);raw.drawRoundRect(17,4,20,19,1,1,p);break;
        case "settings":
          raw.drawCircle(12,12,4,p);
          for(int i=0;i<8;i++){double a=i*Math.PI/4;float x=(float)Math.cos(a),y=(float)Math.sin(a);
            raw.drawLine(12+x*8,12+y*8,12+x*10,12+y*10,p);}break;
        case "package":
          path.moveTo(3,7);path.lineTo(12,3);path.lineTo(21,7);path.lineTo(21,18);
          path.lineTo(12,22);path.lineTo(3,18);path.close();raw.drawPath(path,p);
          raw.drawLine(3,7,12,11,p);raw.drawLine(21,7,12,11,p);raw.drawLine(12,11,12,22,p);
          raw.drawLine(8,5,17,9,p);break;
        case "clipboard":
        case "list":
          raw.drawRoundRect(5,4,19,22,2,2,p);raw.drawRoundRect(9,2,15,7,1,1,p);
          for(int y=11;y<=18;y+=4){raw.drawLine(9,y,16,y,p);}break;
        case "device":
          raw.drawRoundRect(6,2,18,22,2,2,p);raw.drawLine(10,18,14,18,p);break;
        case "calendar":
          raw.drawRoundRect(3,5,21,21,2,2,p);raw.drawLine(3,10,21,10,p);
          raw.drawLine(8,3,8,7,p);raw.drawLine(16,3,16,7,p);break;
        case "message":
          raw.drawRoundRect(3,3,21,17,2,2,p);
          path.moveTo(7,17);path.lineTo(7,21);path.lineTo(12,17);raw.drawPath(path,p);
          raw.drawLine(7,9,17,9,p);raw.drawLine(7,13,14,13,p);break;
        case "send":
          path.moveTo(3,11);path.lineTo(21,3);path.lineTo(16,21);path.lineTo(12,14);
          path.lineTo(3,11);path.moveTo(12,14);path.lineTo(21,3);raw.drawPath(path,p);break;
        case "check":
          raw.drawCircle(12,12,9,p);path.moveTo(7,12);path.lineTo(10.5f,15.5f);
          path.lineTo(17,8.5f);raw.drawPath(path,p);break;
        case "clock":
          raw.drawCircle(12,12,9,p);raw.drawLine(12,7,12,12,p);raw.drawLine(12,12,16,14,p);break;
        case "close":
          raw.drawCircle(12,12,9,p);raw.drawLine(9,9,15,15,p);raw.drawLine(15,9,9,15,p);break;
        default:raw.drawRoundRect(4,4,20,20,3,3,p);break;
      }
      raw.restore();
    }
  }

}