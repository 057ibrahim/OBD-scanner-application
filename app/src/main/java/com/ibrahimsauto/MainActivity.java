package com.ibrahimsauto;

import android.Manifest;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

public class MainActivity extends AppCompatActivity {
    private static final int REQ_BT = 100;
    private static final UUID SPP_UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");
    private static final int BG = Color.rgb(8, 11, 14), PANEL = Color.rgb(18, 23, 28);
    private static final int PANEL2 = Color.rgb(23, 28, 34), RED = Color.rgb(242, 24, 32);
    private static final int WHITE = Color.WHITE, MUTED = Color.rgb(157, 166, 178), GREEN = Color.rgb(31, 205, 111);

    private LinearLayout content, bottomNav;
    private TextView status, connectionText;
    private BluetoothAdapter bluetooth;
    private BluetoothSocket socket;
    private InputStream input;
    private OutputStream output;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private volatile boolean connected = false;
    private volatile boolean liveRunning = false;
    private Runnable liveTask;
    private final ArrayDeque<Float> rpmHistory = new ArrayDeque<>();
    private final ArrayDeque<Float> speedHistory = new ArrayDeque<>();
    private SharedPreferences prefs;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        bluetooth = BluetoothAdapter.getDefaultAdapter();
        prefs = getSharedPreferences("ibrahims_auto", MODE_PRIVATE);
        buildUi();
    }

    private int dp(float v) { return (int)(v * getResources().getDisplayMetrics().density + .5f); }
    private GradientDrawable bg(int color, float radius) { GradientDrawable g = new GradientDrawable(); g.setColor(color); g.setCornerRadius(dp(radius)); return g; }
    private GradientDrawable strokeBg(int color, int stroke, int strokeColor, float radius) { GradientDrawable g=bg(color,radius); g.setStroke(dp(stroke),strokeColor); return g; }

    private TextView tv(String s, float size) {
        TextView v=new TextView(this); v.setText(s); v.setTextSize(size); v.setTextColor(WHITE); v.setGravity(Gravity.CENTER_VERTICAL); v.setFontFeatureSettings("kern"); return v;
    }
    private Button btn(String s) {
        Button b=new Button(this); b.setText(s); b.setTextColor(WHITE); b.setTextSize(13); b.setAllCaps(false); b.setGravity(Gravity.CENTER); b.setPadding(dp(8),0,dp(8),0); b.setBackground(bg(PANEL2,14)); return b;
    }
    private LinearLayout column() { LinearLayout l=new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }
    private LinearLayout row() { LinearLayout l=new LinearLayout(this); l.setOrientation(LinearLayout.HORIZONTAL); l.setGravity(Gravity.CENTER_VERTICAL); return l; }
    private void margin(View v,int l,int t,int r,int b){ ViewGroup.MarginLayoutParams p=(ViewGroup.MarginLayoutParams)v.getLayoutParams(); if(p!=null){p.setMargins(dp(l),dp(t),dp(r),dp(b));v.setLayoutParams(p);} }
    private void add(View v,int h){ content.addView(v,new LinearLayout.LayoutParams(-1,dp(h))); }
    private void title(String s,String sub){
        LinearLayout head=row(); head.setPadding(dp(16),dp(12),dp(16),dp(6));
        Button back=btn("‹"); back.setTextSize(28); back.setBackgroundColor(Color.TRANSPARENT); head.addView(back,new LinearLayout.LayoutParams(dp(48),dp(48)));
        LinearLayout c=column(); TextView t=tv(s,22); t.setTypeface(null,1); c.addView(t,new LinearLayout.LayoutParams(-1,dp(29))); TextView st=tv(sub,12); st.setTextColor(MUTED); c.addView(st,new LinearLayout.LayoutParams(-1,dp(22))); head.addView(c,new LinearLayout.LayoutParams(0,dp(48),1)); content.addView(head);
        back.setOnClickListener(v->dashboard());
    }

    private void buildUi(){
        LinearLayout root=column(); root.setBackgroundColor(BG);
        LinearLayout top=row(); top.setPadding(dp(14),dp(8),dp(14),dp(8));
        ImageView logo=new ImageView(this); logo.setImageResource(R.drawable.ibrahims_auto_logo); logo.setScaleType(ImageView.ScaleType.CENTER_INSIDE); top.addView(logo,new LinearLayout.LayoutParams(dp(48),dp(48)));
        LinearLayout name=column(); TextView n=tv("Ibrahims Auto",17); n.setTypeface(null,1); name.addView(n,new LinearLayout.LayoutParams(-1,dp(25))); TextView ver=tv("ELM327 • OBD-II",11); ver.setTextColor(MUTED); name.addView(ver,new LinearLayout.LayoutParams(-1,dp(20))); top.addView(name,new LinearLayout.LayoutParams(0,dp(52),1));
        status=tv("● Disconnected",12); status.setTextColor(RED); top.addView(status,new LinearLayout.LayoutParams(dp(110),dp(48)));
        root.addView(top);
        content=column(); ScrollView scroll=new ScrollView(this); scroll.setFillViewport(true); scroll.addView(content); root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        bottomNav=nav(); root.addView(bottomNav,new LinearLayout.LayoutParams(-1,dp(66)));
        setContentView(root); dashboard();
    }

    private LinearLayout nav(){
        LinearLayout n=row(); n.setPadding(dp(8),dp(4),dp(8),dp(8));
        String[] labels={"⌂\nHome","⌁\nLive Data","⚠\nCodes","•••\nMore"};
        for(String s:labels){Button b=btn(s); b.setTextSize(11); n.addView(b,new LinearLayout.LayoutParams(0,dp(54),1)); if(s.startsWith("⌂")) b.setOnClickListener(v->dashboard()); else if(s.startsWith("⌁")) b.setOnClickListener(v->liveData()); else if(s.startsWith("⚠")) b.setOnClickListener(v->codes()); else b.setOnClickListener(v->more());} return n;
    }
    private void clear(){ content.removeAllViews(); }

    private View card(String name,String desc,String icon,Runnable action){
        LinearLayout c=column(); c.setPadding(dp(12),dp(10),dp(12),dp(8)); c.setBackground(strokeBg(PANEL,1,Color.rgb(38,45,52),14));
        LinearLayout r=row(); TextView i=tv(icon,22); i.setTextColor(RED); r.addView(i,new LinearLayout.LayoutParams(dp(36),dp(36))); LinearLayout t=column(); TextView a=tv(name,14); a.setTypeface(null,1); t.addView(a,new LinearLayout.LayoutParams(-1,dp(22))); TextView d=tv(desc,10); d.setTextColor(MUTED); t.addView(d,new LinearLayout.LayoutParams(-1,dp(18))); r.addView(t,new LinearLayout.LayoutParams(0,dp(40),1)); c.addView(r); c.setOnClickListener(v->action.run()); return c;
    }

    private void dashboard(){
        stopLive(); clear();
        LinearLayout hero=column(); hero.setPadding(dp(14),dp(4),dp(14),dp(10)); hero.setBackground(bg(Color.rgb(10,14,18),18));
        ImageView im=new ImageView(this); im.setImageResource(R.drawable.ibrahims_auto_logo); im.setScaleType(ImageView.ScaleType.CENTER_INSIDE); hero.addView(im,new LinearLayout.LayoutParams(-1,dp(190)));
        TextView h=tv("IBRAHIMS AUTO",25); h.setTypeface(null,1); h.setGravity(Gravity.CENTER); hero.addView(h,new LinearLayout.LayoutParams(-1,dp(34)));
        TextView sub=tv("Professional OBD-II diagnostics",14); sub.setTextColor(MUTED); sub.setGravity(Gravity.CENTER); hero.addView(sub,new LinearLayout.LayoutParams(-1,dp(28))); content.addView(hero);
        LinearLayout conn=row(); conn.setPadding(dp(4),dp(12),dp(4),dp(10)); Button connect=btn(connected?"Disconnect":"Connect ELM327"); connect.setBackground(bg(connected?Color.rgb(65,55,22):RED,16)); Button scan=btn("Scan Codes"); conn.addView(connect,new LinearLayout.LayoutParams(0,dp(54),1)); conn.addView(scan,new LinearLayout.LayoutParams(0,dp(54),1)); content.addView(conn); connect.setOnClickListener(v->{if(connected)disconnect();else connectFlow();}); scan.setOnClickListener(v->{if(connected)codes();else connectFlow();});
        TextView section=tv("Diagnostics",18); section.setTypeface(null,1); section.setPadding(dp(8),dp(8),dp(8),dp(8)); content.addView(section);
        LinearLayout grid=new LinearLayout(this); grid.setOrientation(LinearLayout.VERTICAL);
        String[][] data={{"Trouble Codes","Read / clear DTCs","⚠"},{"Live Data","Real-time gauges","⌁"},{"Freeze Frame","DTC snapshot","▣"},{"O₂ Sensors","Sensor test / monitor","◉"},{"I/M Readiness","Emission readiness","✓"},{"Vehicle Info","VIN, protocol, IDs","🚗"},{"Engine Diagnostics","Misfire, ignition, monitors","⚡"},{"Connection","Bluetooth ELM327","⌘"},{"Settings","Units, theme, PIDs","⚙"}};
        for(int i=0;i<data.length;i+=2){LinearLayout r=row(); for(int j=0;j<2 && i+j<data.length;j++){int k=i+j; View c=card(data[k][0],data[k][1],data[k][2],()->{switch(k){case 0:codes();break;case 1:liveData();break;case 2:freezeFrame();break;case 3:o2Sensors();break;case 4:readiness();break;case 5:vehicleInfo();break;case 6:engineDiagnostics();break;case 7:connectionScreen();break;default:settings();}}); r.addView(c,new LinearLayout.LayoutParams(0,dp(78),1)); if(j==0) ((ViewGroup.MarginLayoutParams)c.getLayoutParams()).rightMargin=dp(5); else ((ViewGroup.MarginLayoutParams)c.getLayoutParams()).leftMargin=dp(5); } grid.addView(r,new LinearLayout.LayoutParams(-1,dp(86)));}
        content.addView(grid);
        TextView foot=tv("Works with standard OBD-II compliant vehicles • Bluetooth Classic ELM327 adapters",12); foot.setTextColor(MUTED); foot.setGravity(Gravity.CENTER); foot.setPadding(dp(10),dp(12),dp(10),dp(22)); content.addView(foot);
    }

    private boolean ensureConnected(){ if(!connected){Toast.makeText(this,"Connect your ELM327 first.",Toast.LENGTH_SHORT).show(); return false;} return true; }

    private void codes(){
        stopLive(); clear(); title("Trouble Codes","Stored • Pending • Permanent");
        LinearLayout tabs=row(); tabs.setPadding(dp(12),dp(4),dp(12),dp(10)); Button stored=btn("Stored\nMode 03"), pending=btn("Pending\nMode 07"), perm=btn("Permanent\nMode 0A"); tabs.addView(stored,new LinearLayout.LayoutParams(0,dp(58),1)); tabs.addView(pending,new LinearLayout.LayoutParams(0,dp(58),1)); tabs.addView(perm,new LinearLayout.LayoutParams(0,dp(58),1)); content.addView(tabs);
        LinearLayout list=column(); content.addView(list,new LinearLayout.LayoutParams(-1,-2));
        Button scanAll=btn("SCAN ALL DTC TYPES"); scanAll.setBackground(bg(RED,16)); add(scanAll,56); Button clearBtn=btn("CLEAR ALL EMISSION CODES (MODE 04)"); clearBtn.setBackground(bg(Color.rgb(190,20,28),16)); add(clearBtn,56);
        TextView log=tv("Ready. Select a DTC type to scan.",11); log.setTextColor(MUTED); log.setPadding(dp(12),dp(10),dp(12),dp(10)); log.setBackground(bg(Color.rgb(11,14,18),14)); add(log,150);
        stored.setOnClickListener(v->scanDtc("03","Stored",list,log)); pending.setOnClickListener(v->scanDtc("07","Pending",list,log)); perm.setOnClickListener(v->scanDtc("0A","Permanent",list,log)); scanAll.setOnClickListener(v->scanAllDtc(list,log)); clearBtn.setOnClickListener(v->confirmClear(log));
    }

    private void scanAllDtc(LinearLayout list,TextView log){ if(!ensureConnected())return; list.removeAllViews(); TextView wait=tv("Scanning stored, pending and permanent codes…",15); wait.setTextColor(MUTED); list.addView(wait); io.execute(()->{String a=send("03"),b=send("07"),c=send("0A"); List<String> sa=decodeDtc(a,"43"), sb=decodeDtc(b,"47"), sc=decodeDtc(c,"4A"); handler.post(()->{list.removeAllViews(); addDtcSection(list,"STORED",sa);addDtcSection(list,"PENDING",sb);addDtcSection(list,"PERMANENT",sc);log.setText("Mode 03: "+sa.size()+"\nMode 07: "+sb.size()+"\nMode 0A: "+sc.size());});}); }
    private void scanDtc(String mode,String label,LinearLayout list,TextView log){ if(!ensureConnected())return; list.removeAllViews(); TextView w=tv("Requesting "+label+" DTCs (Mode "+mode+")…",15); w.setTextColor(MUTED); list.addView(w); io.execute(()->{String raw=send(mode);String pos=mode.equals("03")?"43":mode.equals("07")?"47":"4A";List<String> codes=decodeDtc(raw,pos);handler.post(()->{list.removeAllViews();addDtcSection(list,label.toUpperCase(Locale.US),codes);log.setText("Request: Mode "+mode+"\nRaw response:\n"+raw+"\n\nDecoded: "+codes.size()+" code(s)");});}); }
    private void addDtcSection(LinearLayout list,String label,List<String> codes){TextView hd=tv(label+"  •  "+codes.size()+" code(s)",14);hd.setTypeface(null,1);hd.setTextColor(RED);hd.setPadding(dp(10),dp(8),dp(10),dp(5));list.addView(hd);if(codes.isEmpty()){TextView ok=tv("✓ No codes reported",14);ok.setTextColor(GREEN);ok.setPadding(dp(14),dp(10),dp(14),dp(12));list.addView(ok);}else for(String code:codes){LinearLayout c=column();c.setPadding(dp(14),dp(9),dp(14),dp(9));c.setBackground(bg(PANEL,14));TextView x=tv(code+"    "+description(code),19);x.setTypeface(null,1);x.setTextColor(RED);c.addView(x,new LinearLayout.LayoutParams(-1,dp(34)));TextView st=tv("Status: "+label.toLowerCase(Locale.US)+"  •  Generic OBD-II",11);st.setTextColor(MUTED);c.addView(st,new LinearLayout.LayoutParams(-1,dp(24)));list.addView(c,new LinearLayout.LayoutParams(-1,dp(76)));}}
    private String description(String c){Map<String,String> m=new HashMap<>();m.put("P0100","Mass Air Flow Circuit Malfunction");m.put("P0101","Mass Air Flow Circuit Range/Performance");m.put("P0102","Mass Air Flow Circuit Low Input");m.put("P0103","Mass Air Flow Circuit High Input");m.put("P0113","Intake Air Temperature Sensor High Input");m.put("P0117","Engine Coolant Temperature Sensor Low Input");m.put("P0118","Engine Coolant Temperature Sensor High Input");m.put("P0128","Coolant Thermostat Below Regulating Temperature");m.put("P0171","System Too Lean (Bank 1)");m.put("P0172","System Too Rich (Bank 1)");m.put("P0300","Random/Multiple Cylinder Misfire Detected");m.put("P0301","Cylinder 1 Misfire Detected");m.put("P0302","Cylinder 2 Misfire Detected");m.put("P0303","Cylinder 3 Misfire Detected");m.put("P0304","Cylinder 4 Misfire Detected");m.put("P0305","Cylinder 5 Misfire Detected");m.put("P0306","Cylinder 6 Misfire Detected");m.put("P0307","Cylinder 7 Misfire Detected");m.put("P0308","Cylinder 8 Misfire Detected");m.put("P0320","Ignition/Engine Speed Input Circuit Malfunction");m.put("P0335","Crankshaft Position Sensor Circuit Malfunction");m.put("P0340","Camshaft Position Sensor Circuit Malfunction");m.put("P0351","Ignition Coil A Primary/Secondary Circuit Malfunction");m.put("P0352","Ignition Coil B Primary/Secondary Circuit Malfunction");m.put("P0353","Ignition Coil C Primary/Secondary Circuit Malfunction");m.put("P0354","Ignition Coil D Primary/Secondary Circuit Malfunction");m.put("P0420","Catalyst System Efficiency Below Threshold (Bank 1)");m.put("P0430","Catalyst System Efficiency Below Threshold (Bank 2)");m.put("P0440","Evaporative Emission System Malfunction");m.put("P0455","EVAP System Large Leak Detected");return m.containsKey(c)?m.get(c):"Diagnostic Trouble Code";}
    private List<String> decodeDtc(String raw,String positive){List<String> out=new ArrayList<>();String[] lines=raw.toUpperCase(Locale.US).split("\\s+");StringBuilder s=new StringBuilder();for(String x:lines)if(x.matches("[0-9A-F]{2,}"))s.append(x);String hex=s.toString();int p=hex.indexOf(positive);if(p<0)return out;p+=2;for(int i=p;i+4<=hex.length();i+=4){String pair=hex.substring(i,i+4);if(pair.equals("0000"))continue;try{int b1=Integer.parseInt(pair.substring(0,2),16),b2=Integer.parseInt(pair.substring(2),16);char[] l={'P','C','B','U'};String code=""+l[(b1>>6)&3]+((b1>>4)&3)+Integer.toHexString(b1&15).toUpperCase(Locale.US)+Integer.toHexString((b2>>4)&15).toUpperCase(Locale.US)+Integer.toHexString(b2&15).toUpperCase(Locale.US);if(!out.contains(code))out.add(code);}catch(Exception ignored){}}return out;}

    private void confirmClear(TextView log){new AlertDialog.Builder(this).setTitle("Clear trouble codes?").setMessage("Mode 04 erases emission-related diagnostic codes and can reset readiness monitors. Only continue if you intend to clear the ECU's stored emission DTC memory.").setNegativeButton("Cancel",null).setPositiveButton("CLEAR",(d,w)->{if(!ensureConnected())return;io.execute(()->{String raw=send("04");handler.post(()->log.setText("Mode 04 response:\n"+raw));});}).show();}

    private void liveData(){clear();title("Live Data","Mode 01 • Real-time engine parameters");
        TextView conn=tv(connected?"● ELM327 connected":"○ Connect ELM327 to read live data",13);conn.setTextColor(connected?GREEN:RED);conn.setPadding(dp(12),dp(5),dp(12),dp(8));content.addView(conn);
        TextView rpm=metric("Engine RPM","-- rpm"),speed=metric("Vehicle Speed","-- km/h"),cool=metric("Coolant Temperature","-- °C"),iat=metric("Intake Air Temperature","-- °C"),thr=metric("Throttle Position","-- %"),load=metric("Engine Load","-- %"),st=metric("Short Term Fuel Trim B1","-- %"),lt=metric("Long Term Fuel Trim B1","-- %");
        LinearLayout grid=column(); TextView[] vals={rpm,speed,cool,iat,thr,load,st,lt};String[] names={"RPM","Speed","Coolant","IAT","Throttle","Load","STFT","LTFT"}; for(int i=0;i<vals.length;i+=2){LinearLayout r=row();for(int j=0;j<2;j++){int k=i+j;LinearLayout c=column();c.setPadding(dp(12),dp(8),dp(12),dp(8));c.setBackground(bg(PANEL,14));TextView n=tv(names[k],11);n.setTextColor(MUTED);c.addView(n,new LinearLayout.LayoutParams(-1,dp(22)));c.addView(vals[k],new LinearLayout.LayoutParams(-1,dp(34)));r.addView(c,new LinearLayout.LayoutParams(0,dp(72),1));if(j==0)((ViewGroup.MarginLayoutParams)c.getLayoutParams()).rightMargin=dp(5);else((ViewGroup.MarginLayoutParams)c.getLayoutParams()).leftMargin=dp(5);}grid.addView(r,new LinearLayout.LayoutParams(-1,dp(78)));}content.addView(grid);
        TextView graphTitle=tv("Live graph",16);graphTitle.setTypeface(null,1);graphTitle.setPadding(dp(8),dp(8),dp(8),dp(6));content.addView(graphTitle);GraphView graph=new GraphView(this);content.addView(graph,new LinearLayout.LayoutParams(-1,dp(170)));
        LinearLayout controls=row();Button start=btn("Start");Button stop=btn("Stop");Button once=btn("Read Once");controls.addView(start,new LinearLayout.LayoutParams(0,dp(54),1));controls.addView(stop,new LinearLayout.LayoutParams(0,dp(54),1));controls.addView(once,new LinearLayout.LayoutParams(0,dp(54),1));content.addView(controls);TextView log=tv("Raw responses will appear here.",11);log.setTextColor(MUTED);log.setPadding(dp(12),dp(8),dp(12),dp(8));log.setBackground(bg(Color.rgb(11,14,18),14));add(log,150);
        Runnable read=()->readLive(rpm,speed,cool,iat,thr,load,st,lt,graph,log); once.setOnClickListener(v->read.run()); start.setOnClickListener(v->{if(!ensureConnected())return;startLive(read);});stop.setOnClickListener(v->stopLive());
    }
    private TextView metric(String n,String v){TextView t=tv(v,17);t.setTypeface(null,1);t.setTextColor(WHITE);return t;}
    private void readLive(TextView rpm,TextView speed,TextView cool,TextView iat,TextView thr,TextView load,TextView st,TextView lt,GraphView graph,TextView log){if(!ensureConnected())return;io.execute(()->{String a=send("010C"),b=send("010D"),c=send("0105"),d=send("010F"),e=send("0111"),f=send("0104"),g=send("0106"),h=send("0107");float rv=parsePid(a,"010C"),sv=parsePid(b,"010D"),cv=parsePid(c,"0105"),iv=parsePid(d,"010F"),tvv=parsePid(e,"0111"),lv=parsePid(f,"0104"),stv=parseTrim(g,"0106"),ltv=parseTrim(h,"0107");handler.post(()->{rpm.setText(num(rv,"rpm"));speed.setText(num(sv,"km/h"));cool.setText(num(cv,"°C"));iat.setText(num(iv,"°C"));thr.setText(num(tvv,"%"));load.setText(num(lv,"%"));st.setText(num(stv,"%"));lt.setText(num(ltv,"%"));if(!Float.isNaN(rv)){rpmHistory.add(rv);while(rpmHistory.size()>60)rpmHistory.removeFirst();graph.setData(rpmHistory);}log.setText("010C: "+a+"\n010D: "+b+"\n0105: "+c+"\n010F: "+d+"\n0111: "+e+"\n0104: "+f+"\n0106: "+g+"\n0107: "+h);});});}
    private String num(float x,String u){return Float.isNaN(x)?"Unsupported":(Math.round(x*10f)/10f)+" "+u;}
    private float parsePid(String raw,String pid){try{String s=cleanHex(raw);int p=s.indexOf(pid);if(p<0)return Float.NaN;int A=Integer.parseInt(s.substring(p+4,p+6),16);if(pid.equals("010C")){int B=Integer.parseInt(s.substring(p+6,p+8),16);return(A*256+B)/4f;}if(pid.equals("010D"))return A;if(pid.equals("0105")||pid.equals("010F"))return A-40;if(pid.equals("0111")||pid.equals("0104"))return A*100f/255f;}catch(Exception ignored){}return Float.NaN;}
    private float parseTrim(String raw,String pid){try{String s=cleanHex(raw);int p=s.indexOf(pid);if(p<0)return Float.NaN;int A=Integer.parseInt(s.substring(p+4,p+6),16);return A*100f/128f-100f;}catch(Exception e){return Float.NaN;}}

    private void startLive(Runnable read){stopLive();liveRunning=true;read.run();liveTask=new Runnable(){public void run(){if(!liveRunning)return;read.run();handler.postDelayed(this,1200);}};handler.postDelayed(liveTask,1200);}
    private void stopLive(){liveRunning=false;if(liveTask!=null)handler.removeCallbacks(liveTask);liveTask=null;}

    private void engineDiagnostics(){clear();title("Engine Diagnostics","Misfire • Ignition • Engine monitors");TextView intro=tv("Standard OBD-II data only. Manufacturer-specific misfire counters and ignition controls may require enhanced diagnostics.",13);intro.setTextColor(MUTED);intro.setPadding(dp(12),dp(10),dp(12),dp(10));intro.setBackground(bg(PANEL,14));add(intro,86);Button mis=btn("MISFIRE MONITOR");mis.setBackground(bg(RED,16));add(mis,56);Button ign=btn("IGNITION DIAGNOSTICS");add(ign,56);Button scan=btn("SCAN ENGINE CODES");add(scan,56);TextView result=tv("No engine diagnostic test performed.",14);result.setPadding(dp(14),dp(12),dp(14),dp(12));result.setBackground(bg(Color.rgb(11,14,18),14));add(result,280);mis.setOnClickListener(v->{if(!ensureConnected())return;io.execute(()->{String readiness=send("0101"),raw=send("03");List<String> codes=decodeDtc(raw,"43");StringBuilder out=new StringBuilder("MISFIRE MONITOR\n\nStored misfire-related codes: ");int n=0;for(String c:codes)if(c.startsWith("P030")){if(n++>0)out.append(", ");out.append(c);}if(n==0)out.append("None");out.append("\n\nReadiness response: ").append(readiness);handler.post(()->result.setText(out.toString()));});});ign.setOnClickListener(v->{if(!ensureConnected())return;io.execute(()->{String raw=send("03");List<String> codes=decodeDtc(raw,"43");StringBuilder out=new StringBuilder("IGNITION DIAGNOSTICS\n\n");int n=0;for(String c:codes)if(c.startsWith("P03")){out.append(c).append("  ").append(description(c)).append("\n");n++;}if(n==0)out.append("No standard ignition-related DTCs were reported.\n");out.append("\nEngine RPM: ").append(num(parsePid(send("010C"),"010C"),"rpm"));handler.post(()->result.setText(out.toString()));});});scan.setOnClickListener(v->codes());}

    private void freezeFrame(){clear();title("Freeze Frame","Mode 02 • Snapshot captured when a DTC was set");TextView result=tv("Tap below to request the ECU freeze-frame DTC.",15);result.setPadding(dp(14),dp(14),dp(14),dp(14));result.setBackground(bg(PANEL,14));add(result,90);Button read=btn("READ FREEZE FRAME");read.setBackground(bg(RED,16));add(read,56);TextView log=tv("Raw response: --",11);log.setTextColor(MUTED);log.setPadding(dp(12),dp(10),dp(12),dp(10));log.setBackground(bg(Color.rgb(11,14,18),14));add(log,180);read.setOnClickListener(v->{if(!ensureConnected())return;io.execute(()->{String raw=send("0202");List<String> codes=decodeDtc(raw,"4202");handler.post(()->{result.setText(codes.isEmpty()?"No freeze-frame DTC reported.":"Freeze-frame DTC: "+codes.get(0));log.setText("0202 → "+raw);});});});}

    private void o2Sensors(){clear();title("O₂ Sensors","Mode 01 • Oxygen sensor voltage / trim");LinearLayout list=column();content.addView(list);Button read=btn("READ ALL O₂ SENSOR PIDs");read.setBackground(bg(RED,16));add(read,56);TextView log=tv("No test performed.",11);log.setTextColor(MUTED);log.setPadding(dp(12),dp(8),dp(12),dp(8));log.setBackground(bg(Color.rgb(11,14,18),14));add(log,150);read.setOnClickListener(v->{if(!ensureConnected())return;read.setEnabled(false);io.execute(()->{ArrayList<String> rows=new ArrayList<>();StringBuilder raw=new StringBuilder();for(int pid=0x14;pid<=0x1B;pid++){String cmd=String.format(Locale.US,"01%02X",pid);String r=send(cmd);raw.append(cmd).append(": ").append(r).append("\n");String s=cleanHex(r);int p=s.indexOf(cmd);if(p>=0&&s.length()>=p+6){int A=Integer.parseInt(s.substring(p+4,p+6),16);rows.add("Bank/Sensor PID 01"+String.format(Locale.US,"%02X",pid)+"   "+String.format(Locale.US,"%.3f V",A/200f));}}handler.post(()->{list.removeAllViews();if(rows.isEmpty()){TextView x=tv("No supported O₂ sensor PIDs were returned by this ECU.",14);x.setTextColor(MUTED);list.addView(x);}else for(String r:rows){TextView x=tv(r,14);x.setPadding(dp(14),dp(10),dp(14),dp(10));x.setBackground(bg(PANEL,14));list.addView(x,new LinearLayout.LayoutParams(-1,dp(56)));}log.setText(raw.toString());read.setEnabled(true);});});});}

    private void readiness(){clear();title("I/M Readiness","Mode 01 PID 01 • Emissions monitor status");TextView result=tv("Tap Refresh to read readiness monitors.",14);result.setPadding(dp(14),dp(14),dp(14),dp(14));result.setBackground(bg(PANEL,14));add(result,80);Button read=btn("REFRESH READINESS");read.setBackground(bg(RED,16));add(read,56);read.setOnClickListener(v->{if(!ensureConnected())return;io.execute(()->{String raw=send("0101");String s=cleanHex(raw);StringBuilder out=new StringBuilder();try{int p=s.indexOf("4101");if(p>=0){int A=Integer.parseInt(s.substring(p+4,p+6),16),B=Integer.parseInt(s.substring(p+6,p+8),16),C=Integer.parseInt(s.substring(p+8,p+10),16),D=Integer.parseInt(s.substring(p+10,p+12),16);out.append("MIL / Check Engine: ").append((A&0x80)!=0?"ON":"OFF").append("\n");out.append("Stored DTC count: ").append(A&0x7F).append("\n\n");out.append("Continuous monitors\n");out.append("Misfire: ").append(monitorState((B&0x01)!=0,(B&0x10)!=0)).append("\n");out.append("Fuel System: ").append(monitorState((B&0x02)!=0,(B&0x20)!=0)).append("\n");out.append("Comprehensive Components: ").append(monitorState((B&0x04)!=0,(B&0x40)!=0)).append("\n\n");boolean compression=(B&0x08)!=0;out.append("Non-continuous monitors (").append(compression?"compression ignition":"spark ignition").append(")\n");String[] names=compression?new String[]{"EGR/VVT System",null,"Exhaust Gas Sensor",null,"PM Filter","Boost Pressure","NOx/SCR Monitor","NMHC Catalyst"}:new String[]{"EGR System","Oxygen Sensor Heater","Oxygen Sensor","A/C Refrigerant","Secondary Air System","Evaporative System","Heated Catalyst","Catalyst"};for(int i=0;i<8;i++){if(names[i]==null)continue;int mask=1<<i;out.append(names[i]).append(": ").append(monitorState((C&mask)!=0,(D&mask)!=0)).append("\n");}}}catch(Exception ignored){}if(out.length()==0)out.append("ECU did not return a supported 0101 readiness response.\n\nRaw: ").append(raw);handler.post(()->result.setText(out.toString()));});});}
    private String monitorState(boolean supported,boolean incomplete){return !supported?"Not supported":(incomplete?"Incomplete / not ready":"Complete / ready");}

    private void vehicleInfo(){clear();title("Vehicle Info","VIN • Protocol • Calibration identifiers");TextView info=tv("Reading vehicle information…",14);info.setPadding(dp(14),dp(14),dp(14),dp(14));info.setBackground(bg(PANEL,14));add(info,260);Button read=btn("READ VEHICLE INFORMATION");read.setBackground(bg(RED,16));add(read,56);read.setOnClickListener(v->{if(!ensureConnected())return;io.execute(()->{String vin=decodeAscii(send("0902"),"4902");String cal=decodeAscii(send("0904"),"4904");String cvn=decodeAscii(send("0906"),"4906");String proto=send("ATDPN");handler.post(()->info.setText("VIN\n"+(vin.isEmpty()?"Unsupported":vin)+"\n\nCalibration ID\n"+(cal.isEmpty()?"Unsupported":cal)+"\n\nCVN\n"+(cvn.isEmpty()?"Unsupported":cvn)+"\n\nProtocol\n"+proto));});});}
    private String decodeAscii(String raw,String positive){String h=cleanHex(raw);int p=h.indexOf(positive);if(p<0)return "";StringBuilder s=new StringBuilder();for(int i=p+positive.length();i+2<=h.length();i+=2){String b=h.substring(i,i+2);try{int v=Integer.parseInt(b,16);if(v>=32&&v<=126)s.append((char)v);}catch(Exception ignored){}}return s.toString().trim();}

    private void connectionScreen(){clear();title("Connection","Bluetooth Classic ELM327");TextView x=tv(connected?"● CONNECTED\nELM327 communication channel is active.":"○ DISCONNECTED\nPair the adapter in Android Bluetooth settings first.",15);x.setTextColor(connected?GREEN:MUTED);x.setPadding(dp(16),dp(16),dp(16),dp(16));x.setBackground(bg(PANEL,14));add(x,100);Button b=btn(connected?"DISCONNECT":"SCAN / SELECT PAIRED ELM327");b.setBackground(bg(connected?Color.rgb(80,40,40):RED,16));add(b,56);Button test=btn("TEST ADAPTER (ATZ / ATI / ATSP0)");add(test,56);TextView log=tv("Adapter test log…",11);log.setTextColor(MUTED);log.setPadding(dp(12),dp(10),dp(12),dp(10));log.setBackground(bg(Color.rgb(11,14,18),14));add(log,190);b.setOnClickListener(v->{if(connected)disconnect();else connectFlow();});test.setOnClickListener(v->{if(!ensureConnected())return;io.execute(()->{String a=send("ATI"),b1=send("ATSP0"),c=send("ATDP");handler.post(()->log.setText("ATI: "+a+"\nATSP0: "+b1+"\nATDP: "+c));});});}

    private void more(){
        clear();
        title("More","Advanced tools");

        String[][] items={
            {"Custom PIDs","Create saved PID commands","⚙"},
            {"About Ibrahim's Auto","OBD-II diagnostic information","ⓘ"},
            {"Settings","Units, sound, appearance","⚙"}
        };

        for(int i=0;i<items.length;i++){
            final int index=i;
            View c=card(
                items[index][0],
                items[index][1],
                items[index][2],
                () -> {
                    if(index==0) customPids();
                    else if(index==1) about();
                    else settings();
                }
            );
            content.addView(c,new LinearLayout.LayoutParams(-1,dp(78)));
            margin(c,8,6,8,6);
        }
    }
    private void settings(){clear();title("Settings","Ibrahims Auto preferences");addSetting("Units","Metric / km/h / °C");addSetting("Theme","Dark");addSetting("Connection","Bluetooth Classic ELM327");addSetting("Sound","On");Button p=btn("CUSTOM PIDs");add(p,56);Button a=btn("ABOUT");add(a,56);p.setOnClickListener(v->customPids());a.setOnClickListener(v->about());}
    private void addSetting(String a,String b){LinearLayout r=row();r.setPadding(dp(14),0,dp(14),0);r.setBackground(bg(PANEL,12));TextView l=tv(a,14);l.setTypeface(null,1);TextView v=tv(b,12);v.setTextColor(MUTED);v.setGravity(Gravity.RIGHT);r.addView(l,new LinearLayout.LayoutParams(0,dp(60),1));r.addView(v,new LinearLayout.LayoutParams(dp(210),dp(60)));content.addView(r,new LinearLayout.LayoutParams(-1,dp(62)));}
    private void customPids(){clear();title("Custom PIDs","Saved Mode 01 PID commands");TextView note=tv("Use standard OBD-II PID commands. Example: 0105 = coolant temperature.",12);note.setTextColor(MUTED);note.setPadding(dp(10),dp(6),dp(10),dp(10));content.addView(note);Button add=btn("+ ADD CUSTOM PID");add.setBackground(bg(RED,16));add(add,56);LinearLayout list=column();content.addView(list);refreshCustomPidList(list);add.setOnClickListener(v->addPidDialog(list));}
    private void refreshCustomPidList(LinearLayout list){list.removeAllViews();Set<String> keys=prefs.getStringSet("pids",new HashSet<>());if(keys.isEmpty()){TextView x=tv("No custom PIDs yet.",14);x.setTextColor(MUTED);list.addView(x);return;}for(String key:keys){String[] z=key.split("\\|",-1);LinearLayout r=row();r.setPadding(dp(12),dp(4),dp(12),dp(4));r.setBackground(bg(PANEL,14));TextView x=tv(z[0]+"\nPID "+z[1],14);r.addView(x,new LinearLayout.LayoutParams(0,dp(60),1));Button read=btn("READ");r.addView(read,new LinearLayout.LayoutParams(dp(80),dp(52)));list.addView(r,new LinearLayout.LayoutParams(-1,dp(70)));read.setOnClickListener(v->{if(!ensureConnected())return;io.execute(()->{String raw=send(z[1]);handler.post(()->new AlertDialog.Builder(this).setTitle(z[0]).setMessage(raw).setPositiveButton("OK",null).show());});});}}
    private void addPidDialog(LinearLayout list){LinearLayout form=column();EditText name=new EditText(this);name.setHint("Name e.g. Oil Temperature");name.setTextColor(WHITE);name.setHintTextColor(MUTED);EditText pid=new EditText(this);pid.setHint("PID e.g. 0122");pid.setTextColor(WHITE);pid.setHintTextColor(MUTED);form.addView(name);form.addView(pid);new AlertDialog.Builder(this).setTitle("Add Custom PID").setView(form).setNegativeButton("Cancel",null).setPositiveButton("Save",(d,w)->{String n=name.getText().toString().trim(),p=pid.getText().toString().trim().toUpperCase(Locale.US);if(n.isEmpty()||!p.matches("[0-9A-F]{4}")){Toast.makeText(this,"Enter a name and a 4-digit hex PID.",Toast.LENGTH_SHORT).show();return;}Set<String> s=new HashSet<>(prefs.getStringSet("pids",new HashSet<>()));s.add(n+"|"+p);prefs.edit().putStringSet("pids",s).apply();refreshCustomPidList(list);}).show();}
    private void about(){new AlertDialog.Builder(this).setTitle("Ibrahims Auto").setMessage("Professional OBD-II diagnostic app.\n\nGeneric ELM327 support covers standard OBD-II services. Manufacturer-specific ABS, SRS, body, coding and bidirectional functions require additional vehicle-specific protocols.\n\nVersion 2.1").setPositiveButton("OK",null).show();}

    private void connectFlow(){if(bluetooth==null){Toast.makeText(this,"Bluetooth is not available on this phone.",Toast.LENGTH_LONG).show();return;}if(Build.VERSION.SDK_INT>=31){if(ContextCompat.checkSelfPermission(this,Manifest.permission.BLUETOOTH_CONNECT)!=PackageManager.PERMISSION_GRANTED||ContextCompat.checkSelfPermission(this,Manifest.permission.BLUETOOTH_SCAN)!=PackageManager.PERMISSION_GRANTED){ActivityCompat.requestPermissions(this,new String[]{Manifest.permission.BLUETOOTH_CONNECT,Manifest.permission.BLUETOOTH_SCAN},REQ_BT);return;}}if(!bluetooth.isEnabled()){startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE),101);return;}pairedDevices();}
    @Override public void onRequestPermissionsResult(int rc,String[] p,int[] g){super.onRequestPermissionsResult(rc,p,g);if(rc==REQ_BT&&g.length>=2&&g[0]==PackageManager.PERMISSION_GRANTED&&g[1]==PackageManager.PERMISSION_GRANTED)connectFlow();else if(rc==REQ_BT)Toast.makeText(this,"Nearby devices permission is required.",Toast.LENGTH_LONG).show();}
    private void pairedDevices(){Set<BluetoothDevice> ds=bluetooth.getBondedDevices();ArrayList<BluetoothDevice> list=new ArrayList<>(ds);if(list.isEmpty()){new AlertDialog.Builder(this).setTitle("No paired adapters").setMessage("Pair your ELM327 under Android Settings → Bluetooth, then return here.").setPositiveButton("OK",null).show();return;}String[] names=new String[list.size()];for(int i=0;i<list.size();i++){try{names[i]=(list.get(i).getName()==null?"Unknown ELM327":list.get(i).getName())+"\n"+list.get(i).getAddress();}catch(Exception e){names[i]=list.get(i).getAddress();}}new AlertDialog.Builder(this).setTitle("Select ELM327 adapter").setItems(names,(d,w)->connect(list.get(w))).setNegativeButton("Cancel",null).show();}
    private void connect(BluetoothDevice device){status.setText("● Connecting…");status.setTextColor(Color.YELLOW);io.execute(()->{try{BluetoothSocket s=device.createRfcommSocketToServiceRecord(SPP_UUID);s.connect();socket=s;input=s.getInputStream();output=s.getOutputStream();connected=true;send("ATZ");Thread.sleep(900);send("ATE0");send("ATL0");send("ATS0");send("ATH0");send("ATSP0");send("ATAT1");handler.post(()->{status.setText("● Connected");status.setTextColor(GREEN);Toast.makeText(this,"ELM327 connected successfully.",Toast.LENGTH_SHORT).show();dashboard();});}catch(Exception e){connected=false;handler.post(()->{status.setText("● Disconnected");status.setTextColor(RED);Toast.makeText(this,"Connection failed: "+e.getMessage(),Toast.LENGTH_LONG).show();});}});}
    private String send(String command){if(!connected||output==null||input==null)return "NOT CONNECTED";try{while(input.available()>0)input.read();output.write((command.trim()+"\r").getBytes(StandardCharsets.US_ASCII));output.flush();long end=System.currentTimeMillis()+6500;ByteArrayOutputStream b=new ByteArrayOutputStream();while(System.currentTimeMillis()<end){if(input.available()>0){int x=input.read();if(x<0||x=='>')break;b.write(x);}else Thread.sleep(20);}return b.toString("US-ASCII").replace("\r","\n").replaceAll("\n+","\n").trim();}catch(Exception e){return "ERROR: "+e.getMessage();}}
    private String cleanHex(String raw){return raw.toUpperCase(Locale.US).replaceAll("[^0-9A-F]","");}
    private void disconnect(){stopLive();io.execute(()->{try{if(socket!=null)socket.close();}catch(Exception ignored){}socket=null;input=null;output=null;connected=false;handler.post(()->{status.setText("● Disconnected");status.setTextColor(RED);dashboard();});});}
    @Override protected void onDestroy(){
        stopLive();
        handler.removeCallbacksAndMessages(null);
        try{if(socket!=null)socket.close();}catch(Exception ignored){}
        socket=null;
        input=null;
        output=null;
        connected=false;
        io.shutdownNow();
        super.onDestroy();
    }

    private class GraphView extends View {Paint p=new Paint(3);List<Float> data=new ArrayList<>();GraphView(Context c){super(c);setBackground(bg(Color.rgb(11,14,18),14));}void setData(Collection<Float> d){data=new ArrayList<>(d);invalidate();}protected void onDraw(Canvas c){super.onDraw(c);p.setColor(Color.rgb(45,51,58));p.setStrokeWidth(dp(1));for(int i=1;i<5;i++)c.drawLine(0,getHeight()*i/5f,getWidth(),getHeight()*i/5f,p);if(data.size()<2)return;float min=Collections.min(data),max=Collections.max(data);if(max-min<1){max=min+1;}p.setColor(RED);p.setStrokeWidth(dp(2));Path path=new Path();for(int i=0;i<data.size();i++){float x=i*(getWidth()-dp(16))/(float)Math.max(1,data.size()-1)+dp(8);float y=dp(8)+(max-data.get(i))/(max-min)*(getHeight()-dp(16));if(i==0)path.moveTo(x,y);else path.lineTo(x,y);}c.drawPath(path,p);}}
}
