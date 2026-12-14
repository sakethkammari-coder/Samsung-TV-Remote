package com.example.samsungremote;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import android.content.SharedPreferences;
import org.json.JSONObject;
import okhttp3.*;
import javax.net.ssl.*;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.net.URLEncoder;
import android.util.Base64;
import java.util.concurrent.TimeUnit;

public class MainActivity extends Activity {
    private EditText ipInput;
    private TextView status;
    private WebSocket socket;
    private OkHttpClient client;
    private SharedPreferences prefs;
    private String token = "";
    private final String appName = "Realme6SamsungRemote";
    private LinearLayout numberPad;
    private Button numberToggle;
    private volatile String youtubeAppId = "";
    private volatile String hotstarAppId = "";
    private volatile int youtubeAppType = 2;
    private volatile int hotstarAppType = 2;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("tvremote", MODE_PRIVATE);
        token = prefs.getString("token", "");
        buildUi();
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Color.rgb(16,19,27));
        LinearLayout root = new LinearLayout(this);
        root.setPadding(dp(14),dp(14),dp(14),dp(12));
        root.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(root);

        root.addView(text("Samsung TV Remote",24,Color.WHITE,true));
        TextView subtitle=text("Local network control",12,0xFFB8C0D0,false);
        LinearLayout.LayoutParams subp=params(-1,-2); subp.topMargin=dp(2); root.addView(subtitle,subp);

        ipInput=new EditText(this);
        ipInput.setSingleLine(true);
        ipInput.setHint("TV IP address (example: 192.168.1.25)");
        ipInput.setText(prefs.getString("ip",""));
        ipInput.setTextColor(Color.WHITE);
        ipInput.setHintTextColor(0xFF8992A3);
        ipInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);
        ipInput.setTextSize(14);
        ipInput.setPadding(dp(12),0,dp(12),0);
        ipInput.setBackground(tintedBackground(0xFF252B38));
        LinearLayout connectRow=new LinearLayout(this);
        connectRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams connectParams=params(-1,dp(48)); connectParams.topMargin=dp(10); root.addView(connectRow,connectParams);
        connectRow.addView(ipInput,new LinearLayout.LayoutParams(0,-1,1));
        Button connect=button("CONNECT");
        LinearLayout.LayoutParams connectButtonParams=params(dp(104),-1); connectButtonParams.leftMargin=dp(8); connectRow.addView(connect,connectButtonParams);
        connect.setOnClickListener(v->connect());

        status=text("Not connected",12,0xFFFFC857,false);
        status.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams statusParams=params(-1,dp(28)); statusParams.topMargin=dp(3); root.addView(status,statusParams);

        Button power=button("⏻  POWER");
        addFullWidthButton(root,power,dp(42),3);
        power.setOnClickListener(v->sendKey("KEY_POWER"));
        addRow(root,new String[]{"VOL −","▲","HOME"},new String[]{"KEY_VOLDOWN","KEY_UP","KEY_HOME"});
        addRow(root,new String[]{"◀","OK","▶"},new String[]{"KEY_LEFT","KEY_ENTER","KEY_RIGHT"});
        addRow(root,new String[]{"CH −","▼","CH +"},new String[]{"KEY_CHDOWN","KEY_DOWN","KEY_CHUP"});
        addRow(root,new String[]{"MUTE","BACK","MENU"},new String[]{"KEY_MUTE","KEY_RETURN","KEY_MENU"});
        addRow(root,new String[]{"SOURCE","VOL +","INFO"},new String[]{"KEY_SOURCE","KEY_VOLUP","KEY_INFO"});

        Button playPause=button("⏯  PLAY / PAUSE");
        addFullWidthButton(root,playPause,dp(40),4);
        playPause.setOnClickListener(v->sendKey("KEY_PLAYPAUSE"));
        addAppRow(root);

        numberToggle=button("123  SHOW NUMBER KEYS");
        addFullWidthButton(root,numberToggle,dp(40),4);
        numberPad=new LinearLayout(this);
        numberPad.setOrientation(LinearLayout.VERTICAL);
        numberPad.setVisibility(View.GONE);
        LinearLayout.LayoutParams keypadParams=params(-1,-2); keypadParams.topMargin=dp(2); root.addView(numberPad,keypadParams);
        addNumberRow(numberPad,new int[]{1,2,3});
        addNumberRow(numberPad,new int[]{4,5,6});
        addNumberRow(numberPad,new int[]{7,8,9});
        addNumberRow(numberPad,new int[]{-1,0,-1});
        numberToggle.setOnClickListener(v->{
            boolean show=numberPad.getVisibility()!=View.VISIBLE;
            numberPad.setVisibility(show?View.VISIBLE:View.GONE);
            numberToggle.setText(show?"123  HIDE NUMBER KEYS":"123  SHOW NUMBER KEYS");
        });

        TextView note=text("The saved pairing token is reused on other networks. If the TV asks again, its firmware requires approval. JioHotstar uses the TV's APP1 shortcut.",10,0xFF8992A3,false);
        LinearLayout.LayoutParams noteParams=params(-1,-2); noteParams.topMargin=dp(6); root.addView(note,noteParams);
        setContentView(scroll);
    }

    private void addRow(LinearLayout root,String[] labels,String[] keys) {
        LinearLayout row=new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowParams=params(-1,dp(40)); rowParams.topMargin=dp(4); root.addView(row,rowParams);
        for(int i=0;i<labels.length;i++) {
            final String key=keys[i];
            Button b=button(labels[i]);
            LinearLayout.LayoutParams buttonParams=new LinearLayout.LayoutParams(0,-1,1);
            if(i>0) buttonParams.leftMargin=dp(6);
            row.addView(b,buttonParams);
            b.setOnClickListener(v->sendKey(key));
        }
    }

    private void addNumberRow(LinearLayout keypad,int[] numbers) {
        LinearLayout row=new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowParams=params(-1,dp(38));
        rowParams.topMargin=dp(4);
        keypad.addView(row,rowParams);
        for(int i=0;i<numbers.length;i++) {
            int number=numbers[i];
            View key;
            if(number<0) {
                key=new View(this);
            } else {
                Button digit=button(String.valueOf(number));
                digit.setOnClickListener(v->sendKey("KEY_"+number));
                key=digit;
            }
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-1,1);
            if(i>0) p.leftMargin=dp(6);
            row.addView(key,p);
        }
    }

    private void addAppRow(LinearLayout root) {
        LinearLayout row=new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowParams=params(-1,dp(40));
        rowParams.topMargin=dp(4);
        root.addView(row,rowParams);
        Button youtube=button("YouTube");
        Button hotstar=button("JioHotstar");
        row.addView(youtube,new LinearLayout.LayoutParams(0,-1,1));
        LinearLayout.LayoutParams hotstarParams=new LinearLayout.LayoutParams(0,-1,1);
        hotstarParams.leftMargin=dp(6);
        row.addView(hotstar,hotstarParams);
        youtube.setOnClickListener(v->openApp(youtubeAppId,youtubeAppType,"KEY_YOUTUBE"));
        hotstar.setOnClickListener(v->openApp(hotstarAppId,hotstarAppType,"KEY_APP1"));
    }

    private void openApp(String appId,int appType,String fallbackKey) {
        if(socket==null) { setStatus("Connect to your TV first",0xFFFFC857); return; }
        if(appId.isEmpty()) { sendKey(fallbackKey); return; }
        try {
            JSONObject data=new JSONObject();
            data.put("appId",appId);
            data.put("action_type",appType==4?"NATIVE_LAUNCH":"DEEP_LINK");
            JSONObject params=new JSONObject();
            params.put("event","ed.apps.launch");
            params.put("to","host");
            params.put("data",data);
            JSONObject payload=new JSONObject();
            payload.put("method","ms.channel.emit");
            payload.put("params",params);
            if(!socket.send(payload.toString())) setStatus("Not connected — reconnect",0xFFFF7777);
        } catch(Exception e) { setStatus("Could not open app",0xFFFF7777); }
    }

    private void requestInstalledApps(WebSocket ws) {
        try {
            JSONObject params=new JSONObject();
            params.put("event","ed.installedApp.get");
            params.put("to","host");
            params.put("data","");
            JSONObject payload=new JSONObject();
            payload.put("method","ms.channel.emit");
            payload.put("params",params);
            ws.send(payload.toString());
        } catch(Exception e) {
            runOnUiThread(()->setStatus("Could not load TV apps",0xFFFF7777));
        }
    }

    private void readInstalledApps(JSONObject message) {
        JSONObject data=message.optJSONObject("data");
        if(data==null) return;
        org.json.JSONArray apps=data.optJSONArray("data");
        if(apps==null) return;
        for(int i=0;i<apps.length();i++) {
            JSONObject app=apps.optJSONObject(i);
            if(app==null) continue;
            String name=app.optString("name","").toLowerCase(java.util.Locale.ROOT);
            String id=app.optString("appId","");
            int type=app.optInt("app_type",app.optInt("appType",2));
            if(id.isEmpty()) continue;
            if(name.contains("youtube")) {
                youtubeAppId=id;
                youtubeAppType=type;
            }
            if(name.contains("hotstar")) {
                hotstarAppId=id;
                hotstarAppType=type;
            }
        }
    }

    private void addFullWidthButton(LinearLayout root,Button button,int height,int topMargin) {
        LinearLayout.LayoutParams p=params(-1,height); p.topMargin=dp(topMargin); root.addView(button,p);
    }

    private void connect() {
        String host=ipInput.getText().toString().trim();
        if(host.isEmpty()) { setStatus("Enter your TV IP address", 0xFFFFC857); return; }
        prefs.edit().putString("ip",host).apply();
        try {
            if(socket!=null) socket.cancel();
            client=makeClient();
            String name=Base64.encodeToString(appName.getBytes("UTF-8"), Base64.NO_WRAP);
            String url="wss://"+host+":8002/api/v2/channels/samsung.remote.control?name="+URLEncoder.encode(name,"UTF-8")+"&token="+URLEncoder.encode(token,"UTF-8");
            setStatus(token.isEmpty()?"First connection: approve the TV prompt":"Connecting with saved pairing…",0xFFFFC857);
            Request request=new Request.Builder().url(url).build();
            socket=client.newWebSocket(request,new WebSocketListener(){
                @Override public void onOpen(WebSocket ws, Response response) {
                    youtubeAppId="";
                    hotstarAppId="";
                    requestInstalledApps(ws);
                    runOnUiThread(()->setStatus("Connected to Samsung TV",0xFF6DE0A5));
                }
                @Override public void onMessage(WebSocket ws,String message) {
                    try {
                        JSONObject obj=new JSONObject(message);
                        readInstalledApps(obj);
                        JSONObject data=obj.optJSONObject("data");
                        if(data!=null) {
                            String received=data.optString("token", "");
                            if(!received.isEmpty() && !received.equals("null")) {
                                token=received;
                                boolean saved=prefs.edit().putString("token",token).commit();
                                runOnUiThread(()->setStatus(saved?"Pairing saved • Connected":"Connected, but pairing could not be saved",saved?0xFF6DE0A5:0xFFFF7777));
                            }
                        }
                    } catch(Exception ignored) {}
                }
                @Override public void onFailure(WebSocket ws,Throwable t,Response response) { runOnUiThread(()->setStatus("Connection failed: "+t.getMessage(),0xFFFF7777)); }
                @Override public void onClosed(WebSocket ws,int code,String reason) { runOnUiThread(()->setStatus("Disconnected",0xFFFFC857)); }
            });
        } catch(Exception e) { setStatus("Error: "+e.getMessage(),0xFFFF7777); }
    }

    private OkHttpClient makeClient() throws Exception {
        // Samsung TVs commonly use a self-signed local certificate on port 8002.
        TrustManager[] trustAll=new TrustManager[]{new X509TrustManager(){ public void checkClientTrusted(X509Certificate[] c,String a){} public void checkServerTrusted(X509Certificate[] c,String a){} public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];} }};
        SSLContext ssl=SSLContext.getInstance("TLS"); ssl.init(null,trustAll,new SecureRandom());
        return new OkHttpClient.Builder().sslSocketFactory(ssl.getSocketFactory(),(X509TrustManager)trustAll[0])
                .hostnameVerifier((hostname,session)->true).connectTimeout(8,TimeUnit.SECONDS).readTimeout(0,TimeUnit.MILLISECONDS).build();
    }

    private void sendKey(String key) {
        if(socket==null) { setStatus("Connect to your TV first",0xFFFFC857); return; }
        try {
            JSONObject params=new JSONObject(); params.put("Cmd","Click"); params.put("DataOfCmd",key); params.put("Option","false"); params.put("TypeOfRemote","SendRemoteKey");
            JSONObject payload=new JSONObject(); payload.put("method","ms.remote.control"); payload.put("params",params);
            boolean sent=socket.send(payload.toString()); if(!sent) setStatus("Not connected — reconnect",0xFFFF7777);
        } catch(Exception e) { setStatus("Could not send command",0xFFFF7777); }
    }

    private Button button(String label) {
        Button b=new Button(this); b.setText(label); b.setTextColor(Color.WHITE); b.setTextSize(13); b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        b.setAllCaps(false); b.setMinHeight(0); b.setMinimumHeight(0); b.setMinWidth(0); b.setMinimumWidth(0);
        b.setPadding(dp(3),0,dp(3),0); b.setBackground(tintedBackground(0xFF293244)); return b;
    }
    private GradientDrawable tintedBackground(int color) {
        GradientDrawable drawable=new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(8));
        return drawable;
    }
    private TextView text(String s,int size,int color,boolean bold) { TextView t=new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color); if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD); return t; }
    private void setStatus(String s,int color) { if(status!=null) status.setText(s); if(status!=null) status.setTextColor(color); }
    private int dp(int v){return (int)(v*getResources().getDisplayMetrics().density+0.5f);}
    private LinearLayout.LayoutParams params(int w,int h){return new LinearLayout.LayoutParams(w,h);}
    @Override protected void onDestroy(){ if(socket!=null) socket.close(1000,"App closed"); if(client!=null) client.dispatcher().executorService().shutdown(); super.onDestroy(); }
}
