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
            sites=Sites.parse(text);
            prefs.edit().putString("sites",uri==null?null:text).apply();
            page.removeView(start);
            createHome();
            page.addView(start,-1,-1);
            home();
        }catch(Exception e){Toast.makeText(this,"Cannot read shortcuts. Use Name=example.org, one per line.",1).show();}
    }
    ScrollView start;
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
        start.bringToFront();start.scrollTo(0,0);start.requestFocus();
        address.clearFocus();address.setText("");progress.setVisibility(View.INVISIBLE);
    }
    void createHome(){
        start=new ScrollView(this);start.setBackgroundColor(0xff102436);
        start.setFocusableInTouchMode(true);
        LinearLayout grid=new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);grid.setPadding(dp(6),0,dp(6),dp(4));
        start.addView(grid);
        LinearLayout r=null;
        for(int i=0;i<sites.length;i++){
            if(i%2==0)r=row(grid);
            String[] site=sites[i];
            Button b=new Button(this);
            b.setAllCaps(false);b.setTextSize(15);b.setText(site[0]);b.setPadding(0,0,0,0);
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
        prefs=getPreferences(0);
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(0xff102436);
        root.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(0,i.getSystemWindowInsetTop(),0,i.getSystemWindowInsetBottom());return i;
        });
        LinearLayout top=row(root);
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
        top.addView(address,new LinearLayout.LayoutParams(0,dp(44),5));
        key(top,"Go","Navigate",v->go());
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        root.addView(progress,-1,dp(3));
        page=new FrameLayout(this);root.addView(page,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout bar=row(root);
        key(bar,"←","Back",v->{back();});
        key(bar,"→","Forward",v->{if(atHome() && web.getUrl()!=null)reveal();else if(web.canGoForward())web.goForward();});
        reload=key(bar,"↻","Reload or stop",v->{if(atHome())home();else if(failures.containsKey(web))load(failures.get(web).url);else if(web.getProgress()<100)web.stopLoading();else web.reload();});
        key(bar,"⌂","Home",v->home());
        count=key(bar,"1","Tabs",v->tabMenu());
        key(bar,"⋮","Menu",v->menu());
        setContentView(root);
        try {
            String custom=prefs.getString("sites",null);
            sites=Sites.parse(custom==null?readSites(getAssets().open("sites.txt")):custom);
        } catch(java.io.IOException e){throw new IllegalStateException(e);}
        createHome();newTab(null);
    }
    boolean valid(String url){
        if(url==null)return false;
        Uri u=Uri.parse(url);
        return ("https".equalsIgnoreCase(u.getScheme())||"http".equalsIgnoreCase(u.getScheme()))
            && u.getHost()!=null && !u.getHost().isEmpty() && u.getUserInfo()==null && !url.contains("\\");
    }
    void go(){
        String s=address.getText().toString().trim();
        if(s.isEmpty())return;
        if(!valid(s))s=android.util.Patterns.WEB_URL.matcher(s).matches() && valid("https://"+s)
            ?"https://"+s:"https://duckduckgo.com/?q="+Uri.encode(s);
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
        w.setWebChromeClient(new WebChromeClient(){
            public void onProgressChanged(WebView v,int n){if(v==web)update();}
        });
        tabs.add(w);show(w);
        if(url!=null)load(url);else home();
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
        String[] items={saved.contains(url)?"Remove bookmark":"Bookmark page","Bookmarks","Tab history","Copy address","Zoom in","Zoom out","Find in page","Voice address or search","Import shortcuts","Reset shortcuts"};
        new AlertDialog.Builder(this).setItems(items,(d,i)->{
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
            else if(i==7){
                Intent speech=new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                speech.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,"web_search");
                try {startActivityForResult(speech,42);}
                catch(ActivityNotFoundException e){Toast.makeText(this,"No speech recognition app installed",Toast.LENGTH_LONG).show();}
            }
            else if(i==8){
                try {startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),43);}
                catch(ActivityNotFoundException e){Toast.makeText(this,"No document picker installed",1).show();}
            }else if(i==9)setSites(null);
        }).show();
    }
    protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==43 && result==RESULT_OK && data!=null && data.getData()!=null){
            setSites(data.getData());return;
        }
        if(request!=42 || result!=RESULT_OK || data==null)return;
        ArrayList<String> phrases=data.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS);
        if(phrases==null || phrases.isEmpty())return;
        String phrase=phrases.get(0);
        for(String[] site:sites)if(site[0].equalsIgnoreCase(phrase))phrase=site[1];
        address.requestFocus();address.setText(phrase);address.setSelection(phrase.length());
    }
    public void onBackPressed(){
        if(address.hasFocus()){if(atHome())home();else {web.requestFocus();update();}}
        else if(!atHome())back();
        else if(tabs.size()>1)closeTab();else super.onBackPressed();
    }
    protected void onDestroy(){page.removeAllViews();for(WebView w:tabs)w.destroy();super.onDestroy();}
}
