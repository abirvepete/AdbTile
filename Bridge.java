package cn.abirve.adbtile;

import android.app.BroadcastOptions;
import android.content.*;
import android.provider.Settings;

final class Bridge {
    static final String ACTION="cn.abirve.adbtile.TLS_CONTROL";
    static final String KEY="adb_wifi_enabled";
    static boolean enabled(Context c) {return Settings.Global.getInt(c.getContentResolver(),KEY,0)==1;}
    static boolean tls(Context c) {return c.getSharedPreferences("tile",0).getBoolean("tls",true);}
    static boolean remember(Context c) {
        return c.getSharedPreferences("tile",0).getBoolean("remember_local",false);
    }
    interface Reply { void result(int code,String message); }
    static void request(Context c,String op,Reply reply) {
        Intent i=new Intent(ACTION).setPackage("android").putExtra("op",op)
                .putExtra("localConsent","on".equals(op) && remember(c));
        c.sendOrderedBroadcast(i,null,BroadcastOptions.makeBasic().setShareIdentityEnabled(true).toBundle(),
            new BroadcastReceiver(){ public void onReceive(Context context,Intent i){
                reply.result(getResultCode(),getResultData());
            }},null,0,"未连接系统框架，请在 LSPosed 启用模块并重启",null);
    }
}
