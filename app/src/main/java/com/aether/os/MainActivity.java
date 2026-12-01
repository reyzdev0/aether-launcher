package com.aether.os;

import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import android.text.*;
import java.text.SimpleDateFormat;
import java.util.*;

public class MainActivity extends Activity {
    private static final int BG = Color.rgb(9,11,20), PANEL = Color.rgb(20,23,38);
    private static final int PANEL2 = Color.rgb(29,32,51), TEXT = Color.rgb(244,245,255);
    private static final int MUTED = Color.rgb(154,160,185), PURPLE = Color.rgb(155,123,255);
    private static final int CYAN = Color.rgb(92,220,235);
    private LinearLayout root, body;
    private String currentPage = "home";
    private boolean darkMode = true;
    private final ArrayList<String> notes = new ArrayList<>();
    private final ArrayList<String> noteTitles = new ArrayList<>();
    private EditText noteEditor;
    private TextView clockText;
    private Handler handler = new Handler();
    private final Runnable clockTick = new Runnable() {
        @Override public void run() {
            if (clockText != null) clockText.setText(new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date()));
            handler.postDelayed(this, 1000);
        }
    };

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        darkMode = getPreferences(0).getBoolean("dark", true);
        loadNotes();
        showHome();
    }

    @Override protected void onDestroy() { handler.removeCallbacks(clockTick); super.onDestroy(); }

    private GradientDrawable bg(int color, int radius, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color); d.setCornerRadius(radius);
        if (stroke != 0) d.setStroke(1, stroke);
        return d;
    }
    private int surface() { return darkMode ? PANEL : Color.WHITE; }
    private int surface2() { return darkMode ? PANEL2 : Color.rgb(239,241,248); }
    private int fg() { return darkMode ? TEXT : Color.rgb(24,27,42); }
    private int muted() { return darkMode ? MUTED : Color.rgb(103,109,130); }

    private void base(String page, String title, boolean back) {
        currentPage = page;
        root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(18), dp(20), dp(12));
        root.setBackgroundColor(darkMode ? BG : Color.rgb(246,247,252));
        setContentView(root);
        LinearLayout header = new LinearLayout(this); header.setGravity(Gravity.CENTER_VERTICAL);
        if (back) {
            TextView b = text("‹", 34, fg()); b.setPadding(0,0,18,0);
            b.setOnClickListener(v -> showHome()); header.addView(b);
        }
        TextView t = text(title, 23, fg()); t.setTypeface(null, Typeface.BOLD);
        header.addView(t, new LinearLayout.LayoutParams(0, dp(42), 1));
        root.addView(header);
        body = new LinearLayout(this); body.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(this); scroll.setFillViewport(true);
        scroll.addView(body); root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
    }

    private TextView text(String s, int size, int color) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color);
        t.setGravity(Gravity.CENTER_VERTICAL); return t;
    }
    private int dp(float v) { return (int)(v * getResources().getDisplayMetrics().density + .5f); }
    private LinearLayout.LayoutParams lp(int w, int h) { return new LinearLayout.LayoutParams(w < 0 ? w : dp(w), h < 0 ? h : dp(h)); }
    private void gap(int h) { View v = new View(this); body.addView(v, lp(1,h)); }
    private void label(String s) {
        TextView t = text(s.toUpperCase(Locale.ROOT), 11, muted()); t.setTypeface(null, Typeface.BOLD);
        t.setLetterSpacing(.12f); body.addView(t, lp(-1,30));
    }
    private void card(View v) {
        v.setBackground(bg(surface(), dp(22), darkMode ? Color.rgb(42,45,66) : Color.rgb(225,228,238)));
        v.setPadding(dp(16),dp(14),dp(16),dp(14));
        LinearLayout.LayoutParams p = lp(-1,-2); p.bottomMargin=dp(12); body.addView(v,p);
    }
    private TextView button(String title, Runnable action) {
        TextView b = text(title, 14, TEXT); b.setGravity(Gravity.CENTER);
        b.setTypeface(null, Typeface.BOLD); b.setPadding(dp(14),0,dp(14),0);
        b.setBackground(bg(PURPLE, dp(16), 0)); b.setOnClickListener(v -> action.run());
        return b;
    }
    private void addRow(String title, String subtitle, String icon, Runnable action) {
        LinearLayout row = new LinearLayout(this); row.setGravity(Gravity.CENTER_VERTICAL);
        TextView ic = text(icon,22,PURPLE); ic.setGravity(Gravity.CENTER);
        ic.setBackground(bg(surface2(),dp(15),0)); row.addView(ic,lp(48,48));
        LinearLayout col = new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL);
        TextView a=text(title,15,fg()); a.setTypeface(null,Typeface.BOLD);
        TextView b=text(subtitle,12,muted());
        col.addView(a); col.addView(b);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0,-2,1); cp.leftMargin=dp(13); row.addView(col,cp);
        TextView arrow=text("›",26,muted()); row.addView(arrow);
        row.setPadding(0,dp(7),0,dp(7)); row.setOnClickListener(v -> action.run());
        body.addView(row,lp(-1,65));
    }

    private void showHome() {
        base("home","AETHER",false);
        LinearLayout hero = new LinearLayout(this); hero.setOrientation(LinearLayout.VERTICAL);
        hero.setPadding(dp(20),dp(20),dp(20),dp(20));
        GradientDrawable heroBackground = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{Color.rgb(75,54,145),Color.rgb(29,89,125),Color.rgb(23,29,52)});
        heroBackground.setCornerRadius(dp(26));
        hero.setBackground(heroBackground);
        TextView over=text("TUESDAY  •  YOUR SPACE",11,Color.rgb(220,218,255)); over.setLetterSpacing(.12f);
        hero.addView(over);
        clockText=text("21:23",52,Color.WHITE); clockText.setTypeface(Typeface.create("sans-serif-light",0));
        hero.addView(clockText); handler.removeCallbacks(clockTick); handler.post(clockTick);
        TextView welcome=text("Everything in its right place.",14,Color.rgb(225,229,255)); hero.addView(welcome);
        LinearLayout.LayoutParams hp=lp(-1,170); hp.bottomMargin=dp(18); body.addView(hero,hp);

        label("Workspace");
        LinearLayout grid = new LinearLayout(this); grid.setOrientation(LinearLayout.VERTICAL);
        String[][] apps={{"Files","▣"},{"Notes","✎"},{"Browser","◎"},{"Gallery","▧"},{"Calculator","＋"},{"Settings","⚙"}};
        for(int r=0;r<3;r++){
            LinearLayout line=new LinearLayout(this); line.setGravity(Gravity.CENTER);
            for(int c=0;c<2;c++){
                String[] a=apps[r*2+c];
                LinearLayout tile=new LinearLayout(this); tile.setOrientation(LinearLayout.VERTICAL); tile.setGravity(Gravity.CENTER);
                tile.setBackground(bg(surface(),dp(20),darkMode?Color.rgb(42,45,66):Color.LTGRAY));
                TextView ic=text(a[1],27,PURPLE); ic.setGravity(Gravity.CENTER);
                TextView name=text(a[0],13,fg()); name.setGravity(Gravity.CENTER); name.setTypeface(null,Typeface.BOLD);
                tile.addView(ic,lp(-1,42)); tile.addView(name);
                LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(0,dp(94),1); tp.setMargins(0,0,dp(10),dp(10));
                line.addView(tile,tp); tile.setOnClickListener(v->openApp(a[0]));
            }
            grid.addView(line);
        }
        body.addView(grid);
        label("Quick access");
        addRow("All applications","Explore your AETHER apps","⌘",()->showDrawer());
        addRow("Control center","Display, preferences and device info","◈",()->showSettings());
        TextView footer=text("AETHER OS  •  VERSION 1.0.0",10,muted()); footer.setGravity(Gravity.CENTER);
        body.addView(footer,lp(-1,38));
    }

    private void showDrawer() {
        base("drawer","Applications",true);
        EditText search=new EditText(this); search.setSingleLine(true); search.setHint("Search applications");
        search.setTextColor(fg()); search.setHintTextColor(muted()); search.setPadding(dp(14),0,dp(14),0);
        search.setBackground(bg(surface2(),dp(16),0)); body.addView(search,lp(-1,50)); gap(12);
        String[] names={"Files","Notes","Browser","Gallery","Calculator","Clock","Calendar","Music","Settings","AETHER Store","System Monitor"};
        LinearLayout list=new LinearLayout(this); list.setOrientation(LinearLayout.VERTICAL); body.addView(list);
        Runnable refresh=()->{
            list.removeAllViews(); String q=search.getText().toString().toLowerCase(Locale.ROOT);
            for(String n:names) if(n.toLowerCase(Locale.ROOT).contains(q)) {
                addRowTo(list,n,"Open "+n,"✦",()->openApp(n));
            }
        };
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){} public void onTextChanged(CharSequence s,int st,int before,int count){refresh.run();} public void afterTextChanged(Editable e){}});
        refresh.run();
    }
    private void addRowTo(LinearLayout parent,String title,String sub,String icon,Runnable action) {
        LinearLayout row=new LinearLayout(this); row.setGravity(Gravity.CENTER_VERTICAL);
        TextView ic=text(icon,22,PURPLE); ic.setGravity(Gravity.CENTER); ic.setBackground(bg(surface2(),dp(14),0)); row.addView(ic,lp(46,46));
        LinearLayout col=new LinearLayout(this); col.setOrientation(1); TextView a=text(title,15,fg()); a.setTypeface(null,1); col.addView(a); col.addView(text(sub,12,muted()));
        LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,-2,1); cp.leftMargin=dp(12); row.addView(col,cp);
        row.setPadding(0,dp(7),0,dp(7)); row.setOnClickListener(v->action.run()); parent.addView(row,lp(-1,62));
    }

    private void openApp(String name) {
        switch(name) {
            case "Files": openFiles(); break;
            case "Notes": showNotes(); break;
            case "Settings": showSettings(); break;
            case "Calculator": showCalculator(); break;
            case "Clock": showClock(); break;
            case "Gallery": pickDocument("image/*"); break;
            case "Browser": showBrowser(); break;
            case "Calendar": openCalendar(); break;
            case "Music": pickDocument("audio/*"); break;
            case "AETHER Store": showStore(); break;
            case "System Monitor": showMonitor(); break;
            default: showDrawer();
        }
    }

    private void openFiles() {
        base("files","AETHER Files",true);
        TextView info=text("Browse files using Android's secure document picker.",14,muted()); body.addView(info,lp(-1,55));
        card(button("OPEN FILE PICKER",()->pickDocument("*/*")));
        addRow("Images","Browse image files","▧",()->pickDocument("image/*"));
        addRow("Documents","PDF, text and other documents","▤",()->pickDocument("application/*"));
        addRow("Audio","Music and audio files","♫",()->pickDocument("audio/*"));
        addRow("Downloads","Open Android downloads","↓",()->{
            try { startActivity(new Intent(Intent.ACTION_VIEW,android.provider.DocumentsContract.buildRootsUri("com.android.providers.downloads.documents"))); }
            catch(Exception e){pickDocument("*/*");}
        });
    }
    private void pickDocument(String type) {
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT); i.setType(type); i.addCategory(Intent.CATEGORY_OPENABLE);
        try { startActivity(i); } catch(Exception e) { toast("No compatible file picker found"); }
    }

    private void showNotes() {
        base("notes","AETHER Notes",true);
        label("Create a note");
        EditText title=new EditText(this); title.setSingleLine(true); title.setHint("Note title"); title.setTextColor(fg()); title.setHintTextColor(muted()); title.setBackground(bg(surface2(),dp(14),0)); title.setPadding(dp(14),0,dp(14),0);
        body.addView(title,lp(-1,50));
        noteEditor=new EditText(this); noteEditor.setGravity(Gravity.TOP); noteEditor.setMinLines(5); noteEditor.setTextColor(fg()); noteEditor.setHintTextColor(muted()); noteEditor.setHint("Write something...");
        noteEditor.setPadding(dp(14),dp(14),dp(14),dp(14)); noteEditor.setBackground(bg(surface2(),dp(16),0));
        LinearLayout.LayoutParams ep=lp(-1,145); ep.topMargin=dp(10); body.addView(noteEditor,ep);
        TextView save=button("SAVE NOTE",()->{
            String content=noteEditor.getText().toString().trim(), t=title.getText().toString().trim();
            if(content.isEmpty()){toast("Write something first");return;}
            if(t.isEmpty())t="Untitled note";
            noteTitles.add(t); notes.add(content); persistNotes(); toast("Note saved"); showNotes();
        });
        LinearLayout.LayoutParams bp=lp(-1,48); bp.topMargin=dp(10); body.addView(save,bp);
        gap(18); label("Saved notes");
        for(int i=noteTitles.size()-1;i>=0;i--){
            final int index=i; addRow(noteTitles.get(i),notes.get(i),"✎",()->{
                title.setText(noteTitles.get(index)); noteEditor.setText(notes.get(index));
                new AlertDialog.Builder(this).setTitle(noteTitles.get(index)).setMessage(notes.get(index))
                    .setPositiveButton("Close",null).setNeutralButton("Delete",(d,w)->{noteTitles.remove(index);notes.remove(index);persistNotes();showNotes();}).show();
            });
        }
    }
    private void loadNotes() {
        int count=getPreferences(0).getInt("note_count",0);
        for(int i=0;i<count;i++){noteTitles.add(getPreferences(0).getString("title"+i,"Untitled"));notes.add(getPreferences(0).getString("note"+i,""));}
    }
    private void persistNotes() {
        android.content.SharedPreferences.Editor e=getPreferences(0).edit().putInt("note_count",notes.size());
        for(int i=0;i<notes.size();i++)e.putString("title"+i,noteTitles.get(i)).putString("note"+i,notes.get(i));
        e.apply();
    }

    private void showSettings() {
        base("settings","Settings",true);
        label("Personalization");
        addRow("Appearance",darkMode?"Dark theme enabled":"Light theme enabled","◐",()->{
            darkMode=!darkMode; getPreferences(0).edit().putBoolean("dark",darkMode).apply(); showSettings();
        });
        addRow("Wallpaper","AETHER gradient wallpaper","▧",()->new AlertDialog.Builder(this).setTitle("Wallpaper").setMessage("AETHER's signature gradient wallpaper is active.").setPositiveButton("OK",null).show());
        addRow("Accent color","Electric purple","✦",()->new AlertDialog.Builder(this).setTitle("Accent color").setItems(new String[]{"Electric Purple","Cyan"},(d,w)->toast(w==0?"Purple accent selected":"Cyan accent selected")).show());
        gap(10); label("System");
        addRow("About AETHER OS","Version 1.0.0 • Android application","ⓘ",()->{
            new AlertDialog.Builder(this).setTitle("AETHER OS").setMessage("AETHER OS 1.0.0\nA modern mobile operating-system experience running as an Android app.\n\nBuilt with Java.").setPositiveButton("OK",null).show();
        });
        addRow("Device information","Android version and device model","▣",()->{
            String msg="Device: "+Build.MANUFACTURER+" "+Build.MODEL+"\nAndroid: "+Build.VERSION.RELEASE+"\nSDK: "+Build.VERSION.SDK_INT;
            new AlertDialog.Builder(this).setTitle("Device information").setMessage(msg).setPositiveButton("OK",null).show();
        });
        addRow("Storage","App data and saved notes","▤",()->toast("Notes are stored locally on this device."));
        gap(16); label("About");
        TextView disclaimer=text("AETHER OS is a launcher-style experience inside Android. It does not replace the Android operating system.",12,muted());
        disclaimer.setPadding(dp(14),dp(12),dp(14),dp(12)); disclaimer.setBackground(bg(surface(),dp(16),0)); body.addView(disclaimer);
    }

    private void showCalculator() {
        base("calculator","Calculator",true);
        EditText display=new EditText(this); display.setText("0"); display.setTextSize(32); display.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
        display.setTextColor(fg()); display.setSingleLine(true); display.setBackground(bg(surface2(),dp(18),0)); display.setPadding(dp(14),0,dp(14),0);
        body.addView(display,lp(-1,82)); gap(12);
        String[][] keys={{"7","8","9","÷"},{"4","5","6","×"},{"1","2","3","−"},{"C","0","=","+"}};
        final StringBuilder expr=new StringBuilder();
        for(String[] row:keys){
            LinearLayout line=new LinearLayout(this);
            for(String key:row){
                TextView b=text(key,22,key.equals("=")?Color.WHITE:PURPLE); b.setGravity(Gravity.CENTER); b.setBackground(bg(key.equals("=")?PURPLE:surface(),dp(17),0));
                LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(66),1); p.setMargins(dp(3),dp(4),dp(3),dp(4)); line.addView(b,p);
                b.setOnClickListener(v->{
                    if(key.equals("C")){expr.setLength(0);display.setText("0");}
                    else if(key.equals("=")){
                        try { double val=eval(expr.toString()); display.setText(String.valueOf(val)); expr.setLength(0); expr.append(val); }
                        catch(Exception ex){display.setText("Error");expr.setLength(0);}
                    } else {expr.append(key.equals("×")?"*":key.equals("÷")?"/":key.equals("−")?"-":key);display.setText(expr.toString());}
                });
            } body.addView(line);
        }
    }
    private double eval(String s) {
        // Small recursive-descent evaluator: + - * / and parentheses.
        class Parser {
            int p=0; String x=s.replace(" ","");
            double expression(){double v=term();while(p<x.length()){char c=x.charAt(p);if(c!='+'&&c!='-')break;p++;double n=term();v=c=='+'?v+n:v-n;}return v;}
            double term(){double v=factor();while(p<x.length()){char c=x.charAt(p);if(c!='*'&&c!='/')break;p++;double n=factor();v=c=='*'?v*n:v/n;}return v;}
            double factor(){if(p<x.length()&&x.charAt(p)=='-'){p++;return -factor();} if(p<x.length()&&x.charAt(p)=='('){p++;double v=expression();if(p<x.length()&&x.charAt(p)==')')p++;return v;}int st=p;while(p<x.length()&&(Character.isDigit(x.charAt(p))||x.charAt(p)=='.'))p++;if(st==p)throw new RuntimeException();return Double.parseDouble(x.substring(st,p));}
        }
        Parser p=new Parser(); double result=p.expression(); if(p.p!=p.x.length()||!Double.isFinite(result))throw new RuntimeException(); return result;
    }

    private void showClock() {
        base("clock","AETHER Clock",true);
        TextView time=text(new SimpleDateFormat("HH:mm:ss",Locale.getDefault()).format(new Date()),48,fg());
        time.setGravity(Gravity.CENTER); body.addView(time,lp(-1,150));
        TextView date=text(new SimpleDateFormat("EEEE, dd MMMM yyyy",Locale.getDefault()).format(new Date()),15,muted()); date.setGravity(Gravity.CENTER); body.addView(date);
        gap(25); addRow("Alarm","Use your device's clock app for alarms","◷",()->{
            try{startActivity(new Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS));}catch(Exception e){toast("Clock app unavailable");}
        });
        addRow("Stopwatch","Open Android clock stopwatch","⏱",()->{
            try{startActivity(new Intent(android.provider.AlarmClock.ACTION_SHOW_TIMERS));}catch(Exception e){toast("Clock app unavailable");}
        });
    }
    private void showBrowser() {
        base("browser","AETHER Browser",true);
        TextView info=text("Search the web with your preferred browser.",14,muted()); body.addView(info,lp(-1,55));
        EditText url=new EditText(this); url.setSingleLine(true); url.setHint("Enter a website or search"); url.setTextColor(fg()); url.setHintTextColor(muted()); url.setBackground(bg(surface2(),dp(16),0)); url.setPadding(dp(14),0,dp(14),0);
        body.addView(url,lp(-1,52)); gap(10);
        card(button("OPEN WEBSITE",()->{
            String q=url.getText().toString().trim(); if(q.isEmpty())return;
            if(!q.contains("."))q="https://www.google.com/search?q="+Uri.encode(q);
            else if(!q.startsWith("http://")&&!q.startsWith("https://"))q="https://"+q;
            try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(q)));}catch(Exception e){toast("No browser installed");}
        }));
        addRow("Open Google","Search the web","◎",()->startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://www.google.com"))));
        addRow("Open YouTube","Watch videos","▶",()->startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://www.youtube.com"))));
    }
    private void openCalendar() {
        try{startActivity(new Intent(Intent.ACTION_VIEW).setData(android.provider.CalendarContract.CONTENT_URI));}
        catch(Exception e){toast("No calendar app available");}
    }
    private void showStore() {
        base("store","AETHER Store",true);
        TextView intro=text("Discover apps for your workspace. Store listings are demo content.",13,muted()); body.addView(intro,lp(-1,60));
        addRow("Focus","Productivity • Featured","✦",()->toast("Coming soon"));
        addRow("Orbit Weather","Weather • Featured","☼",()->toast("Coming soon"));
        addRow("Pixel Studio","Creative • Featured","▧",()->toast("Coming soon"));
    }
    private void showMonitor() {
        base("monitor","System Monitor",true);
        label("Device overview");
        addRow("Manufacturer",Build.MANUFACTURER,"▣",()->{});
        addRow("Model",Build.MODEL,"▣",()->{});
        addRow("Android version",Build.VERSION.RELEASE,"◈",()->{});
        addRow("SDK level",String.valueOf(Build.VERSION.SDK_INT),"⌘",()->{});
        ActivityManager am=(ActivityManager)getSystemService(ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo mi=new ActivityManager.MemoryInfo(); am.getMemoryInfo(mi);
        addRow("Available memory",String.format(Locale.getDefault(),"%.1f GB",mi.availMem/1073741824.0),"▤",()->{});
        addRow("Battery","Open Android battery settings","ϟ",()->{
            try{startActivity(new Intent(Intent.ACTION_POWER_USAGE_SUMMARY));}catch(Exception e){toast("Battery settings unavailable");}
        });
    }
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    @Override public void onBackPressed() {
        if(!currentPage.equals("home")) showHome(); else super.onBackPressed();
    }
}
