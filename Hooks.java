package cn.abirve.adbtile;

import android.app.KeyguardManager;
import android.app.AndroidAppHelper;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.wifi.WifiManager;
import android.os.UserManager;
import android.provider.Settings;
import java.net.*;
import java.util.*;
import de.robv.android.xposed.*;
import de.robv.android.xposed.callbacks.XC_LoadPackage;
import static de.robv.android.xposed.XposedHelpers.*;

public final class Hooks implements IXposedHookLoadPackage {
    private static final String APP="cn.abirve.adbtile";
    private static final String CERT=BuildSigner.SHA256;
    private static final HotspotRequest pending = new HotspotRequest();
    private static volatile Context system;
    private static volatile boolean hotspotSession;
    private static final String DEV="com.android.settings.development.";
    private static boolean hotspot(Context c) {
        try { return Boolean.TRUE.equals(callMethod(c.getSystemService(WifiManager.class),"isWifiApEnabled")); }
        catch(Throwable t){return false;}
    }
    private static String ip() {
        try {
            for(String name:new String[]{"wlan2","ap0","softap0"}) {
                NetworkInterface n=NetworkInterface.getByName(name);
                if(n==null || !n.isUp()) continue;
                for(InetAddress a:Collections.list(n.getInetAddresses()))
                    if(a instanceof Inet4Address && a.isSiteLocalAddress()) return a.getHostAddress();
            }
        } catch(Exception ignored){}
        return null;
    }
    @Override public void handleLoadPackage(XC_LoadPackage.LoadPackageParam p){
        try {
            if("android".equals(p.packageName) && "android".equals(p.processName)) framework(p.classLoader);
            if("com.android.settings".equals(p.packageName)) settings(p.classLoader);
        } catch(Throwable t){ XposedBridge.log(t); }
    }
    private void addHotspotPrompt(ClassLoader cl) {
        findAndHookMethod(DEV+"AdbWirelessDebuggingFragment",cl,"onResume",new XC_MethodHook(){
            protected void afterHookedMethod(MethodHookParam p){
                Object fragment=p.thisObject;
                android.app.Activity a=(android.app.Activity)callMethod(fragment,"getActivity");
                if(a==null || !Bridge.enabled(a) || !hotspot(a))return;
                a.getWindow().getDecorView().postDelayed(()->{
                    try{
                        if(a.isFinishing() || a.isDestroyed() || !a.hasWindowFocus()
                            || !Boolean.TRUE.equals(callMethod(fragment,"isResumed"))
                            || !Bridge.enabled(a) || !hotspot(a))return;
                        Object manager=getObjectField(fragment,"mAdbManager");
                        if((int)callMethod(manager,"getAdbWirelessPort")>0)return;
                        if(a.getSystemService(KeyguardManager.class).isDeviceLocked())return;
                        if(getAdditionalInstanceField(fragment,"asked")!=null)return;
                        setAdditionalInstanceField(fragment,"asked",true);
                        android.app.AlertDialog d=new android.app.AlertDialog.Builder(a)
                            .setTitle("允许在本机热点上无线调试？")
                            .setMessage("仅本次启用。已配对的电脑可以连接此手机，新电脑仍需使用系统配对码。请确认热点中的设备可信。")
                            .setNegativeButton("取消",null)
                            .setPositiveButton("仅本次允许",(dialog,which)->{
                                try{
                                    if(!a.isFinishing() && !a.isDestroyed() && hotspot(a) && Bridge.enabled(a)
                                        && !a.getSystemService(KeyguardManager.class).isDeviceLocked()
                                        && (int)callMethod(manager,"getAdbWirelessPort")<=0)
                                        callMethod(manager,"allowWirelessDebugging",false,HotspotRequest.BSSID,HotspotRequest.NAME);
                                }catch(Throwable t){XposedBridge.log(t);}
                            }).create();
                        d.setOnShowListener(x->d.getButton(-1).setFilterTouchesWhenObscured(true));
                        d.show();
                    }catch(Throwable t){XposedBridge.log(t);}
                },900);
            }
        });
    }

