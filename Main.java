package app.dalgatv.izle;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import androidx.media3.common.*;
import androidx.media3.exoplayer.ExoPlayer;
import java.util.*;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.DiffUtil;
import androidx.media3.exoplayer.analytics.PlaybackStatsListener;

import static app.dalgatv.izle.BroadcastGuide.*;

public class Main extends androidx.fragment.app.FragmentActivity implements Player.Listener {
 static final int BG=0xff0c0b0b,PANEL=0xff201d1d,TEXT=0xfffffaf2,MUTED=0xffbeb5b1,ACCENT=0xffff534a,GREEN=0xff71f2c4;
 final Handler handler=new Handler(Looper.getMainLooper());
 boolean resumed,visitingGuide;
 GuideStore store;
 GuideStore.Result data=new GuideStore.Result();
 SignalCheck check;
 final FootballChannels football=new FootballChannels();
 boolean tv,foreground,loading,ready,stopped=true;
 int playId;
 boolean freshEntry=true;
 final Map<String,Channel> visibleChannels=new LinkedHashMap<>();

 String query="",label="",preparedStream="",error="";
 Channel current;
 Set<String> tried=new HashSet<>();
 SharedPreferences prefs;
 LinearLayout page,sites,outputs,controls;
 FrameLayout screen,cinema;
 AlertDialog picker;
 RecyclerView list;
 LinearLayoutManager layout;
 final UiWatch watch=new UiWatch(handler);
 final ProbePool verifier=new ProbePool(handler);
 final PlaybackStatsListener stats=new PlaybackStatsListener(false,null);
 int bufferEpoch;
 long bufferSince,lastJump;
 boolean windowRetried;
 EditText searchField;
 final List<Row> menuRows=new ArrayList<>();
 final Map<String,String> searchIndex=new HashMap<>();
 TextView heading,sub,empty,quality,pause,nationalTab,stationTitle,resize;
 ProgressBar busy;
 boolean fill,frameSeen;
 int sizeToken;
 Typeface display;
 View mask;
 SurfaceView surface;
 TvFrameSync frameSync;
 ExoPlayer engine;
 CastOutput cast;
 final ArrayList<Row> items=new ArrayList<>();
 boolean national,loaded;
 final java.text.Collator countryOrder=java.text.Collator.getInstance(BroadcastGuide.TR);
 final Map<String,Integer> audience=new HashMap<>();
 void readAudience(){
  try{
   org.json.JSONArray rows=new org.json.JSONObject(GuideStore.read(getAssets().open("tr_audience.json"))).getJSONArray("channels");
   for(int i=0;i<rows.length();i++){
    org.json.JSONArray row=rows.getJSONArray(i);
    int points=(int)Math.round(row.getDouble(0)*100);
    for(int j=1;j<row.length();j++)audience.put(key(row.getString(j),"tr"),points);
   }
  }catch(java.io.IOException|org.json.JSONException unavailable){audience.clear();}
 }
 final Map<String,String> countryLabels=new HashMap<>();
 final Map<String,Channel> sessionChannels=new LinkedHashMap<>();
 final Runnable hide=()->{if(ready&&picker==null&&engine.isPlaying())controls.setVisibility(View.GONE);};
 int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
 AlertDialog.Builder dialog(){return new AlertDialog.Builder(this,R.style.LydiaDialog);}
 boolean matchFps(){return prefs.getBoolean("fps",true);}
 void toggleFps(){prefs.edit().putBoolean("fps",!matchFps()).apply();frameSync.enable(matchFps());}
 LinearLayout box(boolean vertical){
  LinearLayout b=new LinearLayout(this);b.setOrientation(vertical?1:0);b.setGravity(Gravity.CENTER_VERTICAL);return b;
 }
 GradientDrawable pill(int color,int radius){
  GradientDrawable d=new GradientDrawable();d.setCornerRadius(dp(radius));d.setColor(color);return d;
 }
 StateListDrawable states(int color){
  StateListDrawable s=new StateListDrawable();
  for(int state:new int[]{android.R.attr.state_pressed,android.R.attr.state_focused}){
   GradientDrawable d=pill(color==ACCENT?0xffff8177:0xff702321,10);d.setStroke(dp(2),TEXT);s.addState(new int[]{state},d);
  }
  s.addState(new int[]{},pill(color,10));return s;
 }
 TextView txt(String s,int size,int color,boolean bold){
  TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);
  t.setTypeface(Typeface.create("sans-serif",bold?1:0));t.setIncludeFontPadding(false);return t;
 }
 TextView button(String s,Runnable action){
  TextView b=txt(s,tv?16:14,TEXT,true);b.setGravity(Gravity.CENTER);b.setPadding(dp(11),0,dp(11),0);
  b.setFocusable(true);b.setBackground(states(PANEL));b.setOnClickListener(v->action.run());return b;
 }
 void flex(LinearLayout b,View v,int height){
  LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(height),1);p.setMargins(dp(2),0,dp(2),0);b.addView(v,p);
 }
 @Override protected void onCreate(Bundle state){
  super.onCreate(state);
  readAudience();
  try{football.read(GuideStore.read(getAssets().open("guide_targets.json")));}
  catch(java.io.IOException|org.json.JSONException missing){android.util.Log.w("Lydia","Futbol kanal listesi okunamadı",missing);}
  display=Typeface.createFromAsset(getAssets(),"anton.ttf");
  tv=(getResources().getConfiguration().uiMode&15)==Configuration.UI_MODE_TYPE_TELEVISION;
  prefs=getSharedPreferences("guide11",0);
  createScanners();
  IntentFilter power=new IntentFilter(Intent.ACTION_SCREEN_OFF);
  power.addAction(Intent.ACTION_SCREEN_ON);power.addAction(Intent.ACTION_USER_PRESENT);
  if(Build.VERSION.SDK_INT>=33)registerReceiver(screenState,power,Context.RECEIVER_NOT_EXPORTED);
  else registerReceiver(screenState,power);
  screen=new FrameLayout(this);screen.setBackgroundColor(BG);setContentView(screen);
  getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
  page=box(true);screen.addView(page,-1,-1);
  page.setGravity(Gravity.TOP);
  page.setOnApplyWindowInsetsListener((v,i)->{
   int pad=dp(tv?42:16),top=dp(tv?18:12);
   v.setPadding(pad+i.getSystemWindowInsetLeft(),top+i.getSystemWindowInsetTop(),pad+i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;
  });
  LinearLayout top=box(false);
  TextView brand=txt("LYDIA",30,TEXT,true);brand.setTypeface(display);brand.setLetterSpacing(.02f);
  top.addView(brand);TextView live=txt("  ● LIVE  ",11,Color.WHITE,true);live.setBackground(pill(0xffcf161e,16));live.setGravity(17);
  LinearLayout.LayoutParams badge=new LinearLayout.LayoutParams(-2,dp(24));badge.leftMargin=dp(8);top.addView(live,badge);
  top.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));
  top.addView(button("•••",this::settings),-2,dp(44));page.addView(top,-1,dp(48));
  sites=box(false);page.addView(sites,-1,dp(64));
  site("Spor Ekranı","https://www.sporekrani.com/");
  site("OddAlerts",ODD);
  site("Live Soccer TV","https://www.livesoccertv.com/");
  LinearLayout tabs=box(false);
  heading=button("Spor Uluslararası",()->selectMenu(false));
  heading.setMaxLines(1);
  heading.setAutoSizeTextTypeUniformWithConfiguration(10,tv?16:14,1,android.util.TypedValue.COMPLEX_UNIT_SP);
  nationalTab=button("TR ULUSAL",()->selectMenu(true));
  matchTab=button("Canlı Maçlar",this::selectMatches);
  for(TextView tab:Arrays.asList(matchTab,heading,nationalTab)){
   tab.setPadding(dp(3),0,dp(3),0);tab.setMaxLines(1);
   tab.setAutoSizeTextTypeUniformWithConfiguration(9,tv?16:14,1,android.util.TypedValue.COMPLEX_UNIT_SP);
  }
  flex(tabs,matchTab,46);flex(tabs,heading,46);flex(tabs,nationalTab,46);page.addView(tabs,-1,dp(54));
  styleMenu();
  setupSearch();
  // Keep room for results when the on-screen keyboard shrinks the page.
  page.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
   int available=b-t-v.getPaddingTop()-v.getPaddingBottom();
   boolean typing=searchField.hasFocus()&&available<dp(330);
   sites.setVisibility(typing?View.GONE:View.VISIBLE);
   top.setVisibility(typing&&available<dp(240)?View.GONE:View.VISIBLE);
  });
  sub=txt("",13,MUTED,false);sub.setPadding(0,dp(5),0,dp(10));page.addView(sub);
  list=new RecyclerView(this);
  layout=new LinearLayoutManager(this);list.setLayoutManager(layout);
  list.setItemAnimator(null);list.setAdapter(adapter);
  empty=txt("",16,MUTED,false);empty.setGravity(17);
  FrameLayout body=new FrameLayout(this);body.addView(list);body.addView(empty);empty.setVisibility(View.GONE);
  page.addView(body,new LinearLayout.LayoutParams(-1,0,1));
  setupPlayer();render(true);
 }
 TextView matchTab;
 boolean matchesTab,refreshing;
 LiveFixtures board;
 String guideError="";
 final Runnable refreshGames=this::refreshGames;
 final Map<String,LiveFixtures.Fixture> displayed=new LinkedHashMap<>();
 void refreshGames(){
  handler.removeCallbacks(refreshGames);
  if(!matchesTab||!foreground||!resumed||refreshing||store.closed)return;
  GuideStore owner=store;
  refreshing=true;
  owner.fixtures(result->runOnUiThread(()->{
   if(owner!=store||owner.closed)return;
   board=result;guideError="";
   if(!stopped&&matchesTab)indexConflicts();
   if(matchesTab&&stopped)render(false);
  }),warning->runOnUiThread(()->{
   if(owner!=store||owner.closed)return;
   refreshing=false;guideError=warning;
   if(matchesTab&&stopped)render(false);
   if(matchesTab&&foreground)handler.postDelayed(refreshGames,board==null||!warning.isEmpty()?60000:Math.max(5000,60000-(System.currentTimeMillis()-board.updated)));
  }));
 }
 void selectMatches(){
  if(matchesTab){refreshGames();return;}
  matchesTab=true;national=false;styleMenu();
  searchField.setHint("Takım, lig veya kanal ara");
  query="";searchField.setText("");
  refreshGames();render(true);
 }
 // Suppress a shared URL when two separate live fixtures claim it.
 final Set<String> conflicts=new HashSet<>();
 List<Channel> outlets(LiveFixtures.Fixture f){
  List<Channel> result=new ArrayList<>();
  Map<String,Integer> best=new HashMap<>();
  for(String id:f.stations){
   Channel c=sessionChannels.get(id);
   if(c==null)continue;
   List<String> ready=check.allReady(c,conflicts);
   if(!ready.isEmpty()){result.add(c);best.put(id,check.height(ready.get(0)));}
  }
  result.sort(Comparator.comparingInt((Channel c)->c.national()?0:1)
    .thenComparingInt(c->-best.get(c.id))
    .thenComparingInt(c->f.confirmed.contains(c.id)?0:1).thenComparing(c->c.name));
  return result;
 }
 void indexConflicts(){
  conflicts.clear();
  Map<String,String> owner=new HashMap<>();
  if(board!=null&&System.currentTimeMillis()-board.updated<180000){
   for(LiveFixtures.Fixture f:board.games)for(String id:f.stations){
    Channel c=sessionChannels.get(id);if(c==null)continue;
    for(String u:c.urls.keySet()){
     String other=owner.putIfAbsent(u,f.id);
     if(other!=null&&!other.equals(f.id))conflicts.add(u);
    }
   }
  }
 }
 void drawMatches(boolean reset){
  indexConflicts();displayed.clear();
  searchIndex.keySet().removeIf(k->k.startsWith("match/"));
  if(board!=null&&System.currentTimeMillis()-board.updated<180000){
   for(LiveFixtures.Fixture f:board.games){
    List<Channel> channels=outlets(f);
    if(channels.isEmpty())continue;
    displayed.put(f.id,f);
    Channel best=channels.get(0);
    List<String> ready=check.allReady(best,conflicts);
    if(ready.isEmpty())continue;
    String url=ready.get(0);
    String meta=(f.confirmed.contains(best.id)?"EPG · ":"")+best.territory()+"  ·  "+best.name+(f.league.isEmpty()?"":" · "+f.league);
    StringBuilder search=new StringBuilder(f.title).append(f.league);
    for(Channel c:channels)search.append(c.searchText());
    searchIndex.put(f.id,Feeds.norm(search.toString()));
    Row row=new Row(f.id,meta,f.title,"▶ "+check.height(url)+"p\n"+channels.size()+" kanal",GREEN,()->openMatch(f.id,false));
    row.localMatch=channels.stream().anyMatch(Channel::national);
    menuRows.add(row);
   }
   menuRows.sort(Comparator.comparingInt(r->r.localMatch?0:1));
  }
  filterRows(reset);
 }
 void openMatch(String id,boolean options){
  LiveFixtures.Fixture f=displayed.get(id);
  if(f==null||board==null||System.currentTimeMillis()-board.updated>=180000){refreshGames();return;}
  List<Channel> channels=outlets(f);
  if(channels.isEmpty()){note("Yayın yenileniyor");return;}
  if(!options){
   Channel best=channels.get(0);
   List<String> ready=check.allReady(best,conflicts);
   if(!ready.isEmpty())playFixture(f,best,ready.get(0));return;
  }
  List<String> labels=new ArrayList<>(),links=new ArrayList<>();
  List<Channel> providers=new ArrayList<>();
  Set<String> unique=new HashSet<>();
  for(Channel c:channels)for(String url:check.allReady(c,conflicts)){
   if(!unique.add(url))continue;
   labels.add(c.name+" · "+check.height(url)+"p\n"+c.territory()+(f.confirmed.contains(c.id)?" · EPG":""));
   links.add(url);providers.add(c);
  }
  dialog().setTitle(f.title.replace("\n"," – ")).setItems(labels.toArray(new String[0]),(d,i)->{
   LiveFixtures.Fixture live=displayed.get(id);
   if(live!=null)playFixture(live,providers.get(i),links.get(i));
   else note("Maç artık listede yok");
  }).setNegativeButton("Kapat",null).show();
 }
 String fixtureId="";
 void playFixture(LiveFixtures.Fixture f,Channel c,String url){
  if(board==null||System.currentTimeMillis()-board.updated>=180000||
     !f.stations.contains(c.id)||check.height(url)<1080||conflicts.contains(url)){
   note("Yayın güncellendi. Tekrar seçin.");return;
  }
  choose(c,url);
  if(!stopped)fixtureId=f.id;
 }
 void streamVault(String url){
  if(check.height(url)<1080){note("Kaynak yeniden kontrol edilmeli");return;}
  Intent external=new Intent(Intent.ACTION_VIEW).setPackage("com.streamvault.app")
    .setDataAndType(android.net.Uri.parse(url),"application/vnd.apple.mpegurl");
  try{startActivity(external);}
  catch(ActivityNotFoundException|SecurityException unavailable){note("Uyumlu StreamVault sürümü bulunamadı");}
 }
 void styleMenu(){
  TextView active=matchesTab?matchTab:national?nationalTab:heading;
  for(TextView tab:Arrays.asList(matchTab,heading,nationalTab)){
   tab.setBackground(states(tab==active?ACCENT:PANEL));tab.setTextColor(tab==active?BG:TEXT);tab.setSelected(tab==active);
  }
 }
 void selectMenu(boolean next){
  if(!matchesTab&&national==next)return;
  matchesTab=false;handler.removeCallbacks(refreshGames);searchField.setHint("Kanal veya ülke ara");
  national=next;styleMenu();
  query="";
  if(searchField.length()>0)searchField.setText("");
  render(true);
 }
 final Map<String,String> services=new LinkedHashMap<>();
 void nationalServices(){
  if(!services.isEmpty())return;
  try{
   org.json.JSONObject json=new org.json.JSONObject(GuideStore.read(getAssets().open("tr_services.json")));
   for(Iterator<String> it=json.keys();it.hasNext();){
    String name=it.next(),url=json.getString(name);
    if(!url.startsWith("https://"))continue;
    Channel c=channel(sessionChannels,name,"tr");
    services.put(c.id,url);
   }
  }catch(Exception bad){android.util.Log.w("Lydia","Ulusal yayıncılar okunamadı");}
 }
 static boolean subscription(String url){return "https://app.ssportplus.com/".equals(url);}
 void openService(String name,String url){
  closePicker();
  try{
   Intent launch=null;
   if(subscription(url)){
    if(tv)launch=getPackageManager().getLeanbackLaunchIntentForPackage("com.ssportplus.dice");
    if(launch==null)launch=getPackageManager().getLaunchIntentForPackage("com.ssportplus.dice");
   }
   if(launch==null)launch=new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE);
   startActivity(launch);
  }catch(ActivityNotFoundException|SecurityException e){
   dialog().setTitle(name).setMessage("Yayıncı uygulaması veya tarayıcı gerekli.\n"+url).setPositiveButton("Tamam",null).show();
  }
 }
 void load(boolean force){
  if(loading||!foreground||loaded&&!force)return;
  nationalServices();
  loaded=false;
  if(force)freshEntry=true;
  boolean refreshSources=freshEntry;
  freshEntry=false;
  if(refreshSources&&stopped)closePicker();
  loading=true;
  if(refreshSources)render(false);
  GuideStore owner=store;
  owner.load(refreshSources,instant->runOnUiThread(()->{
   if(!foreground||owner!=store||isDestroyed()||isFinishing()||freshEntry)return;
   if(!instant.schedule.previous.isEmpty()||!instant.schedule.liveUntil.isEmpty()||!instant.schedule.next.isEmpty()){
    data.schedule=instant.schedule;
    if(stopped)render(false);
   }
   if(instant.pool.isEmpty()){
    if(data.date==0)data.guide.broadcasters.putAll(instant.guide.broadcasters);
    return;
   }
   data.mergeStations(instant.pool.values());
   Channel first=instant.pool.get(FIRST);
   if(!stopped){
    if(current!=null){
     scanBackups(instant.pool.get(current.id));
     updatePicker();resumeRecovery();
    }
    return;
   }
   if(first!=null)check.scan(Collections.singletonList(first));
   // Coalesce bursts of catalog results with completed measurements.
   check.notifySoon();
  }),result->runOnUiThread(()->{
   if(!foreground||owner!=store||isDestroyed()||isFinishing())return;
   loading=false;loaded=true;
   if(freshEntry){load(true);return;}
   error=result.success?"":"Kanal adresleri alınamadı";
   if(result.success||!data.hasAddresses()){
    result.mergeStations(data.pool.values());
    data=result;
   }
   scanStations();
   if(stopped)render(false);
   updatePicker();resumeRecovery();
  }));
 }
 void scanBackups(Channel incoming){
  if(!foreground||stopped||incoming==null||current==null||!current.id.equals(incoming.id))return;
  Channel backups=new Channel(current.name,current.region);
  if(current!=incoming)current.inheritMenu(incoming);
  backups.inheritMenu(incoming);
  incoming.urls.forEach((url,h)->{
   if(current!=incoming)current.urls.merge(url,h,Math::max);
   if(!url.equals(preparedStream)&&!tried.contains(url))backups.offer(url,h);
  });
  if(!backups.urls.isEmpty())check.scan(Collections.singletonList(backups));
 }
 void scanStations(){
  if(!foreground)return;
  if(!stopped&&current!=null){
   if(ready&&engine.isPlaying()&&engine.getVideoSize().height>=1080)
    recordPlaying();
   scanBackups(data.guide.broadcasters.get(current.id));
   scanBackups(data.pool.get(current.id));
   return;
  }
  Channel first=data.guide.broadcasters.get(FIRST);
  if(first!=null)check.scan(Collections.singletonList(first));
  scanLibrary(data.guide.broadcasters.values());
 }
 void setupSearch(){
  searchField=new EditText(this);
  searchField.setSingleLine();
  searchField.setHint("Kanal veya ülke ara");
  searchField.setHintTextColor(MUTED);searchField.setTextColor(TEXT);
  searchField.setTextSize(tv?18:16);
  searchField.setBackground(null);searchField.setPadding(dp(5),0,dp(5),0);
  searchField.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE
    |android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
  page.addView(searchField,-1,dp(46));
  View underline=new View(this);underline.setBackgroundColor(0xff655b58);
  page.addView(underline,-1,dp(2));
  searchField.setOnFocusChangeListener((v,focused)->underline.setBackgroundColor(focused?ACCENT:0xff655b58));
  searchField.addTextChangedListener(new android.text.TextWatcher(){
   public void beforeTextChanged(CharSequence s,int start,int count,int after){}
   public void onTextChanged(CharSequence s,int start,int before,int count){}
   public void afterTextChanged(android.text.Editable text){
    String next=Feeds.norm(text.toString());
    if(next.equals(query))return;
    query=next;
    if(stopped&&list!=null)filterRows(true);
   }
  });
 }
 void settings(){
  dialog().setTitle("Lydia Live  ·  12.1").setItems(new String[]{"M3U listesi ekle","Kişisel listeleri kaldır","Kare hızı uyumu  ·  "+(matchFps()?"Açık":"Kapalı"),"Tarama durumu","XMLTV rehberi seç","XMLTV rehberini kaldır"},(d,i)->{
   if(i==4)try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION),12);}
   catch(Exception e){note("Dosya seçici bulunamadı");}
   if(i==5)xmlFile(null);
   if(i==0)try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION),11);}
   catch(Exception e){note("Dosya seçici bulunamadı");}
   if(i==1)dialog().setTitle("Tüm kişisel listeler kaldırılsın mı?").setMessage("Cihazdaki dosyalar korunur.").setPositiveButton("Kaldır",(x,y)->documents(null)).setNegativeButton("Vazgeç",null).show();
   if(i==2){toggleFps();note(matchFps()?"Uyum açık":"Uyum kapalı");}
   if(i==3){
    Map<String,Channel> known=new LinkedHashMap<>(data.pool);
    known.putAll(data.guide.broadcasters);
    Collection<Channel> stations=known.values();
    Set<String> addresses=new HashSet<>();
    for(Channel c:stations)addresses.addAll(c.urls.keySet());
    Map<String,Integer> failures=new TreeMap<>();
    for(String url:addresses){
     SignalCheck.Signal measurement=check.results.get(url);
     if(measurement==null||measurement.height>=1080||check.pending.contains(url))continue;
     String reason=measurement.decoderTried?measurement.decoderReason:measurement.reason;
     if(reason.endsWith("p ölçüldü"))reason="1080p altında";
     failures.merge(reason.isEmpty()?"Doğrulanamadı":reason,1,Integer::sum);
    }
    StringBuilder detail=new StringBuilder();
    failures.forEach((reason,count)->detail.append("\n").append(reason).append(" · ").append(count));
    int linked=0,verified=0,sources=0;
    for(Channel c:stations){
     if(!c.urls.isEmpty())linked++;
     int count=check.allReady(c,Collections.emptySet()).size();
     if(count>0){verified++;sources+=count;}
    }
    int eligible=0,filtered=0,available=0;
    long now=System.currentTimeMillis();
    for(Channel station:stations){
     if(!station.inMenu(national)||station.urls.isEmpty())continue;
     if(football.rank(station,data.schedule,now)==FootballChannels.HIDDEN){filtered++;continue;}
     eligible++;
     if(check.best(station)>=1080)available++;
    }
    String tab=(matchesTab?"Canlı Maçlar · "+displayed.size()+" izlenebilir\n":"")+(national?"TR ULUSAL":"Spor Uluslararası")+"\n"+eligible+" adresli kanal · "+available+" doğrulandı"+
     (national?"":"\n"+filtered+" kanal futbol filtresinin dışında")+"\n\nTüm sekmeler\n";
    int checked=0,waiting=0;
    for(String address:addresses){
     if(check.pending.contains(address)||check.backoff.contains(address))waiting++;
     else if(check.results.containsKey(address))checked++;
    }
    androidx.media3.exoplayer.analytics.PlaybackStats playback=stats.getCombinedPlaybackStats();
    StringBuilder diagnostics=new StringBuilder("\nOynatıcı ölçümü · ").append(verifier.passed()).append(" başarılı · ")
     .append(verifier.missed()).append(" doğrulanamadı").append(verifier.busy()?" · ölçülüyor":"")
     .append("\nYeniden arabelleğe alma · ").append(playback.totalRebufferCount)
     .append("\nAtlanan kare · ").append(playback.totalDroppedFrames);
    if(playback.getMeanJoinTimeMs()>=0)diagnostics.append("\nOrtalama açılış · ").append(playback.getMeanJoinTimeMs()).append(" ms");
    new TreeMap<>(store.guideHealth).forEach((source,status)->diagnostics.append("\n").append(source).append(" · ").append(status));
    diagnostics.append("\nEşzamanlı kare kontrolü · ").append(verifier.active()).append("/").append(verifier.capacity(this));
    diagnostics.append(check.audit(addresses)).append(watch.summary());
    dialog().setTitle("Kaynak durumu").setMessage(tab+stations.size()+" kanal\n"+linked+" adres eşleşmesi\n"+verified+" doğrulanmış kanal · "+sources+" kaynak\n"+checked+" adres kontrol edildi · "+waiting+" sırada veya ölçülüyor"+detail+"\n\n"+data.guides+" rehber yanıtı\n"+data.failed+" erişim sorunu\n"+data.pool.size()+" kanal kaydı\n\n"+error+diagnostics)
     .setNeutralButton("Adres denetimi",(d2,i2)->auditStations(stations)).setPositiveButton("Tamam",null).show();
   }
  }).show();
 }
 void auditStations(Collection<Channel> stations){
  List<String> rows=new ArrayList<>();
  for(Channel c:stations){
   int index=0;
   for(String u:c.urls.keySet()){
    String stage=verifier.contains(u)?"Kare ölçülüyor":check.stage(u);
    rows.add(c.name+" · "+c.region.toUpperCase(Locale.ROOT)+" · "+(++index)+"\n"+StreamFormat.name(u)+" · "+stage);
   }
  }
  Collections.sort(rows,String.CASE_INSENSITIVE_ORDER);
  dialog().setTitle("Adres denetimi · "+rows.size()).setItems(rows.toArray(new String[0]),null)
   .setPositiveButton("Tamam",null).show();
 }
 void documents(Intent selection){
  Set<String> docs=GuideStore.documents(prefs);
  if(selection==null){
   for(String doc:docs)if(!doc.equals(prefs.getString("xmltv","")))try{getContentResolver().releasePersistableUriPermission(android.net.Uri.parse(doc),Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}
   docs.clear();
  }else{
   Set<android.net.Uri> uris=new LinkedHashSet<>();
   if(selection.getData()!=null)uris.add(selection.getData());
   ClipData clip=selection.getClipData();
   if(clip!=null)for(int i=0;i<clip.getItemCount();i++)uris.add(clip.getItemAt(i).getUri());
   for(android.net.Uri uri:uris)if(uri!=null)try{
    getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);
    docs.add(uri.toString());
   }catch(SecurityException e){note("Bir dosya için kalıcı okuma izni alınamadı");}
  }
  prefs.edit().remove("personal").putStringSet("playlists",docs).apply();
  if(selection==null){
   sessionChannels.clear();services.clear();menuRows.clear();searchIndex.clear();data=new GuideStore.Result();check.restart();render(false);
  }
  if(loading)freshEntry=true;
  else load(true);
 }
 void xmlFile(android.net.Uri uri){
  String old=prefs.getString("xmltv","");
  try{
   if(uri!=null)getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);
   prefs.edit().putString("xmltv",uri==null?"":uri.toString()).apply();
  }catch(SecurityException bad){note("Rehber okuma izni alınamadı");return;}
  if(!old.isEmpty()&&!old.equals(String.valueOf(uri))&&!GuideStore.documents(prefs).contains(old))
   try{getContentResolver().releasePersistableUriPermission(android.net.Uri.parse(old),Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(SecurityException ignored){}
  board=null;note(uri==null?"XMLTV kaldırıldı":"XMLTV seçildi");
  if(matchesTab){render(false);refreshGames();}
 }
 @Override protected void onActivityResult(int id,int result,Intent data){
  super.onActivityResult(id,result,data);
  if(id==12&&result==RESULT_OK&&data!=null&&data.getData()!=null)xmlFile(data.getData());
  if(id==11&&result==RESULT_OK&&data!=null)documents(data);
 }
 void note(String msg){Toast.makeText(this,msg,Toast.LENGTH_SHORT).show();}
 static final class Row {
  boolean localMatch;
  String id,station,meta,title,tag;int color;Runnable action;
  Row(String key,String m,String h,String t,int c,Runnable r){station=id=key;meta=m;title=h;tag=t;color=c;action=r;}
 }
 static final class Entry {
  final String id,title,tag,meta;
  final int number,color;
  Entry(Row r,int n){id=r.id;title=r.title;tag=r.tag;meta=r.meta;number=n;color=r.color;}
 }
 static final DiffUtil.ItemCallback<Entry> DIFF=new DiffUtil.ItemCallback<Entry>(){
  public boolean areItemsTheSame(Entry a,Entry b){return a.id.equals(b.id);}
  public boolean areContentsTheSame(Entry a,Entry b){
   return a.color==b.color&&a.number==b.number&&a.meta.equals(b.meta)&&a.title.equals(b.title)&&a.tag.equals(b.tag);
  }
 };
 final androidx.recyclerview.widget.ListAdapter<Entry,StationHolder> adapter=
  new androidx.recyclerview.widget.ListAdapter<Entry,StationHolder>(DIFF){
   public StationHolder onCreateViewHolder(ViewGroup parent,int type){return new StationHolder(box(false));}
   public void onBindViewHolder(StationHolder holder,int position){holder.bind(getItem(position));}
  };
 final class StationHolder extends RecyclerView.ViewHolder {
  final TextView number,meta,title,tag;
  final View dot;
  String key;
  StationHolder(LinearLayout wrap){
   super(wrap);
   wrap.setLayoutParams(new RecyclerView.LayoutParams(-1,-2));
   wrap.setPadding(0,dp(4),0,dp(4));wrap.setFocusable(true);wrap.setBackground(states(BG));
   wrap.setOnClickListener(v->{for(Row r:items)if(r.id.equals(key)){r.action.run();return;}});
   wrap.setOnLongClickListener(v->{
    for(Row r:items)if(r.id.equals(key)){
     if(matchesTab){openMatch(key,true);return true;}
     Channel c=visibleChannels.get(r.station);
     if(c==null||check.ready(c).isEmpty())return false;
     showAlternatives(c);return true;
    }
    return false;
   });
   LinearLayout card=box(false);card.setPadding(dp(8),dp(11),dp(6),dp(11));
   number=txt("",tv?31:26,0xff887b76,true);number.setTypeface(display);
   number.setPadding(0,0,dp(10),0);card.addView(number);
   LinearLayout left=box(true);
   meta=txt("",12,ACCENT,true);meta.setMaxLines(2);meta.setPadding(0,0,0,dp(7));left.addView(meta);
   title=txt("",tv?22:19,TEXT,true);title.setTypeface(display);title.setLineSpacing(dp(3),1);left.addView(title);
   card.addView(left,new LinearLayout.LayoutParams(0,-2,1));
   tag=txt("",13,TEXT,true);tag.setGravity(17);tag.setBackground(pill(PANEL,9));tag.setPadding(dp(8),dp(10),dp(8),dp(10));
   LinearLayout badge=box(false);badge.setBackground(pill(PANEL,9));
   badge.setPadding(dp(10),0,0,0);
   dot=new View(Main.this){
    @Override protected void onDraw(Canvas canvas){
     long now=SystemClock.uptimeMillis();
     boolean animate=android.animation.ValueAnimator.areAnimatorsEnabled()&&hasWindowFocus()&&isShown();
     float strength=animate?(float)(.5+.5*Math.cos(now*Math.PI/900)):1f;
     paint.setColor(GREEN);
     float center=getWidth()/2f;
     paint.setAlpha((int)(22+42*strength));
     canvas.drawCircle(center,center,center*(.7f+.3f*strength),paint);
     paint.setAlpha((int)(106+149*strength));
     canvas.drawCircle(center,center,center*.54f,paint);
     if(animate)postInvalidateDelayed(50);
    }
    final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    @Override public void onWindowFocusChanged(boolean focus){
     super.onWindowFocusChanged(focus);if(focus)invalidate();
    }
   };
   dot.setContentDescription("Canlı");
   badge.addView(dot,dp(14),dp(14));badge.addView(tag);
   card.addView(badge);wrap.addView(card,-1,-2);
  }
  void bind(Entry r){
   key=r.id;number.setText(String.format(Locale.ROOT,"%02d",r.number));
   meta.setText(r.meta);title.setText(r.title.toUpperCase(key.startsWith("tr/")?new Locale("tr"):Locale.ROOT));
   tag.setText(r.tag);tag.setTextColor(r.color==GREEN?TEXT:r.color);
   dot.setVisibility(r.color==GREEN?View.VISIBLE:View.GONE);
  }
 }
 void site(String name,String url){
  TextView link=button(name+" ↗",()->{
   if(resumed&&foreground&&stopped){
    visitingGuide=true;
    GuideVisitService.begin(this);
   }
   try{
    startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE));
   }catch(ActivityNotFoundException|SecurityException unavailable){
    endGuideVisit();
    dialog().setTitle(name).setMessage("Bu cihazda bağlantı açılamadı. Tarayıcıdan ziyaret edebilirsiniz.\n\n"+url)
     .setPositiveButton("Tamam",null).show();
   }
  });
  link.setContentDescription(name+" sitesini aç");
  link.setPadding(dp(3),0,dp(3),0);link.setMaxLines(2);
  link.setAutoSizeTextTypeUniformWithConfiguration(10,tv?16:13,1,android.util.TypedValue.COMPLEX_UNIT_SP);
  flex(sites,link,48);
 }
 // Re-evaluate time windows from the existing guide, without reloading catalogs.
 String scanProgress="";
 final Runnable updateProgramme=()->{if(foreground&&resumed&&stopped&&!national)render(false);};
 void scanLibrary(Collection<Channel> stations){
  if(!foreground||check.libraryFull())return;
  long now=System.currentTimeMillis();
  Set<String> focus=matchesTab&&board!=null&&now-board.updated<180000?board.broadcasts:Collections.emptySet();
  check.scan(check.nextStations(stations,football,data.schedule,national,now,focus),true);
 }
 final Runnable recheck=this::recheckSources;
 void recheckSources(){
  if(!foreground||!resumed)return;
  if(stopped)render(false);
  else if(current!=null){
   scanBackups(current);
   handler.postDelayed(recheck,60000);
  }
 }
 void verifyNext(List<Channel> channels){
  if(!foreground||!resumed||!stopped||check.closed)return;
  int capacity=verifier.capacity(this);
  while(verifier.active()<capacity){
  String best=null;int priority=-1;long now=System.currentTimeMillis();
  for(Channel c:channels){
   if(c.urls.isEmpty())continue;
   boolean live=board!=null&&now-board.updated<180000&&board.broadcasts.contains(c.id);
   if(!live&&football.rank(c,data.schedule,now)==FootballChannels.HIDDEN)continue;
   int tier=-1;
   for(String url:c.urls.keySet()){
    SignalCheck.Signal s=check.results.get(url);
    if(s==null||s.decoderTried||s.decoderTarget<1080||verifier.contains(url)||check.pending.contains(url)||!check.canMeasure(url))continue;
    if(tier<0)tier=(live?20000:0)+(check.best(c)==0?10000:0);
    int rank=tier+s.decoderTarget+(picked!=null&&picked.id.equals(c.id)?50000:0)
      -(verifier.sharesHost(url)?5000:0);
    if(rank>priority){priority=rank;best=url;}
   }
  }
  if(best==null||!verifier.start(this,check,best))break;
  }
 }
 void render(boolean reset){
  if(!stopped||isDestroyed())return;
  if(visitingGuide&&!resumed){
   scanLibrary(data.pool.values());
   return;
  }
  Map<String,Channel> source=new LinkedHashMap<>(data.guide.broadcasters);
  for(Channel c:data.pool.values()){
   if(c.urls.isEmpty())continue;
   Channel existing=source.putIfAbsent(c.id,c);
   if(existing!=null&&existing!=c){
    c.urls.forEach((url,h)->existing.urls.merge(url,h,Math::max));
    existing.inheritMenu(c);
   }
  }
  ArrayList<Channel> channels=new ArrayList<>(source.values());
  // Keep discovery independent of the visible list, including during a search.
  scanLibrary(channels);
  verifyNext(channels);
  handler.removeCallbacks(recheck);
  if(resumed&&foreground)handler.postDelayed(recheck,60000);
  scanProgress=check.progress(channels,football,data.schedule,national,loading,System.currentTimeMillis());
  // Discover across both menus. Keep the row even when the last URL later fails.
  for(Channel c:channels){
   if(c.urls.isEmpty())continue;
   Channel saved=sessionChannels.get(c.id);
   if(saved==null){
    if(check.best(c)<1080)continue;
    saved=new Channel(c.name,c.region);
    sessionChannels.put(c.id,saved);
   }
   saved.urls.putAll(c.urls);
   saved.guides.addAll(c.guides);
   saved.inheritMenu(c);
  }
  channels=new ArrayList<>(sessionChannels.values());
  long now=System.currentTimeMillis();
  channels.removeIf(c->!c.inMenu(national)||football.rank(c,data.schedule,now)==FootballChannels.HIDDEN);
  menuRows.clear();
  handler.removeCallbacks(updateProgramme);
  if(matchesTab){drawMatches(reset);return;}
  if(foreground&&!national&&(!data.schedule.liveUntil.isEmpty()||!data.schedule.next.isEmpty()))
   handler.postDelayed(updateProgramme,60000);
  if(national){
   // Pin the requested channel. Unreported stations retain their catalog order.
   channels.sort(Comparator.comparingInt((Channel c)->FIRST.equals(c.id)?0:1)
    .thenComparingInt(c->-audience.getOrDefault(c.id,-1))
    .thenComparingInt(c->c.nationalOrder));
  }else{
   channels.sort(Comparator.comparingInt((Channel c)->football.rank(c,data.schedule,now))
    .thenComparingInt(c->c.region.length()==2?0:1)
    .thenComparing(c->countryLabels.computeIfAbsent(c.region,k->c.country()),countryOrder)
    .thenComparing(c->c.region));
  }
  for(Channel c:channels){
   List<String> links=check.allReady(c,Collections.emptySet());
   String tag=links.isEmpty()?(!Collections.disjoint(c.urls.keySet(),check.pending)?"Ölçülüyor":"Tekrar dene")
    :"▶ "+check.results.get(links.get(0)).height+"p"+(links.size()>1?"\n"+links.size()+" bağlantı":"");
   String service=services.get(c.id);
   if(links.isEmpty()&&service!=null)tag=subscription(service)?"S Sport Plus ↗":"Yayıncı ↗";
   searchIndex.computeIfAbsent(c.id,k->Feeds.norm(c.searchText()));
   String meta=c.territory();
   if(links.isEmpty()&&service!=null)meta+=subscription(service)?" · Abonelik":" · Resmî site";
   int rank=football.rank(c,data.schedule,now);
   if(rank==FootballChannels.LIVE)meta="Rehberde canlı maç  ·  "+meta;
   else if(rank==FootballChannels.SOON)meta="Yakında maç  ·  "+meta;
   if(!c.guides.isEmpty())meta+="  ·  "+String.join(" • ",c.guides);
   if(national&&FIRST.equals(c.id)){
    List<String> top=check.featured(c);
    if(!top.isEmpty()){
     Map<String,Integer> hosts=new LinkedHashMap<>();
     for(String url:top){
      SignalCheck.Signal sig=check.results.get(url);
      String host=check.host(url);
      boolean extra=hosts.containsKey(host);
      hosts.putIfAbsent(host,hosts.size()+1);
      String detail=c.territory()+"  ·  Sunucu "+hosts.get(host)+(extra?"  ·  Yedek":"")+(sig.rate>0?"  ·  "+sig.rate+" kbps":"");
      Row row=new Row(c.id,detail,c.name,"▶ "+sig.height+"p\n"+fpsText(sig.fps),GREEN,()->choose(c,url));
      row.id=c.id+"#"+url;
      menuRows.add(row);
     }
     continue;
    }
   }
   menuRows.add(new Row(c.id,meta,c.name,tag,links.isEmpty()?MUTED:GREEN,()->showAlternatives(c)));
  }
  filterRows(reset);
 }
 // Keystrokes filter the last rendered menu without touching the discovery queue.
 void filterRows(boolean reset){
  int first=layout.findFirstVisibleItemPosition();
  View top=layout.findViewByPosition(first);
  int y=top==null?0:top.getTop();
  List<Entry> old=adapter.getCurrentList();
  String anchor=first>=0&&first<old.size()?old.get(first).id:"";
  items.clear();visibleChannels.clear();
  for(Row row:menuRows){
   if(!query.isEmpty()&&!searchIndex.get(row.station).contains(query))continue;
   items.add(row);
   Channel item=sessionChannels.get(row.station);
   if(item!=null)visibleChannels.put(row.station,item);

  }
  boolean scanning=loading||verifier.busy()||!check.pending.isEmpty()||!check.backoff.isEmpty()||data.date==0&&error.isEmpty();
  if(matchesTab){
   int total=board==null?0:board.games.size();
   sub.setText(items.size()+" maç · Basılı tutarak yayın seç"+(guideError.isEmpty()?"":" · "+guideError));
   empty.setText(!query.isEmpty()?"Aramayla eşleşen maç yok":!guideError.isEmpty()?guideError:
     board==null?"Maç rehberi güncelleniyor…":total==0?"Şu an rehberde canlı maç yok":
     total+" canlı maç · "+(scanning?"Yayınlar aranıyor…":"1080p yayın doğrulanamadı"));
  }else{
  int count=visibleChannels.size();
  String availability="";
  if(national&&!services.isEmpty()){
   int playable=0;
   for(Channel station:visibleChannels.values())if(check.best(station)>=1080)playable++;
   availability=" · "+playable+" doğrulandı";
  }
  sub.setText(count+" kanal"+availability+(!items.isEmpty()&&!items.get(0).station.equals(items.get(0).id)?" · Kaynaklar için basılı tut":"")+(scanProgress.isEmpty()?(scanning?" · Taranıyor…":""):" · "+scanProgress)
   +(error.isEmpty()?"":"  ·  "+error));
  empty.setText(!query.isEmpty()?"Aramayla eşleşen kanal yok":
   scanning?"1080p ve üzeri yayınlar aranıyor…":!error.isEmpty()?error:
   national?"Şu an 1080p ve üzeri yayın doğrulanamadı":"Şu an 1080p ve üzeri futbol kanalı doğrulanamadı");
  }
  empty.setVisibility(items.isEmpty()?View.VISIBLE:View.GONE);
  ArrayList<Entry> next=new ArrayList<>(items.size());
  for(Row row:items)next.add(new Entry(row,next.size()+1));
  adapter.submitList(next,()->{
   if(isDestroyed()||list.getScrollState()!=RecyclerView.SCROLL_STATE_IDLE)return;
   if(reset)layout.scrollToPositionWithOffset(0,0);
   else if(!tv&&top!=null&&top.getTop()==y&&layout.findFirstVisibleItemPosition()==first&&(first>0||y<0)){
    for(Entry row:next)if(row.id.equals(anchor)){
     if(row.number-1!=first)layout.scrollToPositionWithOffset(row.number-1,y);
     break;
    }
   }
  });
 }
 String requested;
 LinearLayout choices;
 Channel picked;
 String menuKey="";
 void closePicker(){
  if(picker!=null)picker.dismiss();
  picker=null;picked=null;choices=null;menuKey="";
 }
 void showAlternatives(Channel c){
  if(recovering)return;
  closePicker();picked=c;
  ScrollView scroll=new ScrollView(this);
  choices=box(true);choices.setPadding(dp(16),dp(10),dp(16),dp(12));
  scroll.addView(choices);
  picker=dialog().setView(scroll).setNegativeButton("Kapat",null).setPositiveButton("Tekrar tara",null).create();
  picker.setOnDismissListener(d->{
   if(d==picker){picker=null;picked=null;choices=null;menuKey="";if(!stopped)reveal();}
  });
  picker.show();
  Window window=picker.getWindow();
  if(window!=null){
   window.setBackgroundDrawable(pill(BG,22));
   window.setGravity(tv?Gravity.CENTER:Gravity.BOTTOM);
   window.setLayout(Math.min(dp(540),getResources().getDisplayMetrics().widthPixels),-2);
  }
  picker.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
   if(picked==null)return;
   if(picked.urls.isEmpty())return;
   check.retry(picked);updatePicker();
  });
  if(!stopped&&ready&&engine.isPlaying()&&engine.getVideoSize().height>=1080)
   recordPlaying();
  if(check.best(c)==0)check.retry(c);
  else if(foreground){
   // Check outstanding backups without resetting confirmed or in-flight results.
   check.scan(Collections.singletonList(c));
  }
  updatePicker();
 }
 static String fpsText(float fps){
  return fps<=0?"FPS bilinmiyor":(fps==Math.round(fps)?String.valueOf(Math.round(fps)):String.format(Locale.ROOT,"%.2f",fps))+" fps";
 }
 void updatePicker(){
  if(picker==null||picked==null||!picker.isShowing())return;
  Channel c=stopped?visibleChannels.get(picked.id):current;
  if(c==null&&stopped)c=data.guide.broadcasters.get(picked.id);
  if(c==null&&stopped)c=data.pool.get(picked.id);
  if(c==null||!c.id.equals(picked.id)){closePicker();return;}
  picked=c;
  List<String> links=check.allReady(c,Collections.emptySet());
  int pending=0,active=0;List<String> probes=new ArrayList<>();
  Map<String,Integer> failed=new LinkedHashMap<>();
  for(String url:c.urls.keySet()){
   SignalCheck.Signal signal=check.valid(url);
   if(verifier.contains(url)){pending++;active++;continue;}
   if(check.pending.contains(url)){pending++;if(check.active.contains(url))active++;}
   else if(check.canMeasure(url)){probes.add(url);if(signal.decoderTried)failed.merge(signal.decoderReason,1,Integer::sum);}
   else if(signal==null||signal.height<1080){
    if(signal==null)signal=check.results.get(url);
    String reason=NetworkPolicy.expired(url,System.currentTimeMillis())?"Adres süresi doldu":signal==null?"Ölçüm bekliyor":signal.reason;
    failed.merge(reason,1,Integer::sum);
   }
  }
  probes.sort(Comparator.comparingInt((String url)->-check.results.get(url).decoderTarget));
  StringBuilder signature=new StringBuilder();
  for(String url:links){
   SignalCheck.Signal s=check.results.get(url);
   signature.append(url).append('|').append(s.height).append('|').append(s.rate).append('|').append(s.fps).append('|').append(check.history.summary(url));
  }
  String key=signature.toString()+probes+pending+"|"+active+failed.toString()+preparedStream+loading;
  if(menuKey.equals(key))return;
  menuKey=key;
  View focus=choices.findFocus();Object tag=focus==null?null:focus.getTag();
  choices.removeAllViews();
  TextView heading=txt(c.name,tv?24:21,TEXT,true);choices.addView(heading);
  String status=c.urls.size()+" aday  ·  "+links.size()+" doğrulandı  ·  "+check.ready(c).size()+" sunucu";
  if(active>0)status+="  ·  "+active+" ölçülüyor";
  if(pending>active)status+="  ·  "+(pending-active)+" sırada";
  TextView summary=txt(c.territory()+"  ·  "+status,13,links.isEmpty()?MUTED:GREEN,true);
  summary.setPadding(0,dp(6),0,dp(14));choices.addView(summary);
  Map<String,Integer> hosts=new LinkedHashMap<>();
  for(String url:links){
   SignalCheck.Signal signal=check.results.get(url);
   String host=check.host(url);
   boolean extra=hosts.containsKey(host);
   hosts.putIfAbsent(host,hosts.size()+1);
   boolean playing=!stopped&&preparedStream.equals(url);
   String info=StreamFormat.name(url)+" · Sunucu "+hosts.get(host)+(extra?"  ·  Yedek":"")+(signal.rate>0?"  ·  "+signal.rate+" kbps":"");
   TextView row=button((playing?"●  İzleniyor   ":"▶   ")+signal.height+"p  ·  "+fpsText(signal.fps)+"\n"+info,()->{
    Channel selectedChannel=picked;
    if(selectedChannel==null||!selectedChannel.urls.containsKey(url)||check.height(url)<1080){menuKey="";updatePicker();return;}
    closePicker();
    if(!playing)choose(selectedChannel,url);else reveal();
   });
   row.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);row.setTag(url);row.setTextColor(playing?GREEN:TEXT);
   LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(66));lp.bottomMargin=dp(7);
   choices.addView(row,lp);
   String history=check.history.summary(url);
   if(!history.isEmpty()){
    TextView line=txt(history,12,MUTED,false);
    line.setPadding(dp(6),0,0,dp(10));choices.addView(line);
   }
   if(url.equals(tag)||tv&&url.equals(links.get(0))&&!links.contains(tag))row.requestFocus();
  }
  if(!links.isEmpty()){
   TextView vault=button("StreamVault’ta aç ↗",()->{
    String[] labels=new String[links.size()];
    for(int i=0;i<links.size();i++){
     String url=links.get(i);
     labels[i]="Sunucu "+hosts.get(check.host(url))+" · "+check.height(url)+"p · "+(i+1);
    }
    dialog().setTitle("Yayın adresi StreamVault ile paylaşılacak").setItems(labels,(d,i)->streamVault(links.get(i)))
     .setNegativeButton("Vazgeç",null).show();
   });
   vault.setTextSize(13);choices.addView(vault,-1,dp(48));
  }
  String service=services.get(c.id),serviceName=c.name;
  if(stopped&&service!=null){
   boolean paid=subscription(service);
   TextView site=button(paid?"S Sport Plus’ı aç ↗":"Resmî yayın sayfası ↗",()->openService(serviceName,service));
   choices.addView(site,-1,dp(54));
   if(tv&&links.isEmpty())site.requestFocus();
   if(paid)choices.addView(txt("S Sport Plus aboneliği gerekebilir. Açılan uygulamada kanalı seçin.",13,MUTED,false));
  }
  if(stopped&&!probes.isEmpty()){
   choices.addView(txt("Ön ölçüm alınamadı. Görüntü yalnızca 1080p ve üzerindeyse açılır.",13,MUTED,false));
   int sequence=0;
   for(String url:probes){
    TextView measure=button("Oynatıcıyla ölç  ·  "+(++sequence),()->{
     Channel item=picked;
     if(item==null||!item.urls.containsKey(url)||!check.canMeasure(url)){menuKey="";updatePicker();return;}
     closePicker();choose(item,url);
    });
    measure.setTag(url);
    choices.addView(measure,-1,dp(52));
   }
  }
  if(c.urls.isEmpty())choices.addView(txt(loading?"Listeler yenileniyor…":"Bu kanal için henüz yayın adresi yok.",15,MUTED,false));
  else if(links.isEmpty()&&pending>0)choices.addView(txt("1080p ve üzeri yayınlar aranıyor…",15,MUTED,false));
  for(Map.Entry<String,Integer> reason:failed.entrySet())
   choices.addView(txt(reason.getKey()+"  ·  "+reason.getValue(),13,MUTED,false));
 }
 void choose(Channel c,String url){
  if((check.height(url)<1080&&!check.canMeasure(url))||!c.urls.containsKey(url)){showAlternatives(c);return;}
  fixtureId="";recovering=false;renewed=false;current=c;requested=url;tried.clear();
  advance();
 }
 List<String> alternatives(){
  List<String> all=check.allReady(current,tried);
  if(!fixtureId.isEmpty()){
   all.removeAll(conflicts);
   if(board!=null&&System.currentTimeMillis()-board.updated<180000)
    for(LiveFixtures.Fixture f:board.games)if(f.id.equals(fixtureId)&&!f.stations.contains(current.id))all.clear();
  }
  if(!tried.isEmpty()){
   Set<String> used=new HashSet<>();
   for(String url:tried)used.add(check.host(url));
   // Stable partition preserves quality order within each group.
   all.sort(Comparator.comparingInt(url->used.contains(check.host(url))?1:0));
  }
  return all;
 }
 boolean recovering,renewed;
 void resumeRecovery(){
  if(!recovering||stopped||!foreground)return;
  if(!alternatives().isEmpty()){recovering=false;advance();return;}
  if(loading)return;
  if(Collections.disjoint(check.pending,current.urls.keySet())){
   recovering=false;stopVideo();note("Yeni bir 1080p kaynak doğrulanamadı");
  }
 }
 void advance(){
  verifier.cancel();
  List<String> all=alternatives();
  if(requested!=null&&(all.remove(requested)||check.canMeasure(requested)))all.add(0,requested);
  requested=null;
  if(all.isEmpty()&&!fixtureId.isEmpty()&&board!=null&&System.currentTimeMillis()-board.updated<180000){
   LiveFixtures.Fixture fixture=null;
   for(LiveFixtures.Fixture game:board.games)if(game.id.equals(fixtureId)){fixture=game;break;}
   if(fixture!=null)for(Channel other:outlets(fixture)){
    List<String> extra=check.allReady(other,tried);extra.removeAll(conflicts);
    if(!extra.isEmpty()){current=other;all=extra;break;}
   }
  }
  if(all.isEmpty()){
   boolean awaiting=loading||!Collections.disjoint(check.pending,current.urls.keySet());
   boolean known=data.guide.broadcasters.containsKey(current.id)||data.pool.containsKey(current.id);
   if(!foreground||!known||(renewed&&!awaiting)){
    stopVideo();note("Başka 1080p kaynak doğrulanamadı");return;
   }
   boolean retryAllowed=!renewed;
   renewed=true;recovering=true;ready=false;int recoveryId=++playId;
   engine.stop();mask.setVisibility(View.VISIBLE);quality.setText(label+"  ·  Yeni kaynak aranıyor…");
   if(retryAllowed){tried.clear();check.retry(current);}
   resumeRecovery();
   handler.postDelayed(()->{
    if(recovering&&playId==recoveryId){stopVideo();note("Kaynak yenileme zaman aşımına uğradı");}
   },45000);
   return;
  }
  String url=all.get(0);tried.add(url);
  int token=++playId;stopped=false;ready=false;label=current.name;preparedStream=url;
  page.setVisibility(View.GONE);cinema.setVisibility(View.VISIBLE);reveal();
  bufferEpoch++;bufferSince=lastJump=0;windowRetried=false;
  frameSeen=false;sizeToken++;stationTitle.setText(label);
  mask.setVisibility(View.VISIBLE);busy.setVisibility(View.VISIBLE);pause.requestFocus();quality.setText("Görüntü kontrol ediliyor…");
  getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  screen.setSystemUiVisibility(5894);
  engine.stop();engine.setVolume(0);
  engine.setTrackSelectionParameters(engine.getTrackSelectionParameters().buildUpon().clearOverridesOfType(C.TRACK_TYPE_VIDEO)
    .setViewportSize(Integer.MAX_VALUE,Integer.MAX_VALUE,true).setMinVideoSize(0,1080).setForceHighestSupportedBitrate(false).build());
  engine.setMediaItem(StreamFormat.item(url));engine.prepare();engine.play();
  scanBackups(current);
  handler.removeCallbacks(recheck);
  if(foreground&&resumed)handler.postDelayed(recheck,60000);
  handler.postDelayed(()->{if(playId==token&&!ready&&!stopped)failed();},15000);
 }
 void failed(){
  if(stopped||recovering)return;
  closePicker();check.record(preparedStream,0,0);
  int token=++playId;ready=false;engine.setVolume(0);mask.setVisibility(View.VISIBLE);
  handler.post(()->{if(playId==token&&!stopped)advance();});
 }
 void setupPlayer(){
  cinema=new FrameLayout(this);cinema.setBackgroundColor(Color.BLACK);cinema.setVisibility(View.GONE);screen.addView(cinema,-1,-1);
  surface=new SurfaceView(this);cinema.addView(surface,new FrameLayout.LayoutParams(-1,-1,17));
  mask=new View(this);mask.setBackgroundColor(Color.BLACK);cinema.addView(mask,-1,-1);
  engine=PlaybackService.acquire(this);engine.addAnalyticsListener(stats);engine.setVideoSurfaceView(surface);engine.addListener(this);
  frameSync=new TvFrameSync(surface,engine,matchFps());
  busy=new ProgressBar(this);
  busy.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(GREEN));
  cinema.addView(busy,new FrameLayout.LayoutParams(dp(42),dp(42),Gravity.CENTER));
  controls=box(true);controls.setPadding(dp(tv?36:16),dp(36),dp(tv?36:16),dp(tv?26:16));
  controls.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
    new int[]{0x000c0b0b,0xbc0c0909,0xfa0c0909}));
  LinearLayout header=box(false);controls.addView(header,-1,dp(40));
  stationTitle=txt("",tv?25:20,TEXT,true);stationTitle.setSingleLine(true);
  stationTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
  header.addView(stationTitle,new LinearLayout.LayoutParams(0,-2,1));
  resize=button("Sığdır",()->{
   fill=!fill;resize.setText(fill?"Doldur":"Sığdır");fit(engine.getVideoSize());reveal();
  });
  resize.setContentDescription("Sığdır veya kenarlardan kırparak doldur");
  header.addView(resize,-2,dp(40));
  quality=txt("",tv?15:13,GREEN,true);quality.setPadding(0,dp(4),0,dp(6));controls.addView(quality);
  outputs=box(false);controls.addView(outputs,-1,dp(62));
  TextView stop=button("■",this::stopVideo);stop.setTextSize(24);stop.setTextColor(ACCENT);
  stop.setContentDescription("Yayını durdur ve listeye dön");outputs.addView(stop,dp(50),dp(48));
  pause=button("Duraklat",()->{if(engine.getPlayWhenReady())engine.pause();else{engine.seekToDefaultPosition();engine.play();}reveal();});
  pause.setBackground(states(ACCENT));pause.setTextColor(BG);pause.setPadding(0,0,0,0);
  flex(outputs,pause,48);
  TextView sources=button("Kaynaklar",()->{if(!recovering)showAlternatives(current);});
  sources.setPadding(dp(3),0,dp(3),0);flex(outputs,sources,48);
  cinema.addView(controls,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
  cinema.setOnClickListener(v->{if(controls.getVisibility()==View.VISIBLE&&ready)controls.setVisibility(View.GONE);else reveal();});
  cinema.addOnLayoutChangeListener((v,l,t,r,b,ll,tt,rr,bb)->{if(!stopped)fit(engine.getVideoSize());});
  if(!tv)cast=new CastOutput(this);
 }
 @Override public void onIsPlayingChanged(boolean active){
  if(active&&!stopped)reveal();
 }
 void reveal(){controls.setVisibility(View.VISIBLE);handler.removeCallbacks(hide);handler.postDelayed(hide,4300);}
 void fit(VideoSize size){
  int w=cinema.getWidth(),h=cinema.getHeight();
  if(size.height<=0||size.width<=0||w*h==0)return;
  double ratio=size.width*size.pixelWidthHeightRatio/size.height;
  int x=fill?Math.max(w,(int)Math.ceil(h*ratio)):Math.min(w,(int)(h*ratio));
  int y=fill?Math.max(h,(int)Math.ceil(w/ratio)):Math.min(h,(int)(w/ratio));
  if(surface.getLayoutParams().width!=x||surface.getLayoutParams().height!=y)surface.setLayoutParams(new FrameLayout.LayoutParams(x,y,17));
 }
 @Override public void onTracksChanged(Tracks tracks){
  if(stopped)return;
  TrackSelectionOverride override=MatchTracks.adaptive(tracks);
  if(override!=null&&!override.equals(engine.getTrackSelectionParameters().overrides.get(override.mediaTrackGroup)))engine.setTrackSelectionParameters(engine.getTrackSelectionParameters().buildUpon().setOverrideForType(override).build());
 }
 @Override public void onVideoSizeChanged(VideoSize size){
  if(stopped||recovering||size.height<=0)return;
  int version=++sizeToken;
  if(size.height<1080||size.width<size.height){
   // A temporary startup rendition may precede the selected full-HD track.
   engine.setVolume(0);mask.setVisibility(View.VISIBLE);busy.setVisibility(View.VISIBLE);
   quality.setText("1080p veya üzeri bekleniyor…");
   int owner=playId;
   handler.postDelayed(()->{if(!stopped&&owner==playId&&version==sizeToken)failed();},4500);
   return;
  }
  fit(size);

  Format format=engine.getVideoFormat();
  String fps=format!=null&&format.frameRate>0?"  ·  "+Math.round(format.frameRate)+" fps":"";
  quality.setText("●  "+size.width+" × "+size.height+fps);
  if(frameSeen&&engine.getVideoSize().height>=1080&&engine.getVideoSize().width>=engine.getVideoSize().height)showFrame();
 }
 @Override public void onRenderedFirstFrame(){
  if(stopped||recovering)return;
  frameSeen=true;
  VideoSize size=engine.getVideoSize();
  if(size.height>=1080&&size.width>=size.height)showFrame();
 }
 void recordPlaying(){
  Format format=engine.getVideoFormat();
  check.record(preparedStream,engine.getVideoSize().height,0,format==null?0:format.frameRate);
 }
 void showFrame(){
  recordPlaying();
  mask.setVisibility(View.GONE);busy.setVisibility(View.GONE);
  ready=true;engine.setVolume(1);reveal();
  int stable=playId;
  handler.postDelayed(()->{if(!stopped&&ready&&stable==playId){renewed=false;tried.clear();tried.add(preparedStream);}},60000);
 }
 @Override public void onPlaybackStateChanged(int state){
  if(stopped)return;
  int epoch=++bufferEpoch;
  long now=SystemClock.elapsedRealtime();
  if(state==Player.STATE_BUFFERING){
   busy.setVisibility(View.VISIBLE);
   bufferSince=ready&&engine.getPlayWhenReady()?now:0;
  }else{
   long since=bufferSince;bufferSince=0;
   if(state==Player.STATE_READY&&since>0&&now-since>=2000&&(lastJump==0||now-lastJump>=12000)
     &&engine.getPlayWhenReady()&&engine.isCurrentMediaItemLive()){
    lastJump=now;engine.seekToDefaultPosition();
   }
  }
  if(state==Player.STATE_READY&&ready&&mask.getVisibility()!=View.VISIBLE)busy.setVisibility(View.GONE);
  if(state==Player.STATE_ENDED){failed();return;}
  if(state==Player.STATE_BUFFERING&&ready){
   int token=playId;
   handler.postDelayed(()->{if(epoch==bufferEpoch&&playId==token&&!stopped&&engine.getPlayWhenReady()&&engine.getPlaybackState()==Player.STATE_BUFFERING)failed();},15000);
  }
 }
 @Override public void onPlayWhenReadyChanged(boolean play,int reason){pause.setText(play?"Duraklat":"Oynat");}
 @Override public void onPlayerError(PlaybackException e){
  if(!stopped&&!recovering&&!windowRetried&&e.errorCode==PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW){
   windowRetried=true;engine.seekToDefaultPosition();engine.prepare();return;
  }
  failed();
 }
 void stopVideo(){
  fixtureId="";closePicker();fill=false;resize.setText("Sığdır");recovering=false;stopped=true;ready=false;playId++;
  handler.removeCallbacks(hide);mask.setVisibility(View.VISIBLE);engine.pause();engine.setVolume(0);
  engine.stop();engine.clearMediaItems();
  getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);screen.setSystemUiVisibility(0);
  cinema.setVisibility(View.GONE);page.setVisibility(View.VISIBLE);render(false);
 }
 @Override public boolean dispatchKeyEvent(KeyEvent e){
  if(!stopped&&e.getKeyCode()==KeyEvent.KEYCODE_MEDIA_STOP){
   if(e.getAction()==KeyEvent.ACTION_DOWN)stopVideo();
   return true;
  }
  if(!stopped&&e.getAction()==KeyEvent.ACTION_DOWN&&controls.getVisibility()!=View.VISIBLE&&
   (e.getKeyCode()>=19&&e.getKeyCode()<=23||e.getKeyCode()==66)){reveal();pause.requestFocus();return true;}
  return super.dispatchKeyEvent(e);
 }
 @Override public void onBackPressed(){
  if(!stopped)stopVideo();else if(searchField.length()>0)searchField.setText("");else if(national||matchesTab)selectMenu(false);else super.onBackPressed();
 }
 final BroadcastReceiver screenState=new BroadcastReceiver(){
  @Override public void onReceive(Context context,Intent intent){
   if(Intent.ACTION_SCREEN_OFF.equals(intent.getAction()))pauseScanning();
   else resumeScanning();
  }
 };
 void createScanners(){
  store=new GuideStore(this);
  check=new SignalCheck(()->{if(foreground){render(false);updatePicker();resumeRecovery();}});
  check.history=new Availability(getSharedPreferences("stream_hours",0));
 }
 void endGuideVisit(){
  if(!visitingGuide)return;
  visitingGuide=false;
  GuideVisitService.end(this);
 }
 void pauseScanning(){
  verifier.cancel();handler.removeCallbacks(recheck);
  handler.removeCallbacks(refreshGames);refreshing=false;
  handler.removeCallbacks(updateProgramme);
  endGuideVisit();
  foreground=false;loading=false;freshEntry=true;

  closePicker();
  if(!store.closed)store.close();
  if(!check.closed)check.close();
 }
 void resumeScanning(){
  if(!resumed||foreground||isFinishing()||isDestroyed()||isInPictureInPictureMode())return;
  PowerManager power=getSystemService(PowerManager.class);
  KeyguardManager lock=getSystemService(KeyguardManager.class);
  if(power!=null&&!power.isInteractive()||lock!=null&&lock.isKeyguardLocked())return;
  if(store.closed){
   SignalCheck previous=check;
   createScanners();
   previous.results.forEach((url,result)->{if(result.height>=1080)check.results.put(url,result);});
  }
  foreground=true;
  if(matchesTab)refreshGames();
  if(!loaded)load(false);
  else {freshEntry=false;render(false);}
 }
 @Override public void onWindowFocusChanged(boolean focused){
  super.onWindowFocusChanged(focused);
  if(focused&&resumed&&!visitingGuide&&!foreground)resumeScanning();
 }
 @Override protected void onResume(){
  super.onResume();watch.start();resumed=true;frameSync.visible(true);
  boolean returning=visitingGuide;
  endGuideVisit();
  resumeScanning();
  if(returning&&foreground){render(false);if(matchesTab)refreshGames();}
  if(!stopped){
   reveal();handler.removeCallbacks(recheck);
   if(foreground)handler.postDelayed(recheck,60000);
  }
 }
 @Override protected void onUserLeaveHint(){
  super.onUserLeaveHint();
  if(!tv&&ready&&!stopped&&engine.isPlaying()&&getPackageManager().hasSystemFeature("android.software.picture_in_picture")){
   try{enterPictureInPictureMode(new PictureInPictureParams.Builder().setAspectRatio(new android.util.Rational(16,9)).build());}catch(RuntimeException ignored){}
  }
 }
 @Override public void onPictureInPictureModeChanged(boolean enabled,Configuration config){
  super.onPictureInPictureModeChanged(enabled,config);
  if(enabled){pauseScanning();controls.setVisibility(View.GONE);}else{resumeScanning();if(!stopped)reveal();}
 }
 @Override protected void onPause(){
  watch.stop();resumed=false;verifier.cancel();
  if(!visitingGuide||isFinishing())pauseScanning();
  super.onPause();
 }
 @Override protected void onStop(){
  watch.stop();resumed=false;verifier.cancel();
  if(!visitingGuide||isFinishing())pauseScanning();
  if(!stopped)stopVideo();
  frameSync.visible(false);super.onStop();
 }
 @Override protected void onDestroy(){
  resumed=false;pauseScanning();unregisterReceiver(screenState);handler.removeCallbacksAndMessages(null);
  if(cast!=null)cast.close();frameSync.close();engine.removeAnalyticsListener(stats);engine.removeListener(this);engine.stop();engine.clearVideoSurfaceView(surface);PlaybackService.detach();
  super.onDestroy();
 }
 static int sampleDecision(int required,int measured,byte[] previous,byte[] current,int retries){
  if(!LiveGate.fullHd(required)||measured<required||current==null)return -1;
  if(previous==null)return 0;
  if(!Arrays.equals(previous,current))return 1;
  return retries>0?0:-1;
 }
}
