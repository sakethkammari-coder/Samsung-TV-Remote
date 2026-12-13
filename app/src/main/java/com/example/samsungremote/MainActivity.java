package com.example.samsungremote;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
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

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("tvremote", MODE_PRIVATE);
        token = prefs.getString("token", "");
        buildUi();
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.rgb(16,19,27));
        LinearLayout root = new LinearLayout(this);
        root.setPadding(dp(20), dp(24), dp(20), dp(24));
        root.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(root);

        TextView title = text("Samsung TV Remote", 26, Color.WHITE, true);
        root.addView(title);
        TextView subtitle = text("Local Wi-Fi control • No SmartThings needed", 13, 0xFFB8C0D0, false);
        LinearLayout.LayoutParams subp = params(-1,-2); subp.topMargin=dp(5); root.addView(subtitle,subp);

        ipInput = new EditText(this);
        ipInput.setSingleLine(true); ipInput.setHint("TV IP address  (example: 192.168.1.25)");
        ipInput.setText(prefs.getString("ip", "")); ipInput.setTextColor(Color.WHITE); ipInput.setHintTextColor(0xFF8992A3);
        ipInput.setInputType( android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        ipInput.setPadding(dp(14),0,dp(14),0); ipInput.setBackgroundColor(0xFF252B38);
        LinearLayout.LayoutParams ipP=params(-1,dp(54)); ipP.topMargin=dp(22); root.addView(ipInput,ipP);

        Button connect = button("CONNECT TO TV");
        LinearLayout.LayoutParams cp=params(-1,dp(52)); cp.topMargin=dp(10); root.addView(connect,cp);
        connect.setOnClickListener(v -> connect());

        status = text("Not connected", 13, 0xFFFFC857, false);
        status.setGravity(Gravity.CENTER); LinearLayout.LayoutParams sp=params(-1,-2); sp.topMargin=dp(14); sp.bottomMargin=dp(18); root.addView(status,sp);

        TextView powerLabel = text("POWER",12,0xFF9DA8BA,true); powerLabel.setGravity(Gravity.CENTER); root.addView(powerLabel);
        Button power = button("⏻   POWER OFF"); LinearLayout.LayoutParams pp=params(-1,dp(54)); pp.topMargin=dp(8); pp.bottomMargin=dp(22); root.addView(power,pp);
        power.setOnClickListener(v -> sendKey("KEY_POWER"));

        addRow(root, new String[]{"VOL −","▲","HOME"}, new String[]{"KEY_VOLDOWN","KEY_UP","KEY_HOME"});
        addRow(root, new String[]{"◀","OK","▶"}, new String[]{"KEY_LEFT","KEY_ENTER","KEY_RIGHT"});
        addRow(root, new String[]{"CH −","▼","CH +"}, new String[]{"KEY_CHDOWN","KEY_DOWN","KEY_CHUP"});
        TextView numberLabel = text("CHANNEL NUMBER",12,0xFF9DA8BA,true);
        numberLabel.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams numberLabelParams=params(-1,-2);
        numberLabelParams.topMargin=dp(18);
        root.addView(numberLabel,numberLabelParams);
        addRow(root, new String[]{"1","2","3"}, new String[]{"KEY_1","KEY_2","KEY_3"});
        addRow(root, new String[]{"4","5","6"}, new String[]{"KEY_4","KEY_5","KEY_6"});
        addRow(root, new String[]{"7","8","9"}, new String[]{"KEY_7","KEY_8","KEY_9"});
        addCenteredNumber(root);
        addRow(root, new String[]{"MUTE","BACK","MENU"}, new String[]{"KEY_MUTE","KEY_RETURN","KEY_MENU"});
        addRow(root, new String[]{"SOURCE","VOL +","INFO"}, new String[]{"KEY_SOURCE","KEY_VOLUP","KEY_INFO"});

        TextView note = text("Setup: connect your phone and TV to the same Wi-Fi. Find the TV IP in Settings → Network → Network Status. On first connection, approve the access prompt on the TV using its original remote.", 12, 0xFF9DA8BA, false);
        LinearLayout.LayoutParams np=params(-1,-2); np.topMargin=dp(22); root.addView(note,np);
        setContentView(scroll);
    }

    private void addRow(LinearLayout root, String[] labels, String[] keys) {
        LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rp=params(-1,dp(62)); rp.topMargin=dp(8); root.addView(row,rp);
        for(int i=0;i<labels.length;i++) {
            final String key=keys[i]; Button b=button(labels[i]);
            LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,-1,1); if(i>0) bp.leftMargin=dp(8); row.addView(b,bp);
            b.setOnClickListener(v -> sendKey(key));
        }
    }

    private void addCenteredNumber(LinearLayout root) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rp=params(-1,dp(62));
        rp.topMargin=dp(8);
        root.addView(row,rp);
        row.addView(new View(this),new LinearLayout.LayoutParams(0,-1,1));
        Button zero=button("0");
        row.addView(zero,new LinearLayout.LayoutParams(0,-1,1));
        row.addView(new View(this),new LinearLayout.LayoutParams(0,-1,1));
        zero.setOnClickListener(v -> sendKey("KEY_0"));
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
            setStatus("Connecting… approve the TV prompt if shown", 0xFFFFC857);
            Request request=new Request.Builder().url(url).build();
            socket=client.newWebSocket(request,new WebSocketListener(){
                @Override public void onOpen(WebSocket ws, Response response) { runOnUiThread(()->setStatus("Connected to Samsung TV",0xFF6DE0A5)); }
                @Override public void onMessage(WebSocket ws,String message) {
                    try {
                        JSONObject obj=new JSONObject(message); JSONObject data=obj.optJSONObject("data");
                        if(data!=null) {
                            String received=data.optString("token", "");
                            if(!received.isEmpty() && !received.equals("null")) {
                                token=received; prefs.edit().putString("token",token).apply();
                                runOnUiThread(()->setStatus("Paired successfully • Connected",0xFF6DE0A5));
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
        Button b=new Button(this); b.setText(label); b.setTextColor(Color.WHITE); b.setTextSize(14); b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        b.setAllCaps(false); b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF293244)); return b;
    }
    private TextView text(String s,int size,int color,boolean bold) { TextView t=new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color); if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD); return t; }
    private void setStatus(String s,int color) { if(status!=null) status.setText(s); if(status!=null) status.setTextColor(color); }
    private int dp(int v){return (int)(v*getResources().getDisplayMetrics().density+0.5f);}
    private LinearLayout.LayoutParams params(int w,int h){return new LinearLayout.LayoutParams(w,h);}
    @Override protected void onDestroy(){ if(socket!=null) socket.close(1000,"App closed"); if(client!=null) client.dispatcher().executorService().shutdown(); super.onDestroy(); }
}
