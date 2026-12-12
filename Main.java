package uk.gleissner.webstarter;
import android.app.Activity;
import android.os.Bundle;
import android.content.*;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import android.text.InputType;
import android.view.inputmethod.EditorInfo;
import android.webkit.*;
import android.app.AlertDialog;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.IdentityHashMap;

public class Main extends Activity {
    String[][] sites;
    String readSites(java.io.InputStream source) throws java.io.IOException {
        try(java.io.InputStream in=source; java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream()){
            byte[] buffer=new byte[1024];
            int n;
            while((n=in.read(buffer))!=-1){
                if(out.size()+n>16384)throw new java.io.IOException();
                out.write(buffer,0,n);
            }
            return out.toString("UTF-8");
        }
    }
    void setSites(Uri uri){
        try{
            String text=readSites(uri==null?getAssets().open("sites.txt"):getContentResolver().openInputStream(uri));
            applySites(text, uri == null);
        }catch(Exception e){Toast.makeText(this,"Cannot read shortcuts. Use Name=example.org, one per line.",1).show();}
    }
    void applySites(String text, boolean reset) {
        if (text.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 16384)
            throw new IllegalArgumentException("Shortcut file is too long");
        String[][] parsed = Sites.parse(text);
        sites = parsed;
        prefs.edit().putString("sites", reset ? null : text).apply();
        page.removeView(start);
        createHome();
        page.addView(start, -1, -1);
        home();
    }

    static final String[] SEARCH_NAMES = {"DuckDuckGo", "Google", "Wikipedia"};
    static final String[] SEARCH_URLS = {
        "https://duckduckgo.com/?q=", "https://www.google.com/search?q=",
        "https://en.wikipedia.org/w/index.php?search="
    };
    static final int MAX_TABS = 8;
    OfflineVoice offlineVoice;
    Updates updates;
    View video;
    WebChromeClient.CustomViewCallback videoCallback;
    android.speech.tts.TextToSpeech reader;
    boolean readerReady;
    boolean speaking;
    LinearLayout top;
    LinearLayout toolbar;
    boolean fullscreen;
    ScrollView start;
    Button speak;
    LinearLayout errorPanel;
    final IdentityHashMap<WebView, PageFailure> failures = new IdentityHashMap<>();

    private static final class PageFailure {
        final String url;
        final String message;
        PageFailure(String url, String message) {
            this.url = url;
            this.message = message;
        }
    }

    void updateError() {
        if (errorPanel != null) {
            page.removeView(errorPanel);
            errorPanel = null;
        }
        PageFailure failure = failures.get(web);
        if (atHome() || failure == null) return;
        errorPanel = new LinearLayout(this);
        errorPanel.setOrientation(LinearLayout.VERTICAL);
        errorPanel.setPadding(dp(12), dp(12), dp(12), dp(12));
        errorPanel.setBackgroundColor(0xff102436);
        TextView message = new TextView(this);
        message.setText(failure.message);
        message.setTextSize(16);
        message.setTextColor(0xfff3fbff);
        errorPanel.addView(message);
        LinearLayout actions = row(errorPanel);
        key(actions, "Retry", "Retry page", v -> load(failure.url));
        key(actions, "Edit", "Edit address", v -> {
            address.setText(failure.url);
            address.requestFocus();
            address.selectAll();
        });
        key(actions, "Home", "Home", v -> home());
        page.addView(errorPanel, -1, -1);
        actions.getChildAt(0).requestFocus();
    }

    void recordFailure(WebView view, String url, String message) {
        if (!valid(url)) return;
        failures.put(view, new PageFailure(url, message));
        if (view == web && !atHome()) {
            updateError();
            update();
        }
    }

