package com.unione.poc;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.graphics.Color;
import android.net.Uri;
import android.webkit.*;
import android.view.View;
import android.view.Gravity;
import android.widget.*;
import android.content.SharedPreferences;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class MainActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private LinearLayout root, home, controls, page, nav;
    private FrameLayout content;
    private CampusStyle ui;
    private int tab=0;
    private FrameLayout portal;
    private TextView summary, status, address;
    private String extractor;
    private boolean active, consent, syncing;
    private int shown = -1, source = 0, epoch = 0, attempts = 0;
    private String courseName = "";
    private boolean menuOpened;
    private boolean courseEntryOpened;
    private boolean awaitingPage, startedPage;
    private boolean qrSelected;
    private int loginVisit;
    private int courseTotal, courseRead;
    private final ArrayList<String> skippedCourses = new ArrayList<>();
    private final ArrayDeque<JSONObject> queue = new ArrayDeque<>();
    private final Set<String> seen = new HashSet<>();
    private JSONArray buffer = new JSONArray();
    private final WebView[] views = new WebView[2];
    private final String[] names = {"学习通", "一网畅学"};
    private final String[] urls = {"https://i.chaoxing.com/base", "https://1906.usst.edu.cn/course/"};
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
        ui=new CampusStyle(this);
        root=ui.column();root.setBackgroundColor(CampusStyle.BG);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        getWindow().setStatusBarColor(CampusStyle.BG);getWindow().setNavigationBarColor(CampusStyle.PAPER);
        root.setOnApplyWindowInsetsListener((v,insets)->{v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());return insets;});
        setContentView(root);root.requestApplyInsets();
        controls=ui.row();controls.setBackgroundColor(CampusStyle.PAPER);ui.pad(controls,12,8,16,8);
        View back=ui.icon("back",CampusStyle.INK);controls.addView(back,new LinearLayout.LayoutParams(dp(44),dp(44)));ui.click(back,CampusStyle.PAPER,12,0,()->showHome(true));back.setContentDescription("返回");
        LinearLayout portalTitle=ui.column();summary=ui.text("",19,CampusStyle.INK,true);address=ui.text("",12,CampusStyle.MUTED,false);portalTitle.addView(summary);portalTitle.addView(address);controls.addView(portalTitle,new LinearLayout.LayoutParams(0,-2,1));
        TextView reload=ui.button("重新加载",false,()->{if(shown>=0){qrSelected=false;loginVisit++;views[shown].loadUrl(urls[shown]);}});controls.addView(reload);root.addView(controls);controls.setVisibility(View.GONE);
        status=ui.text("",13,CampusStyle.MUTED,false);ui.pad(status,20,8,20,8);root.addView(status);status.setVisibility(View.GONE);
        status.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){} public void onTextChanged(CharSequence s,int st,int b,int c){status.setVisibility(s.length()==0?View.GONE:View.VISIBLE);} public void afterTextChanged(android.text.Editable e){}});
        content=new FrameLayout(this);portal=new FrameLayout(this);content.addView(portal,new FrameLayout.LayoutParams(-1,-1));
        home=ui.column();home.setBackgroundColor(CampusStyle.BG);content.addView(home,new FrameLayout.LayoutParams(-1,-1));root.addView(content,new LinearLayout.LayoutParams(-1,0,1));
        nav=ui.row();nav.setBaselineAligned(false);nav.setBackgroundColor(CampusStyle.PAPER);ui.pad(nav,8,0,8,0);root.addView(nav);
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
                        String reason=LoginRoutes.rejection(url)+"："+LoginRoutes.safeOrigin(url);
                        status.setText("登录暂时无法继续 · "+reason);
                        if(syncing&&which==source){int ticket=epoch;handler.post(()->{if(syncing&&epoch==ticket)failCurrent(reason);});}
                    }
                    return true;
                }
                return false;
            }
            @Override public void onPageFinished(WebView w,String url){
                CookieManager.getInstance().flush();
                if(shown==which){address.setText(Uri.parse(url).getHost());preferQr(w,url,which,loginVisit,0);}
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
    // Select the normal visible QR login control, when the official page supplies one.
    // Never read QR tokens, passwords or cookies into application code.
    private void preferQr(WebView w,String url,int which,int visit,int attempt){
        if(qrSelected||shown!=which||visit!=loginVisit||!allowed(url)||!url.equals(w.getUrl()))return;
        String host=Uri.parse(url).getHost();if(!"passport2.chaoxing.com".equals(host)&&!"ids6.usst.edu.cn".equals(host))return;
        String script="(()=>{const visible=e=>e.getClientRects().length>0&&getComputedStyle(e).visibility!=='hidden';const a=[...document.querySelectorAll('button,a,[role=button],img[alt],img[title],input[type=button],span,div')].filter(e=>visible(e));const names=/^(?:使用学习通APP扫码登录|学习通扫码登录|WeLink扫码登录|扫码登录|二维码登录|扫一扫登录)$/i;const label=e=>(e.getAttribute('aria-label')||e.getAttribute('title')||e.getAttribute('alt')||e.value||e.innerText||'').replace(/\\s/g,'').trim();const candidates=a.filter(e=>names.test(label(e))&&(e.matches('a,button,[role=button],input[type=button]')||e.hasAttribute('onclick')||getComputedStyle(e).cursor==='pointer'));if(!candidates.length)return false;const hit=candidates.find(e=>!candidates.some(x=>x!==e&&e.contains(x)));if(!hit)return false;hit.click();return true})()";
        w.evaluateJavascript(script,r->{if(shown!=which||visit!=loginVisit)return;if("true".equals(r)){qrSelected=true;status.setText("扫码登录：请使用官方应用确认。");}else if(attempt<2)handler.postDelayed(()->preferQr(w,url,which,visit,attempt+1),800);});
    }
    private void showPortal(int n) {
        stopSync("请选择官方页面提供的扫码方式；若没有，可使用账号登录。");
        shown=n;qrSelected=false;loginVisit++;home.setVisibility(View.GONE);portal.setVisibility(View.VISIBLE);nav.setVisibility(View.GONE);controls.setVisibility(View.VISIBLE);
        summary.setText(names[n]+"登录");address.setText("");
        portal.removeAllViews();portal.addView(views[n],new FrameLayout.LayoutParams(-1,-1));
        // An explicit login button restarts the official entry, rather than trapping the user on a failed redirect.
        views[n].loadUrl(urls[n]);
    }
    private void showHome(boolean sync) {
        shown=-1;home.setVisibility(View.VISIBLE);portal.removeAllViews();portal.setVisibility(View.GONE);address.setText("");controls.setVisibility(View.GONE);nav.setVisibility(View.VISIBLE);status.setText("");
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
        courseEntryOpened=false;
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
            // Completing this read invalidates its watchdog before handling the result.
            ++epoch;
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
        if("login".equals(kind)){finishSource(false,"同步页面要求登录，请在 UniOne 内登录该平台");return;}
        if(source==1 && "dashboard-empty".equals(kind)){
            finishSource(true,"平台显示暂无待办");
            return;
        }
        if(source==0 && !courseName.isEmpty() && "work-empty".equals(kind)){
            courseRead++;
            nextCourse();
            return;
        }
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
            navigateByClick(w, ticket, "(()=>{let a=[...document.querySelectorAll('a')].filter(x=>x.getClientRects().length&&x.innerText.trim()==='作业');if(a.length===1){a[0].click();return true}return false})()");
            return;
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
        if(source==0 && courseName.isEmpty() && !courseEntryOpened){
            WebView web=views[0];
            if("i.chaoxing.com".equals(Uri.parse(web.getUrl()).getHost())){
                courseEntryOpened=true;
                int ticket=++epoch;
                navigateByClick(web, ticket, """
                    (() => {
                        const matches = [...document.querySelectorAll('a,button,li,span,div')]
                            .filter(e => e.getClientRects().length && e.innerText?.trim()==='课程');
                        const leaves = matches.filter(e => !matches.some(child => child!==e && e.contains(child)));
                        if (leaves.length !== 1) return false;
                        leaves[0].click();
                        return true;
                    })()
                    """);
                return;
            }
        }
        if(source==0){
            retry(courseName.isEmpty()?"未识别学习通课程列表，保留旧记录":"未识别学习通课程的作业页面，保留旧记录");
        }else{
            retry("未识别一网畅学待办区域，保留旧记录");
        }
    }
    private void navigateByClick(WebView web, int ticket, String script) {
        web.evaluateJavascript(script, ignored -> {
            if (syncing && epoch == ticket) scheduleRead(++epoch);
        });
        handler.postDelayed(() -> {
            if (syncing && epoch == ticket) {
                ++epoch;
                retry("课程页面响应超时，保留旧记录");
            }
        }, 8000);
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
        else {syncing=false;epoch++;portal.removeAllViews();portal.setVisibility(View.GONE);status.setText("");render();}
    }
    private JSONArray rows(String key){try{return new JSONArray(prefs.getString(key,"[]"));}catch(JSONException e){return new JSONArray();}}
    private String lastRead(int k){long time=prefs.getLong("time_"+k,0);return time==0?"尚未成功同步":"上次同步 · "+new java.text.SimpleDateFormat("MM-dd HH:mm",Locale.CHINA).format(new Date(time));}
    private void section(String title){page.addView(ui.text(title,19,CampusStyle.INK,true));ui.space(page,10);}
    private void render(){
        if(shown>=0)return;
        home.removeAllViews();nav.removeAllViews();
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setClipToPadding(false);scroll.setVerticalScrollBarEnabled(false);
        page=ui.column();ui.pad(page,20,18,20,24);int width=getResources().getDisplayMetrics().widthPixels;ScrollView.LayoutParams pageParams=new ScrollView.LayoutParams(Math.min(width,dp(640)),-2,Gravity.CENTER_HORIZONTAL);scroll.addView(page,pageParams);home.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        String[] titles={"我的校园","连接平台","设置"};String[] labels={"首页","连接","设置"};String[] icons={"home","sources","settings"};
        page.addView(ui.text(titles[tab],28,CampusStyle.INK,true));ui.space(page,2);
        if(tab==0) homePage();else if(tab==1) sourcesPage();else settingsPage();
        for(int i=0;i<3;i++){
            final int n=i;FrameLayout item=ui.navItem(labels[i],icons[i],tab==i,()->{tab=n;render();});nav.addView(item,new LinearLayout.LayoutParams(0,dp(64),1));
        }
    }
    private void homePage(){
        page.addView(ui.text(new java.text.SimpleDateFormat("M月d日  EEEE",Locale.CHINA).format(new Date()),14,CampusStyle.MUTED,false));ui.space(page,22);
        int count=0;for(int k=0;k<2;k++)count+=rows("tasks_"+k).length();
        boolean hasSnapshot=prefs.getLong("time_0",0)>0||prefs.getLong("time_1",0)>0;
        LinearLayout overview=ui.column();ui.pad(overview,18,16,18,16);overview.setBackground(ui.shape(CampusStyle.SOFT,16,0));
        if(hasSnapshot){LinearLayout metric=ui.row();TextView total=ui.text(String.valueOf(count),36,CampusStyle.INK,true);metric.addView(total);TextView unit=ui.text("项已读取任务",14,CampusStyle.MUTED,false);ui.pad(unit,10,0,0,0);metric.addView(unit);overview.addView(metric);}
        else {overview.addView(ui.text("把作业集中到这里",20,CampusStyle.INK,true));ui.space(overview,4);overview.addView(ui.text("连接学习通和一网畅学，统一查看待办。",14,CampusStyle.MUTED,false));}
        ui.space(overview,14);overview.addView(ui.button(syncing?"同步中…":hasSnapshot?"刷新任务":"连接平台",true,()->{if(syncing)return;if(consent&&hasSnapshot){startSync();render();}else{tab=1;render();}}));page.addView(overview);ui.space(page,24);
        section("作业与待办");ui.divider(page);
        boolean found=false;
        for(int k=0;k<2;k++){
            JSONArray list=rows("tasks_"+k);JSONArray partial=rows("partial_"+k);
            if(list.length()>0||partial.length()>0){found=true;page.addView(ui.text(names[k]+" · "+lastRead(k),13,CampusStyle.MUTED,true));ui.space(page,10);
                if(partial.length()>0){page.addView(ui.text("本轮部分记录，未覆盖全部课程",13,CampusStyle.ERROR,false));taskList(partial);}
                else taskList(list);ui.space(page,20);
            }
        }
        if(!found){LinearLayout empty=ui.column();ui.pad(empty,16,32,16,32);empty.setGravity(Gravity.CENTER_HORIZONTAL);empty.addView(ui.icon("book",CampusStyle.MUTED),new LinearLayout.LayoutParams(dp(30),dp(30)));ui.space(empty,10);empty.addView(ui.centered(hasSnapshot?"暂无可展示任务":"等待首次同步",16,CampusStyle.INK,true),new LinearLayout.LayoutParams(-1,-2));ui.space(empty,4);empty.addView(ui.centered(hasSnapshot?"请核对原平台的任务记录。":"登录平台后即可查看任务。",13,CampusStyle.MUTED,false),new LinearLayout.LayoutParams(-1,-2));page.addView(empty);}
        if(found){ui.space(page,16);page.addView(ui.text("任务状态以原平台为准。",12,CampusStyle.MUTED,false));}
    }
    private void taskList(JSONArray list){LinearLayout group=ui.column();group.setBackground(ui.shape(CampusStyle.PAPER,16,CampusStyle.LINE));
        for(int i=0;i<list.length();i++){JSONObject r=list.optJSONObject(i);if(r==null)continue;if(i>0)ui.divider(group);LinearLayout entry=ui.column();ui.pad(entry,16,15,16,15);entry.addView(ui.text(r.optString("title","未命名任务"),16,CampusStyle.INK,true));ui.space(entry,6);String course=r.optString("course");if(!course.isEmpty())entry.addView(ui.text(course,13,CampusStyle.MUTED,false));String state=r.optString("state"),deadline=r.optString("deadline");ui.space(entry,6);entry.addView(ui.text((state+"  "+deadline).trim(),13,state.contains("逾期")||state.contains("未交")?CampusStyle.ERROR:CampusStyle.MUTED,false));group.addView(entry);}
        page.addView(group);
    }
    private void sourcesPage(){
        page.addView(ui.text("选择平台登录，优先使用官方扫码方式。",14,CampusStyle.MUTED,false));ui.space(page,22);
        LinearLayout group=ui.column();group.setBackground(ui.shape(CampusStyle.PAPER,16,CampusStyle.LINE));
        for(int k=0;k<2;k++){
            final int n=k;if(k>0)ui.divider(group);LinearLayout entry=ui.column();ui.pad(entry,16,16,16,16);
            LinearLayout row=ui.row();row.setBaselineAligned(false);FrameLayout box=new FrameLayout(this);box.setBackground(ui.shape(CampusStyle.SOFT,12,0));box.addView(ui.icon(k==0?"book":"sources",CampusStyle.GREEN),new FrameLayout.LayoutParams(dp(24),dp(24),Gravity.CENTER));row.addView(box,new LinearLayout.LayoutParams(dp(44),dp(44)));
            LinearLayout info=ui.column();ui.pad(info,12,0,10,0);info.addView(ui.text(names[k],17,CampusStyle.INK,true));info.addView(ui.text(lastRead(k),12,CampusStyle.MUTED,false));row.addView(info,new LinearLayout.LayoutParams(0,-2,1));
            TextView action=ui.button("登录",false,()->showPortal(n));action.setContentDescription("登录"+names[k]);row.addView(action,new LinearLayout.LayoutParams(dp(76),-2));entry.addView(row);
            String result=prefs.getString("result_"+k,"");if(!result.isEmpty()){ui.space(entry,10);entry.addView(ui.text(result,13,result.contains("需")||result.contains("失败")||result.contains("未")?CampusStyle.ERROR:CampusStyle.MUTED,false));}group.addView(entry);
        }
        page.addView(group);ui.space(page,22);page.addView(ui.button(syncing?"同步中…":"立即同步",true,()->{if(syncing)return;if(!consent){tab=2;render();}else{startSync();render();}}));
    }
    private void settingsPage(){
        ui.space(page,20);section("同步设置");LinearLayout box=ui.column();ui.pad(box,18,18,18,18);box.setBackground(ui.shape(CampusStyle.PAPER,16,CampusStyle.LINE));Switch enable=new Switch(this);enable.setText("允许本地只读同步");enable.setTextColor(CampusStyle.INK);enable.setTextSize(15);enable.setChecked(consent);enable.setOnCheckedChangeListener((b,c)->{if(c){new android.app.AlertDialog.Builder(this).setTitle("开启同步").setMessage("请确认校园平台允许在本设备读取自己的作业和通知。同步不会提交作业或修改信息。") .setNegativeButton("取消",(d,w)->enable.setChecked(false)).setPositiveButton("开启",(d,w)->{consent=true;prefs.edit().putBoolean("enabled",true).apply();startSync();}).show();}else{consent=false;prefs.edit().putBoolean("enabled",false).apply();stopSync("");portal.removeAllViews();portal.setVisibility(View.GONE);}});box.addView(enable);ui.space(box,12);box.addView(ui.text("应用打开时每 5 分钟尝试刷新。登录过期时需要重新登录。",13,CampusStyle.MUTED,false));page.addView(box);ui.space(page,26);section("数据与隐私");LinearLayout privacy=ui.column();ui.pad(privacy,18,18,18,18);privacy.setBackground(ui.shape(CampusStyle.PAPER,16,CampusStyle.LINE));privacy.addView(ui.text("校园账号在各自官方页面登录。任务保存在本机。",14,CampusStyle.MUTED,false));ui.space(privacy,16);privacy.addView(ui.button("清除本地任务",false,()->new android.app.AlertDialog.Builder(this).setTitle("清除任务记录？").setMessage("只清除本机已读取的任务，不影响校园平台。") .setNegativeButton("取消",null).setPositiveButton("清除",(d,w)->{stopSync("");portal.removeAllViews();portal.setVisibility(View.GONE);SharedPreferences.Editor e=prefs.edit();for(int k=0;k<2;k++){e.remove("tasks_"+k).remove("time_"+k).remove("partial_"+k).remove("partial_time_"+k).remove("result_"+k);}e.apply();render();}).show()));page.addView(privacy);
    }
    private void stopSync(String why){syncing=false;epoch++;handler.removeCallbacks(tick);if(active)handler.postDelayed(tick,300000);status.setText(why);}
    @Override protected void onResume(){super.onResume();active=true;handler.post(tick);}
    @Override protected void onPause(){active=false;if(syncing)stopSync("");else handler.removeCallbacks(tick);CookieManager.getInstance().flush();super.onPause();}
    @Override public void onBackPressed(){if(shown>=0){showHome(true);}else super.onBackPressed();}
    @Override protected void onDestroy(){handler.removeCallbacksAndMessages(null);for(WebView w:views)if(w!=null)w.destroy();super.onDestroy();}
}

