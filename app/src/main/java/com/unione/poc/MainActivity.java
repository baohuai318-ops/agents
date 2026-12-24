package com.unione.poc;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.graphics.Color;
import android.net.Uri;
import android.webkit.*;
import android.view.View;
import android.widget.*;
import android.content.SharedPreferences;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class MainActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private LinearLayout root, home, controls;
    private FrameLayout portal;
    private TextView summary, status, address;
    private String extractor;
    private boolean active, consent, syncing;
    private int shown = -1, source = 0, epoch = 0, attempts = 0;
    private String courseName = "";
    private boolean menuOpened;
    private boolean awaitingPage, startedPage;
    private int courseTotal, courseRead;
    private final ArrayList<String> skippedCourses = new ArrayList<>();
    private final ArrayDeque<JSONObject> queue = new ArrayDeque<>();
    private final Set<String> seen = new HashSet<>();
    private JSONArray buffer = new JSONArray();
    private final WebView[] views = new WebView[2];
    private final String[] names = {"学习通", "一网畅学"};
    private final String[] urls = {"https://i.chaoxing.com/base", "https://1906.usst.edu.cn/user/index#/"};
    private final String[] starts = {"https://i.chaoxing.com/base", "https://1906.usst.edu.cn/user/index#/"};
    // This runnable only reads while foregrounded and enabled.
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (active && consent && shown < 0 && !syncing) startSync();
            if (active) handler.postDelayed(this, 5 * 60 * 1000L);
        }
    };

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = getSharedPreferences("local_tasks", MODE_PRIVATE);
        consent = prefs.getBoolean("enabled", false);
        try (InputStream in = getAssets().open("extract.js")) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] bytes = new byte[4096]; int n;
            while ((n = in.read(bytes)) != -1) b.write(bytes, 0, n);
            extractor = b.toString("UTF-8");
        } catch (IOException e) { extractor = null; }
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(14), dp(22), dp(14), dp(12));
        root.setBackgroundColor(Color.rgb(247,249,247));
        setContentView(root);
        TextView title = label("UniOne · 登录验证 0.2", 24);
        title.setTextColor(Color.rgb(20,70,58)); root.addView(title);
        controls = new LinearLayout(this); root.addView(controls);
        addButton(controls, "学习通登录", () -> showPortal(0));
        addButton(controls, "一网畅学登录", () -> showPortal(1));
        addButton(controls, "任务首页", () -> showHome(true));
        status = label("", 13); root.addView(status);
        address = label("", 12); root.addView(address);
        portal = new FrameLayout(this);
        home = new LinearLayout(this); home.setOrientation(LinearLayout.VERTICAL);
        Switch enable = new Switch(this);
        enable.setText("启用本地只读同步（已确认平台允许）");
        enable.setChecked(consent);
        enable.setOnCheckedChangeListener((b,c) -> {
            consent=c; prefs.edit().putBoolean("enabled",c).apply();
            if(c && shown<0) startSync(); else if(!c) stopSync("已关闭自动同步");
        });
        home.addView(enable);
        addButton(home, "立即同步", () -> { if(consent) startSync(); else status.setText("确认平台允许后开启上方开关。"); });
        summary = label("", 16);
        ScrollView scroll=new ScrollView(this); scroll.addView(summary);
        home.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        root.addView(home,new LinearLayout.LayoutParams(-1,0,1));
        root.addView(portal,new LinearLayout.LayoutParams(-1,0,1));
        for(int i=0;i<2;i++) views[i]=makeWeb(i);
        showHome(false);
    }
    private TextView label(String s,int sp){TextView t=new TextView(this);t.setText(s);t.setTextSize(sp);t.setPadding(dp(4),dp(7),dp(4),dp(7));return t;}
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private void addButton(LinearLayout p,String s,Runnable click) {
        Button b=new Button(this); b.setText(s);b.setAllCaps(false);b.setOnClickListener(v->click.run());
        if(p.getOrientation()==LinearLayout.HORIZONTAL) p.addView(b,new LinearLayout.LayoutParams(0,-2,1)); else p.addView(b);
    }
    private boolean allowed(String url) {
        return LoginRoutes.allowed(url);
    }
    private WebView makeWeb(final int which) {
        WebView v=new WebView(this); WebSettings s=v.getSettings();
        s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);
        s.setUseWideViewPort(true);s.setLoadWithOverviewMode(true);
        s.setSupportZoom(true);s.setBuiltInZoomControls(true);s.setDisplayZoomControls(false);
        s.setAllowFileAccess(false);s.setAllowContentAccess(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setSupportMultipleWindows(false);
        CookieManager.getInstance().setAcceptCookie(true);
        v.setWebChromeClient(new WebChromeClient());
        v.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView w,WebResourceRequest r) {
                String url=r.getUrl().toString();
                String secure=LoginRoutes.httpsUpgrade(url,r.getMethod(),r.isForMainFrame());
                if(secure!=null){
                    status.setText("正在使用官方 HTTPS 认证入口");
                    w.loadUrl(secure);return true;
                }
                if(!allowed(url)){
                    if(r.isForMainFrame()){
                        String reason="认证跳转未获支持："+LoginRoutes.safeOrigin(url);
                        status.setText(reason+"。请使用平台支持的登录方式。");
                        if(syncing&&which==source){int ticket=epoch;handler.post(()->{if(syncing&&epoch==ticket)failCurrent(reason);});}
                    }
                    return true;
                }
                return false;
            }
            @Override public void onPageFinished(WebView w,String url){
                CookieManager.getInstance().flush();
                if(shown==which) address.setText(Uri.parse(url).getHost());
                if(syncing && which==source && (!awaitingPage||startedPage) && url.equals(w.getUrl())){
                    awaitingPage=false;scheduleRead(epoch);
                }
            }
            @Override public void onPageStarted(WebView w,String url,android.graphics.Bitmap favicon){
                if(!allowed(url)){w.stopLoading();status.setText("已停止非官方或非 HTTPS 页面："+LoginRoutes.safeOrigin(url));return;}
                if(syncing&&which==source)startedPage=true;
            }
            @Override public void onReceivedError(WebView w,WebResourceRequest req,WebResourceError e){
                if(req.isForMainFrame()){
                    String reason="页面加载失败（"+e.getErrorCode()+"）："+LoginRoutes.safeOrigin(req.getUrl().toString());
                    if(syncing&&which==source) failCurrent(reason);
                    else if(shown==which) status.setText(reason);
                }
            }
        });
        return v;
    }
    private void showPortal(int n) {
        stopSync("请在官方页面登录；完成后返回任务首页");
        shown=n;home.setVisibility(View.GONE);portal.setVisibility(View.VISIBLE);
        portal.removeAllViews();portal.addView(views[n],new FrameLayout.LayoutParams(-1,-1));
        // An explicit login button restarts the official entry, rather than trapping the user on a failed redirect.
        views[n].loadUrl(urls[n]);
    }
    private void showHome(boolean sync) {
        shown=-1;home.setVisibility(View.VISIBLE);portal.removeAllViews();portal.setVisibility(View.GONE);address.setText("");
        render();if(sync && consent) startSync();
    }
    private void startSync() {
        if(!active||shown>=0||syncing||!consent)return;
        if(extractor==null){status.setText("读取脚本不可用");return;}
        syncing=true;source=0;beginSource();
    }
    private void beginSource(){
        queue.clear();seen.clear();buffer=new JSONArray();courseName="";menuOpened=false;
        courseTotal=0;courseRead=0;skippedCourses.clear();
        portal.removeAllViews();portal.setVisibility(View.VISIBLE);
        portal.addView(views[source],new FrameLayout.LayoutParams(-1,-1));
        status.setText("正在同步 "+names[source]);
        navigate(starts[source]);
    }
    private void navigate(String url){
        if(!allowed(url)){failCurrent("不支持的地址");return;}
        int token=++epoch;attempts=0;
        awaitingPage=true;startedPage=false;
        views[source].stopLoading();
        views[source].loadUrl(url);
        handler.postDelayed(()->{ if(syncing && epoch==token && awaitingPage) failCurrent("页面导航超时"); },25000);
    }
    private void scheduleRead(int token){
        handler.postDelayed(()->{if(syncing&&epoch==token)read(token);},1200);
    }
    private void read(int token) {
        if(!active||!syncing||shown>=0||token!=epoch||awaitingPage)return;
        WebView w=views[source];
        if(!allowed(w.getUrl())){failCurrent("认证或页面不可用");return;}
        // Serialize each attempt; a late callback cannot update a newer page.
        int round=++epoch;
        w.evaluateJavascript(extractor, raw->{
            if(!active||!syncing||round!=epoch)return;
            try {
                Object unpack=new JSONTokener(raw).nextValue();
                JSONObject data=new JSONObject((String)unpack);
                handle(data);
            } catch(Exception e){ retry("网页读取失败"); }
        });
        handler.postDelayed(()->{if(syncing&&epoch==round){++epoch;retry("读取超时");}},8000);
    }
    private void retry(String reason){
        if(++attempts>=8) {failCurrent(reason);return;}
        scheduleRead(epoch);
    }
    private void failCurrent(String reason){
        if(source==0&&!courseName.isEmpty()){
            skippedCourses.add(courseName+"（"+reason+"）");
            nextCourse();
        }else finishSource(false,reason);
    }
    private void handle(JSONObject d) throws JSONException{
        String kind=d.optString("kind");
        if("login".equals(kind)){finishSource(false,"需重新登录");return;}
        if("frame".equals(kind)){
            String link=d.optString("frame");
            if(!seen.add(link)){retry("未识别页面");return;}
            navigate(link);return;
        }
        if(source==0&&"courses".equals(kind)&&courseName.isEmpty()){
            JSONArray a=d.optJSONArray("courses");
            if(a!=null)for(int i=0;i<a.length();i++)queue.add(a.getJSONObject(i));
            courseTotal=queue.size();
            nextCourse();return;
        }
        if(source==0&&"course".equals(kind)&&!menuOpened){
            menuOpened=true; attempts=0;
            int ticket=++epoch; WebView w=views[source];
            w.evaluateJavascript("(()=>{let a=[...document.querySelectorAll('a')].filter(x=>x.getClientRects().length&&x.innerText.trim()==='作业');if(a.length===1){a[0].click();return true}return false})()",raw->{
                if(syncing&&epoch==ticket)scheduleRead(ticket);
            }); return;
        }
        if((source==0&&"work".equals(kind))||(source==1&&"dashboard".equals(kind))){
            JSONArray rows=d.optJSONArray("rows");
            if(rows==null||rows.length()==0){retry("未识别任务，保留旧记录");return;}
            for(int i=0;i<rows.length();i++){
                JSONObject item=rows.getJSONObject(i);
                item.put("course",courseName);buffer.put(item);
            }
            if(source==0){courseRead++;nextCourse();}else finishSource(true,"已读取可见待办");return;
        }
        retry("未识别任务页面，可能需要登录或调整适配");
    }
    private void nextCourse(){
        JSONObject c=queue.poll();
        if(c==null){
            boolean complete=courseTotal>0&&courseRead==courseTotal&&skippedCourses.isEmpty();
            String msg="已识别 "+courseRead+"/"+courseTotal+" 门课程";
            if(!skippedCourses.isEmpty())msg+="；未覆盖："+android.text.TextUtils.join("、",skippedCourses);
            finishSource(complete,msg);return;
        }
        courseName=c.optString("name");menuOpened=false;
        navigate(c.optString("href"));
    }
    private void finishSource(boolean ok,String msg){
        if(!syncing)return;
        SharedPreferences.Editor edit=prefs.edit().putString("result_"+source,msg);
        if(ok){
            edit.putString("tasks_"+source,buffer.toString()).putLong("time_"+source,System.currentTimeMillis());
            edit.remove("partial_"+source).remove("partial_time_"+source);
        }else if(buffer.length()>0){
            edit.putString("partial_"+source,buffer.toString()).putLong("partial_time_"+source,System.currentTimeMillis());
        }else{
            edit.remove("partial_"+source).remove("partial_time_"+source);
        }
        edit.apply();
        if(source==0){source=1;beginSource();}
        else {syncing=false;epoch++;portal.removeAllViews();portal.setVisibility(View.GONE);status.setText("本轮结束，请核对每个平台的更新时间");render();}
    }
    private void render(){
        StringBuilder out=new StringBuilder();
        for(int k=0;k<2;k++){
            out.append(names[k]).append("\n");
            long time=prefs.getLong("time_"+k,0);
            out.append("本轮：").append(prefs.getString("result_"+k,"未验证")).append("\n");
            long partialTime=prefs.getLong("partial_time_"+k,0);
            if(partialTime!=0){
                out.append("本轮部分记录（未覆盖所有课程）：\n");
                appendRows(out,prefs.getString("partial_"+k,"[]"));
            }
            out.append(time==0?"尚无成功同步记录":"上次成功读取："+new java.text.SimpleDateFormat("MM-dd HH:mm",Locale.CHINA).format(new Date(time))).append("\n");
            appendRows(out,prefs.getString("tasks_"+k,"[]"));
            out.append("\n────────────\n");
        }
        out.append("列表仅包含识别成功的可见任务，仍需核对官方平台。");
        summary.setText(out);
    }
    private void appendRows(StringBuilder out,String stored){
            try{
                JSONArray a=new JSONArray(stored);
                for(int i=0;i<a.length();i++){
                    JSONObject r=a.getJSONObject(i);
                    out.append("\n").append(r.optString("course")).append("  ").append(r.optString("title")).append("\n").append(r.optString("state")).append("  ").append(r.optString("deadline")).append("\n");
                }
            }catch(JSONException ignored){}
    }
    private void stopSync(String why){syncing=false;epoch++;handler.removeCallbacks(tick);if(active)handler.postDelayed(tick,300000);status.setText(why);}
    @Override protected void onResume(){super.onResume();active=true;handler.post(tick);}
    @Override protected void onPause(){active=false;stopSync("已暂停前台同步");CookieManager.getInstance().flush();super.onPause();}
    @Override public void onBackPressed(){if(shown>=0){showHome(true);}else super.onBackPressed();}
    @Override protected void onDestroy(){handler.removeCallbacksAndMessages(null);for(WebView w:views)if(w!=null)w.destroy();super.onDestroy();}
}