    private void settings(ClassLoader cl){
        addHotspotPrompt(cl);
        for(String fragment:new String[]{"AdbWirelessDebuggingPreferenceController","AdbWirelessDebuggingFragment"}){
            try {
                findAndHookMethod(DEV+fragment,cl,"isWifiConnected",Context.class,new XC_MethodHook(){
                    protected void afterHookedMethod(MethodHookParam p){
                        if(Boolean.FALSE.equals(p.getResult()) && hotspot((Context)p.args[0])) p.setResult(true);
                    }
                });
            } catch(Throwable t){XposedBridge.log(t);}
        }
        findAndHookMethod(DEV+"AdbIpAddressPreferenceController",cl,"getIpv4Address",new XC_MethodHook(){
            protected void afterHookedMethod(MethodHookParam p){
                Context c=AndroidAppHelper.currentApplication();
                if(c!=null && hotspot(c)){
                    String address=ip();
                    if(address!=null)p.setResult(address);
                }
            }
        });
    }
    private static boolean eligible(Context c) {
        return hotspot(c) && !c.getSystemService(KeyguardManager.class).isDeviceLocked()
            && (int)callStaticMethod(android.app.ActivityManager.class,"getCurrentUser")==0
            && Settings.Global.getInt(c.getContentResolver(),"development_settings_enabled",0)==1
            && !c.getSystemService(UserManager.class).hasUserRestriction(UserManager.DISALLOW_DEBUGGING_FEATURES);
    }
    private void framework(ClassLoader cl){
        Class<?> info=findClass("com.android.server.adb.AdbConnectionInfo",cl);
        findAndHookMethod("com.android.server.adb.AdbDebuggingManager$AdbDebuggingHandler",cl,
            "getCurrentWifiApInfo",new XC_MethodHook(){
                protected void afterHookedMethod(MethodHookParam p){
                    boolean localAp=!p.hasThrowable() && p.getResult()==null && system!=null && hotspot(system);
                    pending.observed(localAp);
                    if(!localAp) return;
                    // A local AP has no upstream BSSID. Keep the platform's normal trust and pairing flow.
                    Object local=newInstance(info,HotspotRequest.BSSID,HotspotRequest.NAME);
                    hotspotSession=true;
                    p.setResult(local);
                }
            });
        // Only answer the synthetic hotspot prompt for this click. Do not add a
        // network to Android's trust store or touch device pairing/key checks.
        try {
            findAndHookMethod("com.android.server.adb.AdbDebuggingManager",cl,
                "startConfirmationForNetwork",String.class,String.class,new XC_MethodHook(){
                    protected void beforeHookedMethod(MethodHookParam p){
                        Context c=system;
                        if(c==null || !pending.consume(android.os.SystemClock.elapsedRealtime(),
                            p.args[0],p.args[1],Bridge.enabled(c) && eligible(c)))return;
                        callMethod(p.thisObject,"allowWirelessDebugging",false,HotspotRequest.BSSID,HotspotRequest.NAME);
                        p.setResult(null);
                    }
                });
        }catch(Throwable t){XposedBridge.log(t);}
        findAndHookMethod("com.android.server.adb.AdbService",cl,"bootCompleted",new XC_MethodHook(){
            protected void afterHookedMethod(MethodHookParam p){
                if(system!=null)return;
                Context c=(Context)getObjectField(p.thisObject,"mContext");
                c.registerReceiver(new BroadcastReceiver(){
                    public void onReceive(Context c,Intent i){
                        int state=i.getIntExtra("wifi_state",-1);
                        if(state==10 || state==11 || state==14){
                            pending.reset();
                            if(!hotspotSession)return;
                            hotspotSession=false;
                            try { if(Bridge.enabled(c)) Settings.Global.putInt(c.getContentResolver(),Bridge.KEY,0); }
                            catch(Throwable t){XposedBridge.log(t);}
                        }
                    }
                },new IntentFilter("android.net.wifi.WIFI_AP_STATE_CHANGED"),Context.RECEIVER_NOT_EXPORTED);
                c.registerReceiver(new Control(p.thisObject),new IntentFilter(Bridge.ACTION),Context.RECEIVER_EXPORTED);
                system=c;
                XposedBridge.log("AdbTile: framework ready");
            }
        });
    }
    private static class Control extends BroadcastReceiver {
        final Object adb;
        Control(Object adb){this.adb=adb;}
        public void onReceive(Context c,Intent i){
            try {
                if(!isOrderedBroadcast() || !APP.equals(getSentFromPackage()))return;
                PackageManager pm=c.getPackageManager();
                if(getSentFromUid()!=pm.getPackageUid(APP,0))return;
                byte[] cert=new byte[32];
                for(int j=0;j<32;j++)cert[j]=(byte)Integer.parseInt(CERT.substring(j*2,j*2+2),16);
                if(!pm.hasSigningCertificate(APP,cert,PackageManager.CERT_INPUT_SHA256))return;
                String op=i.getStringExtra("op");
                if("status".equals(op)){
                    int port=(Integer)callMethod(adb,"getAdbWirelessPort");
                    String address=hotspot(c)?ip():null;
                    setResult(1,port>0 ? (address==null?"连接端口 "+port:address+":"+port) :
                        (Bridge.enabled(c)?"等待系统授权或连接":"系统框架已连接"),null);
                    return;
                }
                boolean on="on".equals(op);
                if(!on && !"off".equals(op))return;
                if(c.getSystemService(KeyguardManager.class).isDeviceLocked()
                    || (int)callStaticMethod(android.app.ActivityManager.class,"getCurrentUser")!=0){
                    setResult(-1,"请先解锁主用户",null);return;
                }
                if(on && (Settings.Global.getInt(c.getContentResolver(),"development_settings_enabled",0)!=1
                    || c.getSystemService(UserManager.class).hasUserRestriction(UserManager.DISALLOW_DEBUGGING_FEATURES))){
                    setResult(-1,"请检查开发者选项和调试权限",null);return;
                }
                pending.reset();
                boolean remembered=on && i.getBooleanExtra("localConsent",false) && eligible(c) && !Bridge.enabled(c);
                if(remembered)pending.begin(android.os.SystemClock.elapsedRealtime());
                if(!on)hotspotSession=false;
                boolean ok=Settings.Global.putInt(c.getContentResolver(),Bridge.KEY,on?1:0);
                if(!ok)pending.reset();
                setResult(ok?1:-1,ok?(on?(remembered?"正在开启热点无线调试":"已请求开启，请按系统提示授权"):"已请求关闭"):"系统拒绝切换",null);
            } catch(Throwable t){XposedBridge.log(t);if(isOrderedBroadcast())setResult(-1,"请检查模块日志",null);}
        }
    }
}
