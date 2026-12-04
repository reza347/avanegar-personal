package ir.tipax.receiverbridge;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.app.Activity;
import android.content.SharedPreferences;
import org.json.JSONObject;
public class SmsStatusReceiver extends BroadcastReceiver {
  @Override public void onReceive(Context c, Intent in) {
    String key=in.getStringExtra("key"); if(key==null)return;
    SharedPreferences p=SyncCore.prefs(c);
    try {
      JSONObject statuses=new JSONObject(p.getString("statuses","{}"));
      JSONObject data=statuses.optJSONObject(key);if(data==null)data=new JSONObject();
      String action=in.getAction();
      if("TIPAX_SENT".equals(action)) {
        if(getResultCode()!=Activity.RESULT_OK)data.put("status","ناموفق");
        else if(!"ناموفق".equals(data.optString("status"))) {
          int completed=data.optInt("parts_done",0)+1;data.put("parts_done",completed);
          if(completed>=data.optInt("parts",1))data.put("status","ارسال شد");
        }
      } else if("TIPAX_DELIVERED".equals(action) && getResultCode()==Activity.RESULT_OK) data.put("delivered",true);
      data.put("updated_at",System.currentTimeMillis());statuses.put(key,data);
      p.edit().putString("statuses",statuses.toString()).apply();
    }catch(Exception ignored){}
  }
}