    String describeError(int code) {
        switch (code) {
            case WebViewClient.ERROR_HOST_LOOKUP:
                return "Could not find this website. Check the address and your network settings.";
            case WebViewClient.ERROR_FAILED_SSL_HANDSHAKE:
                return "Could not establish a secure connection. Check the device clock and try again.";
            case WebViewClient.ERROR_CONNECT:
            case WebViewClient.ERROR_IO:
                return "Could not connect to this website. Check your network connection.";
            case WebViewClient.ERROR_TIMEOUT:
                return "The website took too long to respond.";
            default:
                return "This page could not be loaded.";
        }
    }
    void home(){
        web.setTag(Boolean.TRUE);
        updateError();
        start.setVisibility(View.VISIBLE);
        start.bringToFront();start.scrollTo(0,0);
        speak.requestFocus();
        address.clearFocus();address.setText("");progress.setVisibility(View.INVISIBLE);
    }
    void createHome(){
        start=new ScrollView(this);start.setBackgroundColor(0xff102436);
        start.setFocusableInTouchMode(true);
        LinearLayout grid=new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);grid.setPadding(dp(6),0,dp(6),dp(4));
        start.addView(grid);
        speak = new Button(this);
        speak.setAllCaps(false);
        speak.setText("Speak to open or search");
        android.graphics.drawable.Drawable homeMic = getDrawable(getResources()
            .getIdentifier("microphone", "drawable", getPackageName())).mutate();
        homeMic.setTint(0xff112436);
        speak.setCompoundDrawablesWithIntrinsicBounds(homeMic, null, null, null);
        speak.setCompoundDrawablePadding(dp(8));
        speak.setPadding(dp(18), 0, dp(18), 0);
        speak.setTextSize(17);
        speak.setTextColor(0xff112436);
        speak.setBackgroundTintList(new android.content.res.ColorStateList(
            new int[][]{{android.R.attr.state_focused}, {}}, new int[]{0xff9bf2e0, 0xff60bcb7}));
        speak.setContentDescription("Speak to search offline. Hold to choose language.");
        speak.setOnClickListener(v -> startVoice());
        speak.setOnLongClickListener(v -> {voiceSettings(); return true;});
        grid.addView(speak, -1, dp(58));
        LinearLayout search = row(grid);
        key(search, "Google", "Search Google", v -> quickSearch(1));
        key(search, "DuckDuckGo", "Search DuckDuckGo", v -> quickSearch(0));
        LinearLayout r=null;
        int column = 0;
        String category = "";
        for(int i=0;i<sites.length;i++){
            String[] site=sites[i];
            if (!site[2].equals(category)) {
                category = site[2];
                column = 0;
                if (!category.isEmpty()) {
                    TextView heading = new TextView(this);
                    heading.setText(category);
                    heading.setTextColor(0xffa8b7f3);
                    heading.setPadding(dp(5), dp(8), 0, 0);
                    grid.addView(heading);
                }
            }
            if (column++ % 2 == 0) r=row(grid);
            Button b=new Button(this);
            b.setAllCaps(false);b.setTextSize(15);b.setText(site[3].isEmpty() ? site[0] : site[3] + " " + site[0]);b.setPadding(0,0,0,0);
            b.setTextColor(0xfff3fbff);
            b.setBackgroundTintList(new android.content.res.ColorStateList(new int[][]{
                {android.R.attr.state_pressed},{android.R.attr.state_focused},{}},
                new int[]{0xff368880,0xff347f85,i<6?0xff20515c:0xff203c53}));
            b.setOnClickListener(v->load(site[1]));
            r.addView(b,new LinearLayout.LayoutParams(0,dp(51),1));
        }
    }
    boolean atHome(){return Boolean.TRUE.equals(web.getTag());}
    void reveal(){web.setTag(null);start.setVisibility(View.GONE);web.requestFocus();updateError();update();}
    void back(){
        if(atHome() && web.getUrl()!=null)reveal();
        else if(web.canGoBack())web.goBack();
        else if(!atHome())home();
    }

    ArrayList<WebView> tabs=new ArrayList<>();
    FrameLayout page;
    WebView web;
    EditText address;
    ProgressBar progress;
    Button reload,count;
    SharedPreferences prefs;
    int dp(int n){return Math.round(getResources().getDisplayMetrics().density*n);}
    Button key(LinearLayout row,String text,String desc,View.OnClickListener click){
        Button b=new Button(this, null, android.R.attr.borderlessButtonStyle);
        b.setText(text); b.setTextColor(0xff93f5ea); b.setTextSize(18);
        b.setPadding(0,0,0,0); b.setContentDescription(desc); b.setOnClickListener(click);
        row.addView(b,new LinearLayout.LayoutParams(0,dp(44),1)); return b;
    }
    LinearLayout row(LinearLayout root){
        LinearLayout r=new LinearLayout(this); root.addView(r,-1,-2);return r;
    }
    public void onCreate(Bundle state){
        super.onCreate(state);
        offlineVoice = new OfflineVoice(this);
        updates = new Updates(this);
        prefs=getPreferences(0);
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(0xff102436);
        root.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(0,i.getSystemWindowInsetTop(),0,i.getSystemWindowInsetBottom());return i;
        });
        top=row(root);
        address=new EditText(this);
        address.setTextSize(16); address.setSingleLine(); address.setSelectAllOnFocus(true);
        address.setHint("Search or enter address");
        address.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        address.setImeOptions(EditorInfo.IME_ACTION_GO);
        address.setOnClickListener(v->address.selectAll());
        address.setOnEditorActionListener((v,id,event)->{
            if(id==EditorInfo.IME_ACTION_GO || (event!=null && event.getKeyCode()==KeyEvent.KEYCODE_ENTER)){
                if(event==null || event.getAction()==KeyEvent.ACTION_DOWN) go();
                return true;
            }
            return false;
        });
        top.addView(address,new LinearLayout.LayoutParams(0,dp(44),6));
        key(top,"Go","Navigate",v->go());
        Button voice = key(top, "", "Offline voice search", v -> startVoice());
        voice.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff21938e));
        voice.setCompoundDrawablesWithIntrinsicBounds(0,
            getResources().getIdentifier("microphone", "drawable", getPackageName()), 0, 0);
        voice.setPadding(0, dp(9), 0, 0);
        voice.setTooltipText("Offline voice");
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        root.addView(progress,-1,dp(3));
        page=new FrameLayout(this);root.addView(page,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout bar=row(root);
        toolbar = bar;
        key(bar,"←","Back",v->{back();});
        key(bar,"→","Forward",v->{if(atHome() && web.getUrl()!=null)reveal();else if(web.canGoForward())web.goForward();});
        reload=key(bar,"↻","Reload or stop",v->{if(atHome())home();else if(failures.containsKey(web))load(failures.get(web).url);else if(web.getProgress()<100)web.stopLoading();else web.reload();});
        Button homeButton = key(bar,"⌂","Home",v->{
            String homepage = prefs.getString("homepage", "");
            if (valid(homepage)) load(homepage); else home();
        });
        homeButton.setOnLongClickListener(v -> {home(); return true;});
        count=key(bar,"1","Tabs",v->tabMenu());
        key(bar,"⋮","Menu",v->menu());
        setContentView(root);
        try {
            String custom=prefs.getString("sites",null);
            sites=Sites.parse(custom==null?readSites(getAssets().open("sites.txt")):custom);
        } catch(java.io.IOException e){throw new IllegalStateException(e);}
        createHome();restoreSession();
    }
    boolean valid(String url){
        if(url==null)return false;
        Uri u=Uri.parse(url);
        return ("https".equalsIgnoreCase(u.getScheme())||"http".equalsIgnoreCase(u.getScheme()))
            && u.getHost()!=null && !u.getHost().isEmpty() && u.getUserInfo()==null && !url.contains("\\");
    }
    void quickSearch(int engine) {
        String query = address.getText().toString().trim();
        if (!query.isEmpty()) {
            load(SEARCH_URLS[engine] + Uri.encode(query));
            return;
        }
        address.requestFocus();
        ((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE))
            .showSoftInput(address, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
    }

    void go(){
        String s=address.getText().toString().trim();
        if(s.isEmpty())return;
        if(!valid(s))s=android.util.Patterns.WEB_URL.matcher(s).matches() && valid("https://"+s)
            ?"https://"+s:SEARCH_URLS[prefs.getInt("search", 0)]+Uri.encode(s);
        load(s);
    }
    void load(String s){
        if(!valid(s))return;
        failures.remove(web);
        reveal();
        ((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(address.getWindowToken(),0);
        address.setText(s);web.loadUrl(s);
    }
    void update(){
        if(atHome())return;
        if (!address.hasFocus()) {
            PageFailure failure = failures.get(web);
            address.setText(failure == null ? web.getUrl() : failure.url);
            address.setSelection(0);
        }
        int p=web.getProgress();progress.setProgress(p);reload.setText(p<100?"×":"↻");
        progress.setVisibility(p<100?View.VISIBLE:View.INVISIBLE);
    }
    void show(WebView w){
        page.removeAllViews(); web=w;page.addView(w,-1,-1);page.addView(start,-1,-1);if(atHome())home();else reveal();
        count.setText("▣ "+tabs.size());update();
    }
    void newTab(String url){
        if (tabs.size() >= MAX_TABS) {
            Toast.makeText(this, "Close a tab before opening another.", Toast.LENGTH_SHORT).show();
            return;
        }
        WebView w=new WebView(this);
        WebSettings s=w.getSettings();
        s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);s.setAllowContentAccess(false);
        s.setBuiltInZoomControls(true);s.setDisplayZoomControls(false);
        s.setUseWideViewPort(true);s.setLoadWithOverviewMode(true);
        w.setWebViewClient(new WebViewClient(){
            @Override public void onPageStarted(WebView v, String url, android.graphics.Bitmap icon) {
                if (failures.remove(v) != null && v == web) updateError();
            }
            @Override public void onReceivedError(WebView v, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame())
                    recordFailure(v, request.getUrl().toString(), describeError(error.getErrorCode()));
            }
            @Override public void onReceivedHttpError(WebView v, WebResourceRequest request, WebResourceResponse response) {
                int status = response.getStatusCode();
                if (request.isForMainFrame() && status >= 500)
                    recordFailure(v, request.getUrl().toString(), "The website reported a server error (" + status + ").");
            }
            public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){
                return r.isForMainFrame()&&!valid(r.getUrl().toString());
            }
            public void doUpdateVisitedHistory(WebView v,String u,boolean reload){
                if(v==web)update();
            }
            public void onPageFinished(WebView v,String u){if(v==web)update();}
        });
        w.setDownloadListener((link, agent, disposition, mime, length) -> download(link, disposition, mime));
        w.setWebChromeClient(new WebChromeClient(){
            @Override public void onShowCustomView(View view, CustomViewCallback callback) {
                if (w != web || video != null) {
                    callback.onCustomViewHidden();
                    return;
                }
                video = view;
                videoCallback = callback;
                page.addView(view, -1, -1);
                setFullscreen(true);
                view.requestFocus();
            }
            @Override public void onHideCustomView() { if (w == web) hideVideo(); }
            public void onProgressChanged(WebView v,int n){if(v==web)update();}
        });
        tabs.add(w);show(w);
        if(url!=null)load(url);else home();
    }
    void restoreSession() {
        String[] urls = prefs.getString("session", "").split("\n", -1);
        int count = Math.min(urls.length, MAX_TABS);
        for (int i = 0; i < count; i++) {
            newTab(valid(urls[i]) ? urls[i] : null);
        }
        show(tabs.get(Math.max(0, Math.min(count - 1, prefs.getInt("selectedTab", 0)))));
    }

    @Override protected void onResume() {
        super.onResume();
        offlineVoice.resume();
    }

    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request, permissions, results);
        if (request == OfflineVoice.PERMISSION) offlineVoice.permissionResult(results.length > 0
            && results[0] == android.content.pm.PackageManager.PERMISSION_GRANTED);
    }

    @Override protected void onPause() {
        offlineVoice.pause();
        ArrayList<String> urls = new ArrayList<>();
        for (WebView tab : tabs) {
            String url = tab.getUrl();
            urls.add(!Boolean.TRUE.equals(tab.getTag()) && valid(url) ? url : "");
        }
        prefs.edit().putString("session", android.text.TextUtils.join("\n", urls))
            .putInt("selectedTab", tabs.indexOf(web)).apply();
        if (reader != null) reader.stop();
        hideVideo();
        super.onPause();
    }

    void hideVideo() {
        if (video == null) return;
        page.removeView(video);
        video = null;
        WebChromeClient.CustomViewCallback callback = videoCallback;
        videoCallback = null;
        callback.onCustomViewHidden();
        setFullscreen(false);
    }

    void readArticle() {
        if (reader != null && reader.isSpeaking()) {
            reader.stop();
            speaking = false;
            return;
        }
        if (atHome() || failures.containsKey(web)) return;
        if (reader == null) {
            reader = new android.speech.tts.TextToSpeech(this, status -> {
                readerReady = status == android.speech.tts.TextToSpeech.SUCCESS;
                if (readerReady && !isFinishing() && !isDestroyed()) readArticle();
                else Toast.makeText(this, "No speech synthesis engine available", Toast.LENGTH_SHORT).show();
            });
            return;
        }
        if (!readerReady) {
            Toast.makeText(this, "No speech synthesis engine available", Toast.LENGTH_SHORT).show();
            return;
        }
        WebView source = web;
        String script = "(() => [document.documentElement.lang, "
            + "String(window.getSelection()).trim() || "
            + "(document.querySelector('article,main') || document.body).innerText])()";
        source.evaluateJavascript(script, result -> {
            if (web != source || isFinishing() || isDestroyed() || !hasWindowFocus()) return;
            try {
                org.json.JSONArray article = new org.json.JSONArray(result);
                String text = article.getString(1).trim();
                if (text.isEmpty()) return;
                String language = article.getString(0);
                if (language.isEmpty()) language = java.util.Locale.getDefault().getLanguage();
                final String tag = java.util.Locale.forLanguageTag(language).getLanguage();
                java.util.Set<android.speech.tts.Voice> voices = reader.getVoices();
                if (voices != null) for (android.speech.tts.Voice voice : voices) {
                    if (!voice.isNetworkConnectionRequired() && tag.equals(voice.getLocale().getLanguage())
                        && reader.setVoice(voice) == android.speech.tts.TextToSpeech.SUCCESS) {
                        int limit = android.speech.tts.TextToSpeech.getMaxSpeechInputLength();
                        for (int offset = 0; offset < text.length();) {
                            int end = Math.min(offset + limit, text.length());
                            if (end < text.length()) {
                                int space = text.lastIndexOf(' ', end);
                                if (space > offset) end = space;
                                else if (Character.isHighSurrogate(text.charAt(end - 1))) end--;
                            }
                            speaking = reader.speak(text.substring(offset, end),
                                offset == 0 ? android.speech.tts.TextToSpeech.QUEUE_FLUSH
                                    : android.speech.tts.TextToSpeech.QUEUE_ADD, null, "article-" + offset)
                                    == android.speech.tts.TextToSpeech.SUCCESS;
                            if (!speaking) break;
                            offset = end;
                        }
                        return;
                    }
                }
                Toast.makeText(this, "No offline voice for this page language", Toast.LENGTH_SHORT).show();
            } catch (org.json.JSONException ignored) {
                Toast.makeText(this, "No readable article found", Toast.LENGTH_SHORT).show();
            }
        });
    }

    void download(String url, String disposition, String mimeType) {
        if (!valid(url)) {
            Toast.makeText(this, "This download requires a direct web link", Toast.LENGTH_SHORT).show();
            return;
        }
        String filename = URLUtil.guessFileName(url, disposition, mimeType);
        new AlertDialog.Builder(this).setTitle("Download file").setMessage(filename)
            .setPositiveButton("Download", (dialog, which) -> {
                try {
                    android.app.DownloadManager manager = (android.app.DownloadManager)getSystemService(DOWNLOAD_SERVICE);
                    android.app.DownloadManager.Request request = new android.app.DownloadManager.Request(Uri.parse(url))
                        .setTitle(filename).setNotificationVisibility(
                            android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                    manager.enqueue(request);
                    Toast.makeText(this, "Download queued", Toast.LENGTH_SHORT).show();
                } catch (RuntimeException e) {
                    Toast.makeText(this, "The system download service is unavailable", Toast.LENGTH_SHORT).show();
                }
            }).setNegativeButton("Cancel", null).show();
    }

    void setFullscreen(boolean enabled) {
        fullscreen = enabled;
        top.setVisibility(enabled ? View.GONE : View.VISIBLE);
        toolbar.setVisibility(enabled ? View.GONE : View.VISIBLE);
        if (enabled) web.requestFocus();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
            int key = event.getKeyCode();
            if (atHome() && !address.hasFocus() &&
                key >= KeyEvent.KEYCODE_1 && key <= KeyEvent.KEYCODE_9) {
                int index = key - KeyEvent.KEYCODE_1;
                if (index < sites.length) {load(sites[index][1]); return true;}
            }
            if (key == KeyEvent.KEYCODE_CTRL_LEFT || key == KeyEvent.KEYCODE_CTRL_RIGHT)
                return super.dispatchKeyEvent(event);
            if (event.isCtrlPressed() && key == KeyEvent.KEYCODE_L) {
                setFullscreen(false);
                address.requestFocus();
                address.selectAll();
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    void searchSettings() {
        new AlertDialog.Builder(this).setTitle("Search engine")
            .setSingleChoiceItems(SEARCH_NAMES, prefs.getInt("search", 0), (dialog, choice) -> {
                prefs.edit().putInt("search", choice).apply();
                dialog.dismiss();
            }).setNegativeButton("Cancel", null).show();
    }

    void homepageSettings() {
        EditText input = new EditText(this);
        input.setSingleLine();
        input.setHint("Blank uses the shortcut grid");
        input.setText(prefs.getString("homepage", ""));
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Homepage").setView(input)
            .setPositiveButton("Save", null).setNegativeButton("Cancel", null).create();
        dialog.setOnShowListener(v -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button -> {
            String value = input.getText().toString().trim();
            if (!value.isEmpty() && !valid(value)) {
                input.setError("Enter a full HTTP or HTTPS URL");
                return;
            }
            prefs.edit().putString("homepage", value).apply();
            dialog.dismiss();
        }));
        dialog.show();
    }

    void tabMenu(){
        ArrayList<String> names=new ArrayList<>();
        names.add("+ New tab");names.add("Close current tab");
        for(WebView w:tabs)names.add((w==web?"• ":"")+(w.getTitle()==null?"New tab":w.getTitle()));
        new AlertDialog.Builder(this).setTitle("Tabs").setItems(names.toArray(new String[0]),(d,i)->{
            if(i==0)newTab(null);
            else if(i==1)closeTab();
            else show(tabs.get(i-2));
        }).show();
    }
    void closeTab(){
        WebView old=web;int index=tabs.indexOf(old);tabs.remove(old);
        if(tabs.isEmpty())newTab(null);else show(tabs.get(Math.max(0,index-1)));
        failures.remove(old);
        old.destroy();
    }
    void menu(){
        String url=web.getUrl();
        Set<String> saved=new LinkedHashSet<>(prefs.getStringSet("saved",new LinkedHashSet<>()));
        String[] items={"Check for updates",saved.contains(url)?"Remove bookmark":"Bookmark page","Bookmarks","Tab history","Copy address","Zoom in","Zoom out","Find in page","Offline voice language","Import shortcuts","Reset shortcuts","Full screen (Back to exit)","Search engine","Homepage","Edit shortcuts","Export shortcuts","Read article aloud / Stop"};
        new AlertDialog.Builder(this).setItems(items,(d,choice)->{
            if (choice == 0) {updates.show();return;}
            int i = choice - 1;
            if(i==0 && valid(url)){
                if(!saved.remove(url))saved.add(url);
                prefs.edit().putStringSet("saved",saved).apply();
            }else if(i==1){
                if(saved.isEmpty())Toast.makeText(this,"No bookmarks yet",0).show();
                else {String[] links=saved.toArray(new String[0]);
                    new AlertDialog.Builder(this).setTitle("Bookmarks").setItems(links,(a,j)->load(links[j])).show();}
            }else if(i==2){
                WebBackForwardList h=web.copyBackForwardList();
                String[] names=new String[h.getSize()];
                for(int j=0;j<names.length;j++)names[j]=h.getItemAtIndex(j).getUrl();
                new AlertDialog.Builder(this).setTitle("Tab history").setItems(names,(a,j)->web.goBackOrForward(j-h.getCurrentIndex())).show();
            }else if(i==3 && valid(url))((ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("URL",url));
            else if(i==4)web.zoomIn();
            else if(i==5)web.zoomOut();
            else if(i==6)web.showFindDialog(null,true);
            else if(i==7)voiceSettings();
            else if(i==8){
                try {startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),43);}
                catch(ActivityNotFoundException e){Toast.makeText(this,"No document picker installed",1).show();}
            }else if(i==9)new AlertDialog.Builder(this).setMessage("Restore the bundled shortcuts?")
                .setPositiveButton("Reset", (a,b)->setSites(null)).setNegativeButton("Cancel", null).show();
            else if(i==10)setFullscreen(true);
            else if(i==11)searchSettings();
            else if(i==12)homepageSettings();
            else if(i==13)editShortcuts();
            else if(i==14)exportShortcuts();
            else if(i==15)readArticle();
        }).show();
    }
    void startVoice() {
        ((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE))
            .hideSoftInputFromWindow(address.getWindowToken(), 0);
        offlineVoice.select(prefs.getInt("offlineLanguage", 0));
    }

    void voiceSettings() {
        new AlertDialog.Builder(this).setTitle("Offline voice language")
            .setSingleChoiceItems(OfflineVoice.LANGUAGES, prefs.getInt("offlineLanguage", 0), (dialog, language) -> {
                prefs.edit().putInt("offlineLanguage", language).apply();
                dialog.dismiss();
                Toast.makeText(this, "Voice language: " + OfflineVoice.LANGUAGES[language], Toast.LENGTH_SHORT).show();
            }).setNegativeButton("Cancel", null).show();
    }

    String shortcutText() {
        StringBuilder text = new StringBuilder();
        for (String[] site : sites) {
            if (!site[2].isEmpty() || !site[3].isEmpty())
                text.append('@').append(site[2]).append('|').append(site[3]).append('|');
            text.append(site[0]).append('=').append(site[1]).append('\n');
        }
        return text.toString();
    }

    void editShortcuts() {
        EditText input = new EditText(this);
        input.setGravity(Gravity.TOP | Gravity.START);
        input.setMaxLines(8);
        input.setText(shortcutText());
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Edit shortcuts")
            .setMessage("One name and address per line. Move lines to reorder.")
            .setView(input).setPositiveButton("Save", null).setNegativeButton("Cancel", null).create();
        dialog.setOnShowListener(v -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button -> {
            try { applySites(input.getText().toString(), false); dialog.dismiss(); }
            catch (IllegalArgumentException e) {input.setError("Use Name=domain, one per line");}
        }));
        dialog.show();
    }

    void exportShortcuts() {
        try {
            startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("text/plain").putExtra(Intent.EXTRA_TITLE, "freewave64-sites.txt"), 44);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "No document picker installed", Toast.LENGTH_SHORT).show();
        }
    }

    protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if (request == Updates.INSTALL_PERMISSION) {updates.permissionReturned();return;}
        if(request==43 && result==RESULT_OK && data!=null && data.getData()!=null){
            setSites(data.getData());return;
        }
        if (request == 44 && result == RESULT_OK && data != null && data.getData() != null) {
            try (java.io.OutputStream out = getContentResolver().openOutputStream(data.getData(), "wt")) {
                if (out == null) throw new java.io.IOException();
                out.write(shortcutText().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            } catch (java.io.IOException | SecurityException e) {
                Toast.makeText(this, "Could not export shortcuts", Toast.LENGTH_SHORT).show();
            }
            return;
        }
        if (request == OfflineVoice.IMPORT_MODEL && result == RESULT_OK && data != null && data.getData() != null) {
            offlineVoice.importModel(prefs.getInt("offlineLanguage", 0), data.getData());
        }
    }

    void finishVoice(String phrase, boolean editFirst) {
        setFullscreen(false);
        String match = VoiceQuery.shortcut(phrase, sites);
        String query = VoiceQuery.spokenAddress(VoiceQuery.query(phrase));
        if (query.isEmpty()) return;
        if (editFirst) {
            String review = match == null ? query : match;
            address.requestFocus();
            address.setText(review);
            address.setSelection(review.length());
        } else if (match != null) {
            load(match);
        } else {
            address.setText(query);
            go();
        }
    }

    public void onBackPressed(){
        if(video!=null){hideVideo();return;}
        if(fullscreen){setFullscreen(false);return;}
        if(address.hasFocus()){if(atHome())home();else {web.requestFocus();update();}}
        else if(!atHome())back();
        else if(tabs.size()>1)closeTab();else super.onBackPressed();
    }
    protected void onDestroy(){offlineVoice.destroy();if(reader!=null)reader.shutdown();page.removeAllViews();for(WebView w:tabs)w.destroy();super.onDestroy();}
}
