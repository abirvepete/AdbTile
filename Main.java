package cn.abirve.adbtile;

import android.app.*;
import android.os.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.content.*;
import android.widget.*;
import android.view.*;
import android.provider.Settings;
import android.service.quicksettings.TileService;

public class Main extends Activity {
    LinearLayout list;
    TextView status;
    RadioButton tls,tcp;
    Switch remember;
    void setConsent(boolean enabled) {
        getSharedPreferences("tile",0).edit().putBoolean("remember_local",enabled).apply();
        remember.setChecked(enabled);
    }
    void addConsentSwitch(){
        remember=new Switch(this);
        remember.setText("始终允许本机热点");
        remember.setTextSize(17);
        remember.setPadding(dp(6),dp(12),dp(6),dp(12));
        remember.setFilterTouchesWhenObscured(true);
        remember.setChecked(Bridge.remember(this));
        list.addView(remember);
        remember.setOnClickListener(v->{
            if(!remember.isChecked()){setConsent(false);return;}
            remember.setChecked(false);
            AlertDialog dialog=new AlertDialog.Builder(this)
                .setTitle("记住本机热点授权？")
                .setMessage("以后解锁并点击磁贴时，允许已配对电脑通过本机热点连接。新电脑仍需配对。关闭此选项可撤销下次授权，当前连接请用磁贴关闭。")
                .setNegativeButton("取消",null)
                .setPositiveButton("记住授权",(d,w)->{
                    if(!getSystemService(KeyguardManager.class).isDeviceLocked())setConsent(true);
                }).create();
            dialog.setOnShowListener(d->dialog.getButton(-1).setFilterTouchesWhenObscured(true));
            dialog.show();
        });
    }
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    TextView text(String s,int size){
        TextView v=new TextView(this);v.setText(s);v.setTextSize(size);
        v.setPadding(dp(6),dp(9),dp(6),dp(9));v.setLineSpacing(dp(3),1);
        list.addView(v);return v;
    }
    RadioButton option(String title,String desc,boolean nativeMode){
        RadioButton r=new RadioButton(this);r.setText(title);r.setTextSize(19);
        r.setPadding(dp(8),dp(10),0,dp(10));list.addView(r);
        TextView d=text(desc,15);d.setAlpha(.78f);
        d.setOnClickListener(v->r.performClick());
        r.setOnClickListener(v->{
            boolean before=Bridge.tls(this);
            check(before);
            if(nativeMode==before)return;
            AdbTile.worker.execute(()->{
                boolean running=before?Bridge.enabled(this):AdbTile.listening();
                runOnUiThread(()->{
                    if(running){Toast.makeText(this,"请先关闭当前调试模式",Toast.LENGTH_LONG).show();return;}
                    getSharedPreferences("tile",0).edit().putBoolean("tls",nativeMode).apply();
                    update();
                    TileService.requestListeningState(this,new ComponentName(this,AdbTile.class));
                });
            });
        });
        return r;
    }
    void check(boolean n){tls.setChecked(n);tcp.setChecked(!n);}
    void update(){
        boolean nativeMode=Bridge.tls(this);
        check(nativeMode);
        remember.setVisibility(nativeMode?View.VISIBLE:View.GONE);
        if(nativeMode){
            status.setText("正在检查系统框架…");
            Bridge.request(this,"status",(code,msg)->{if(Bridge.tls(this))status.setText(msg);});
        } else AdbTile.worker.execute(()->{
            boolean on=AdbTile.listening();
            runOnUiThread(()->{if(!Bridge.tls(this))status.setText(on?"5555 端口已打开":"5555 端口已关闭");});
        });
    }
    @Override protected void onResume(){super.onResume();update();}
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        if(getActionBar()!=null)getActionBar().hide();
        ScrollView scroll=new ScrollView(this);list=new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);list.setPadding(dp(20),dp(32),dp(20),dp(36));
        scroll.addView(list);setContentView(scroll);
        text("无线 ADB",32).setTypeface(Typeface.DEFAULT_BOLD);
        status=text("",16);
        GradientDrawable bg=new GradientDrawable();bg.setColor(0x222F83FF);bg.setCornerRadius(dp(18));
        status.setBackground(bg);status.setPadding(dp(16),dp(16),dp(16),dp(16));
        status.setOnClickListener(v->update());
        text("磁贴模式",16).setTypeface(Typeface.DEFAULT_BOLD);
        tls=option("系统配对  ·  TLS","在 LSPosed 勾选系统框架和设置，重启后点击磁贴。开启下方选项后，使用本机热点时点磁贴即可。新电脑请进入系统无线调试获取配对码。配对端口与连接端口不同。",true);
        addConsentSwitch();
        tcp=option("固定端口  ·  5555","需在 KernelSU 授予本应用 Root。切换会短暂断开 USB 调试。连接未加密，可能在多个网络接口监听，用完请关闭。",false);
        Button open=new Button(this);open.setText("打开系统无线调试");
        open.setOnClickListener(v->{
            try{startActivity(new Intent().setClassName("com.android.settings","com.android.settings.SubSettings")
                .putExtra(":settings:show_fragment","com.android.settings.development.AdbWirelessDebuggingFragment")
                .putExtra(":settings:show_fragment_title","无线调试"));}
            catch(Exception e){startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));}
        });list.addView(open);
        Button add=new Button(this);add.setText("添加到控制中心");
        add.setOnClickListener(v->getSystemService(StatusBarManager.class).requestAddTileService(
            new ComponentName(this,AdbTile.class),"无线 ADB",android.graphics.drawable.Icon.createWithResource(this,
            getResources().getIdentifier("wireless","drawable",getPackageName())),getMainExecutor(),
            result->Toast.makeText(this,result==1?"磁贴已存在":result==2?"已添加":"请在控制中心编辑磁贴",Toast.LENGTH_SHORT).show()));
        list.addView(add);
        text("轻触磁贴开关调试，长按返回这里。切换模式前请先关闭当前连接。",14).setAlpha(.72f);
    }
}
