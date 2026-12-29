package cn.abirve.adbtile;

import android.service.quicksettings.*;
import android.content.*;
import android.os.*;
import android.widget.Toast;
import java.net.*;
import java.util.concurrent.*;

public class AdbTile extends TileService {
    static final ExecutorService worker=Executors.newSingleThreadExecutor();
    private static volatile boolean busy;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private boolean visible;
    private final Runnable poll=new Runnable(){
        public void run(){
            if(!visible)return;
            refresh();
            if(Bridge.tls(AdbTile.this))ui.postDelayed(this,3000);
        }
    };
    static boolean listening() {
        try(Socket s=new Socket()){
            s.connect(new InetSocketAddress("127.0.0.1",5555),400);
            return true;
        } catch(Exception e){return false;}
    }
    private void display(boolean on,String sub){
        Tile t=getQsTile();
        if(t==null)return;
        t.setLabel("无线 ADB");
        t.setSubtitle(busy?"切换中…":sub);
        t.setState(on?Tile.STATE_ACTIVE:Tile.STATE_INACTIVE);
        t.updateTile();
    }
    private void refresh(){
        if(Bridge.tls(this)){
            if(!Bridge.enabled(this))display(false,"系统配对");
            Bridge.request(this,"status",(code,msg)->{
                if(Bridge.tls(this))display(code==1 && Bridge.enabled(this) && !msg.startsWith("等待"),code==1?msg:"模块未连接");
            });
        } else worker.execute(()->{
            boolean on=listening();
            ui.post(()->{if(!Bridge.tls(this))display(on,"TCP · 5555");});
        });
    }
    @Override public void onStartListening(){visible=true;ui.removeCallbacks(poll);poll.run();}
    @Override public void onStopListening(){visible=false;ui.removeCallbacks(poll);}
    @Override public void onClick(){if(isLocked())unlockAndRun(this::toggle);else toggle();}
    private void finish(String msg){
        busy=false;
        Toast.makeText(this,msg,Toast.LENGTH_LONG).show();
        refresh();
    }
    private void toggle(){
        if(busy)return;
        busy=true;
        boolean tls=Bridge.tls(this);
        boolean enabled=Bridge.enabled(this);
        worker.execute(()->{
            if(tls){
                if(!enabled && listening()){ui.post(()->finish("请先关闭 TCP 5555"));return;}
                ui.post(()->Bridge.request(this,enabled?"off":"on",(code,msg)->finish(msg)));
            }else{
                if(enabled && !listening()){ui.post(()->finish("请先关闭系统无线调试"));return;}
                try {String result=change();ui.post(()->finish(result));}
                catch(Exception ex){ui.post(()->finish("请在 KernelSU 中授予无线 ADB 超级用户权限"));}
            }
        });
    }
    private String change() throws Exception {
        boolean enable = !listening();
        String script = "test $(id -u) = 0 || exit 10\n"
            + "p=$(getprop service.adb.tcp.port)\n"
            + "case \"$p\" in ''|0|-1|5555) ;; *) exit 11;; esac\n"
            + (enable ? "test \"$(getprop ro.adb.secure)\" = 1 || exit 12\n"
                      : "test \"$p\" = 5555 || exit 11\n")
            + "setprop service.adb.tcp.port " + (enable ? "5555" : "-1") + " || exit 13\n"
            + "setprop ctl.restart adbd || { setprop service.adb.tcp.port \"$p\"; exit 13; }\n"
            + "sleep 1\n";
        java.lang.Process proc = new ProcessBuilder("su","-c",script).redirectErrorStream(true).start();
        if (!proc.waitFor(30, TimeUnit.SECONDS)) { proc.destroyForcibly(); return "Root 授权超时"; }
        switch (proc.exitValue()) {
            case 0: break;
            case 11: return "检测到其他端口配置或占用，已取消";
            case 12: return "ADB 未启用设备授权，已取消";
            case 13: return "系统拒绝修改 ADB 配置";
            default: return "请在 KernelSU 中授予无线 ADB 超级用户权限";
        }
        for (int i=0; i<12; i++) {
            if (listening()==enable) return enable ? "无线 ADB 已开启 · 5555" : "无线 ADB 已关闭";
            Thread.sleep(250);
        }
        return "端口状态异常，请检查 USB 调试及 Root 权限";
    }
}
