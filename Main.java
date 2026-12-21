package app.dalgatv.izle;
import android.app.*;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.VideoSize;
import androidx.media3.exoplayer.ExoPlayer;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import android.text.*;
import java.net.*;
import java.io.*;
import java.util.*;
import java.util.regex.*;
import java.text.SimpleDateFormat;
import org.json.*;

public class Main extends LydiaScreen {
 TvFrameSync frameSync;
 boolean matchFps(){return prefs.getBoolean("matchFps",true);}
 void toggleFps(){
  boolean next=!matchFps();
  prefs.edit().putBoolean("matchFps",next).apply();
  frameSync.enable(next);
  Toast.makeText(this,"Otomatik FPS uyumu "+(next?"açıldı":"kapatıldı"),Toast.LENGTH_SHORT).show();
 }
 MiniPlayer mini;
 CastOutput cast;
 LinearLayout outputs;
 String lastIssue="";
 LinearLayout root,top,buttons,controls;
 ScreenVideo video;
 FrameLayout player;
 TextView emptyMatches,title,info,channels,football,star,notice,again;
 EditText search;
 ListView list;
 SharedPreferences prefs;
 boolean sports,only;
 // The displayed order changes when pinned sources, searches or favourites change.
 String activeChannel;
 static String channelKey(String[] row){
  if(row.length>4)return "fixed:"+row[6];
  if(row[1].equals("Kişisel • M3U"))return "personal:"+row[2];
  return "catalog:"+row[0];
 }
 void refreshChannelMarker(){
  if(!sports&&list!=null&&list.getAdapter()!=null)
   ((BaseAdapter)list.getAdapter()).notifyDataSetChanged();
 }
 String filter="";
 ArrayList<String[]> all=new ArrayList<>(),games=new ArrayList<>(),shown=new ArrayList<>();
 Handler timer=new Handler(Looper.getMainLooper());
 volatile Scout scout;

 void launchRow(int pos,boolean menu){
  if(pos<0||pos>=shown.size())return;
  int id=Integer.parseInt(shown.get(pos)[3]);
  if(!sports){
   if(!menu)play(id);
   else{String key=favoriteKey(id);prefs.edit().putBoolean(key,!prefs.getBoolean(key,false)).apply();refresh();}
   return;
  }
  if(id<0||id>=fixtures.size())return;
  Feeds.Match game=fixtures.get(id);Map<String,String> opts=watchOptions(game);
  if(vlcMode?matchLinks.options(game,opts).isEmpty():opts.isEmpty()&&optionsFor(game,true).isEmpty()){
   if(tv)Toast.makeText(this,looking(game)?"Yayın aranıyor…":"Bu maç için TV’de yayın doğrulanamadı.",Toast.LENGTH_SHORT).show();
   return;
  }
  for(String url:opts.values())monitor.mark(playbackLink(game,url),"listed");
  sources(game);
 }
 final class MatchCard {
  final TextView clock,homeGoals,awayGoals,status;
  final SandTimer scanIcon=new SandTimer(mint);
  MatchCard(TextView clock,TextView homeGoals,TextView awayGoals,TextView status){
   this.clock=clock;this.homeGoals=homeGoals;this.awayGoals=awayGoals;this.status=status;
  }
  void bind(Feeds.Match game){
   scanIcon.setVisibility((vlcMode?matchLinks.pending(game):looking(game))?View.VISIBLE:View.GONE);
   String minute=ScoreBoard.minute(game);
   clock.setText(minute);
   String[] goals=game.score.trim().split("\\s*[:–-]\\s*",2);
   homeGoals.setText(goals.length==2?goals[0]:game.score);
   awayGoals.setText(goals.length==2?goals[1]:"");
   Map<String,String> links=watchOptions(game);
   if(vlcMode){
    Map<String,String> manual=matchLinks.options(game,links);
    status.setClickable(!tv&&!manual.isEmpty());status.setTextColor(amber);
    status.setText(manual.isEmpty()?"Kontrol…":"▶ VLC\n"+manual.size()+" yayın");
    status.setContentDescription(status.getText());return;
   }
   boolean found=!links.isEmpty();
   status.setTextColor(found?paper:gray);status.setClickable(found&&!tv);
   if(found){
    int size=Scout.height(links.keySet().iterator().next());
    for(Map.Entry<String,String> link:links.entrySet())
     monitor.mark(playbackLink(game,link.getValue()),"card_"+Scout.height(link.getKey())+"p");
    String quality=size>0?size+"p":"İzle";
    int count=distinctVideos(game,links);
    status.setText("▶ "+quality+"\n"+count+" yayın"+(count<links.size()?"\n+"+(links.size()-count)+" yedek":""));
    status.setContentDescription(status.getText()+" · Kaynaklar");
   }else{
    if(!optionsFor(game,true).isEmpty()){
     status.setText("Teyitsiz\nkanallar ›");status.setClickable(!tv);
     status.setContentDescription(status.getText());return;
    }
    status.setText(looking(game)?"Aranıyor…":"Yayın yok");
    status.setContentDescription(null);
   }
  }
 }
 TextView teamLine(LinearLayout body,String name,int color,Locale locale){
  LinearLayout row=line(false);
  TextView label=print(name.toUpperCase(locale),tv?23:20,color);
  label.setMaxLines(2);label.setEllipsize(TextUtils.TruncateAt.END);
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,-2,1);
  lp.setMarginEnd(dp(5));row.addView(label,lp);
  TextView goals=print("",tv?23:20,color);
  goals.setSingleLine();row.addView(goals,-2,-2);
  body.addView(row,-2,-2);
  return goals;
 }
 boolean looking(Feeds.Match game){
  if(browsing&&reportPending&&currentCatalog.isEmpty())return true;
  if(browsing&&(dirty.contains(game)||matching))return true;
  for(String url:candidates(game).values())
   if(gate.allowed(game,url)&&(gate.sampling.contains(url)||probe!=null&&url.equals(probe.link)||
      browsing&&!gate.attempted.contains(url)))return true;
  for(String url:game.web.values())if(resolving.contains(url)||browsing&&Feeds.supported(url)&&!resolved.containsKey(url))return true;
  return false;
 }
 void installList(){
  list.setSelector(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
  list.setItemsCanFocus(false);
  list.setOnItemClickListener((p,v,i,id)->launchRow(i,false));
  list.setOnItemLongClickListener((p,v,i,id)->{launchRow(i,true);return true;});
  list.setOnKeyListener((v,key,e)->{
   if(key!=KeyEvent.KEYCODE_DPAD_RIGHT&&key!=KeyEvent.KEYCODE_MENU)return false;
   if(e.getAction()==KeyEvent.ACTION_DOWN&&e.getRepeatCount()==0)launchRow(list.getSelectedItemPosition(),true);
   return true;
  });
  list.setAdapter(new BaseAdapter(){
   public int getCount(){return shown.size();}
   public Object getItem(int i){return shown.get(i);}
   public long getItemId(int i){return i;}
   public int getViewTypeCount(){return 2;}
   public int getItemViewType(int pos){return sports?1:0;}
   public View getView(int i,View old,ViewGroup parent){
    String[] row=shown.get(i);int id=Integer.parseInt(row[3]);
    LinearLayout wrap=line(true),card=line(false);
    wrap.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
    card.setDuplicateParentStateEnabled(true);card.setBackground(reactive(false,true));
    card.setPadding(dp(tv?12:2),dp(tv?9:10),dp(tv?12:2),dp(tv?9:10));
    boolean pin=!sports&&row.length>4;
    boolean playingHere=!sports&&!stopped&&channelKey(row).equals(activeChannel);
    String number=String.format(Locale.US,"%02d",i+1);
    card.addView(serial(number,playingHere),dp(tv?78:56),dp(tv?66:58));
    LinearLayout body=line(true);
    body.setPadding(dp(4),0,dp(5),0);
    card.addView(body,new LinearLayout.LayoutParams(0,-2,1));
    if(sports){
     Feeds.Match game=fixtures.get(id);
     String league=game.league==null||game.league.isEmpty()?game.competition:game.league;
     String display=league.replaceFirst("(?iu)^(Turkey|Turkiye|Türkiye) *[·.:]? *","")
        .replace("1st Lig","1. Lig").replace("2nd Lig","2. Lig").replace("3rd Lig","3. Lig");
     LinearLayout caption=line(false);
     TextView meta=detail(display.toUpperCase(Locale.ROOT),red);
     caption.addView(meta,new LinearLayout.LayoutParams(-2,-2,1));
     caption.addView(new LiveDot(),dp(14),dp(16));
     TextView clock=detail("",red);caption.addView(clock,-2,-2);
     caption.setPadding(0,0,0,dp(3));body.addView(caption,-2,-2);
     Locale locale=game.turkish()?tr:Locale.ROOT;
     TextView home=teamLine(body,game.home,paper,locale),away=teamLine(body,game.away,gray,locale);
     TextView status=detail("",paper);status.setLetterSpacing(0);status.setTextSize(tv?17:13);
     status.setGravity(Gravity.CENTER_VERTICAL|Gravity.END);
     status.setTypeface(Typeface.DEFAULT_BOLD);status.setSingleLine(false);status.setMaxLines(4);

     if(!tv)status.setOnClickListener(v->sources(game));
     MatchCard holder=new MatchCard(clock,home,away,status);
     LinearLayout state=line(true);state.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
     state.addView(holder.scanIcon,dp(20),dp(20));state.addView(status,-1,-2);
     card.addView(state,dp(tv?106:75),-2);
     wrap.setTag(holder);holder.bind(game);
    }else{
     String category=pin?row[5]:row[1];
     Integer measured=channelHeights.get(row[2]);
     if(!pin&&measured!=null)category+=" · "+measured+"p";
     TextView meta=detail((playingHere?"▶  ":"")+category.toUpperCase(tr),red);
     meta.setPadding(0,0,0,dp(4));body.addView(meta,-1,-2);
     TextView n=print(row[0].toUpperCase(pin?Locale.ROOT:tr),tv?26:23,paper);
     n.setMaxLines(2);n.setEllipsize(TextUtils.TruncateAt.END);body.addView(n,-1,-2);
     boolean starred=prefs.getBoolean(favoriteKey(id),false);
     TextView fav=text(starred?"★":"☆",24,starred?mint:gray);fav.setGravity(Gravity.CENTER);fav.setPadding(0,0,0,0);
     fav.setContentDescription(starred?"Favorilerden çıkar":"Favorilere ekle");
     if(!tv)fav.setOnClickListener(v->launchRow(i,true));card.addView(fav,dp(46),dp(50));
    }
    wrap.addView(card,-1,-2);
    return wrap;
   }
  });
 }
 TextView headline,vlcTab;
 boolean vlcMode;
 void updateHeadline(){
  if(headline==null)return;
  int h=getResources().getConfiguration().screenHeightDp;
  boolean wide=tv||getResources().getConfiguration().orientation==Configuration.ORIENTATION_LANDSCAPE;
  int hour=Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
  String first=sports?(hour>=18||hour<6?"BU GECE":"BUGÜN"):"ŞİMDİ";
  String second=sports?"SAHADA":"EKRANDA";
  if(vlcMode){first="VLC";second="YAYINLARI";}
  SpannableString words=new SpannableString(first+(wide||h<620?" ":"\n")+second);
  words.setSpan(new android.text.style.ForegroundColorSpan(mint),words.length()-second.length(),words.length(),0);
  headline.setText(words);
  headline.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP,wide||h<620?34:Math.min(57,h/14));
  headline.setLineSpacing(0,sports?.72f:.83f);headline.setPadding(0,dp(2),0,dp(12));
  headline.setVisibility(player.getVisibility()==View.VISIBLE||h<460?View.GONE:View.VISIBLE);
 }
 String norm(String s){return Feeds.norm(s);}
 public void onCreate(Bundle b){
  super.onCreate(b);
  try{
   if(android.net.http.HttpResponseCache.getInstalled()==null)
    android.net.http.HttpResponseCache.install(new File(getCacheDir(),"guides"),32L*1024*1024);
  }catch(IOException ignored){}
  tv=(getResources().getConfiguration().uiMode&Configuration.UI_MODE_TYPE_MASK)==Configuration.UI_MODE_TYPE_TELEVISION||getPackageManager().hasSystemFeature("android.software.leanback");
  try(Scanner sc=new Scanner(getAssets().open("sources.json"),"UTF-8")){scout=new Scout(sc.useDelimiter("\\A").next());}catch(Exception ignored){}
  prefs=getSharedPreferences("tv",MODE_PRIVATE);
  monitor.load(getSharedPreferences("matchHealth",MODE_PRIVATE));
  if(prefs.contains("recentLive"))prefs.edit().remove("recentLive").apply();
  if(prefs.contains("leaguePaths")||prefs.contains("teamIndex"))
   prefs.edit().remove("leaguePaths").remove("teamIndex").apply();
  getWindow().setStatusBarColor(bg);getWindow().setNavigationBarColor(bg);
  root=line(true);root.setBackgroundColor(bg);setContentView(root);
  if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((view,in)->{
   android.graphics.Insets v=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
   if(full)view.setPadding(0,0,0,0);else view.setPadding(v.left,v.top,v.right,v.bottom);return in;});
  top=line(false);root.addView(top,-1,dp(tv?44:48));
  top.setPadding(dp(tv?42:18),0,dp(tv?42:18),0);
  title=detail("LYDIA LIVE",gray);title.setLetterSpacing(.17f);
  top.addView(title,new LinearLayout.LayoutParams(0,-2,1));
  TextClock date=new TextClock(this);
  date.setFormat12Hour("dd.MM · HH:mm");date.setFormat24Hour("dd.MM · HH:mm");
  date.setLetterSpacing(.1f);date.setTypeface(Typeface.DEFAULT_BOLD);date.setTextColor(gray);date.setTextSize(tv?14:11);
  top.addView(date,-2,-2);
  star=button("☆ Favoriler",v->{only=!only;style(star,only);filter="";search.setText("");refresh();});
  TextView add=button("Ayarlar",v->chooseList());add.setId(1240);
  player=new FrameLayout(this);player.setBackgroundColor(Color.BLACK);root.addView(player);
  info=text("",14,mint);
  mini=new MiniPlayer(this);
  setupPlayer();
  addOnPictureInPictureModeChangedListener(state->mini.changed(state.isInPictureInPictureMode()));
  if(!tv)cast=new CastOutput(this);
  controls=line(true);root.addView(controls,new LinearLayout.LayoutParams(-1,0,1));
  controls.setPadding(dp(tv?42:18),0,dp(tv?42:18),dp(tv?20:9));
  info.setSingleLine();info.setEllipsize(TextUtils.TruncateAt.END);controls.addView(info,-1,dp(34));
  buttons=line(false);
  channels=button("TV Kanalları",v->tab(false));football=button("Canlı Maçlar",v->matchTab(false));
  vlcTab=button("VLC",v->matchTab(true));vlcTab.setTag("vlcTab");
  flex(buttons,football,48);buttons.addView(vlcTab,dp(tv?125:72),dp(48));flex(buttons,channels,48);
  for(TextView t:new TextView[]{channels,football,vlcTab}){
   t.setSingleLine();t.setPadding(dp(3),0,dp(3),0);
   t.setAutoSizeTextTypeUniformWithConfiguration(10,tv?18:15,1,android.util.TypedValue.COMPLEX_UNIT_SP);
  }
  LinearLayout bar=line(false);bar.setPadding(0,dp(3),0,dp(3));
  search=new EditText(this);search.setSingleLine();search.setTextSize(15);search.setHintTextColor(gray);search.setTextColor(Color.WHITE);
  search.setBackground(reactive(false,false));search.setPadding(dp(14),0,dp(8),0);
  search.setCompoundDrawablesWithIntrinsicBounds(R.drawable.search,0,0,0);
  search.setCompoundDrawablePadding(dp(9));search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
  search.setOnEditorActionListener((v,action,event)->{
   if(action!=android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH)return false;
   getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(v.getWindowToken(),0);list.requestFocus();return true;
  });
  search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int b,int c){}public void onTextChanged(CharSequence s,int a,int b,int c){}public void afterTextChanged(Editable s){refreshList();}});
  flex(bar,search,46);TextView groups=button("Kategori ▾",v->{
   if(sports){boolean running=browsing;startScores();schedule();if(running){loadReport(seq);fetchFixtureLists(seq);}return;}
   ArrayList<String> g=new ArrayList<>();g.add("Tümü");for(String[] a:all)if(!g.contains(a[1]))g.add(a[1]);
   dialog().setTitle("Kategoriler").setItems(g.toArray(new String[0]),(d,i)->{filter=i==0?"":g.get(i);refresh();}).show();
  });groups.setTextSize(14);bar.addView(groups,-2,dp(46));groups.setId(1234);
  for(TextView action:new TextView[]{star,add}){
   action.setTextSize(tv?15:13);action.setPadding(dp(9),0,dp(9),0);
   LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-2,dp(46));
   params.setMarginStart(dp(5));bar.addView(action,params);
  }
  headline=print("",52,paper);
  controls.addView(headline,-1,-2);
  if(tv){controls.addView(buttons);controls.addView(bar);}
  controls.addView(rule(paper),-1,dp(2));
  notice=text("",13,gray);notice.setOnClickListener(v->showDiagnostics());notice.setPadding(dp(4),dp(5),dp(4),dp(5));controls.addView(notice);
  list=new ListView(this);controls.addView(list,new LinearLayout.LayoutParams(-1,0,1));list.setPadding(dp(3),0,dp(3),dp(8));list.setDivider(new android.graphics.drawable.ColorDrawable(rule));list.setDividerHeight(dp(1));list.setVerticalScrollBarEnabled(false);
  emptyMatches=text("",15,gray);emptyMatches.setGravity(Gravity.CENTER);emptyMatches.setPadding(dp(20),dp(12),dp(20),dp(12));
  emptyMatches.setVisibility(View.GONE);controls.addView(emptyMatches,new LinearLayout.LayoutParams(-1,0,1));
  if(!tv){controls.addView(bar);controls.addView(buttons);}
  installList();
  tab(true);resize();loadPersonal(null,false);loadCatalog();loadFixed();if(tv)football.requestFocus();
 }
 Map<String,Integer> channelHeights=Collections.emptyMap();
 Map<String,List<String>> backups=new HashMap<>();
 String catalogStatus="Liste indiriliyor…";
 JSONObject tvRules=new JSONObject();
 List<Catalog.Source> fixedGroups=new ArrayList<>();
 boolean fixedPlaying,tvPlaying;
 String favoriteKey(int id){return all.get(id).length>4?"fixedTR1"+all.get(id)[6]:"favoriteTV:"+all.get(id)[0];}
 BeinHealth health;
 JSONObject reports=new JSONObject();
 List<Catalog.Source> candidatesTR=new ArrayList<>();
 // Each foreground visit gets one report request and one pass over its URLs.
 // onResume can repeat for a dialog or PiP without a new visit.
 int trSession;
 boolean requestedTR;
 final Set<String> checkedTR=new HashSet<>(),failedTR=new HashSet<>();
 java.util.concurrent.Future<?> trRequest;
 NetworkPolicy.ReportReader trReader=Feeds::quick;
 void endTRSession(){
  cancelTR();
  ++trSession;
  requestedTR=false;
  if(trRequest!=null)trRequest.cancel(true);
  trRequest=null;
  checkedTR.clear();failedTR.clear();
 }
 void loadFixed(){
  if(health==null){
   health=new BeinHealth(prefs.getString("tr1History","{}"));
   try{
    tvRules=new JSONObject(prefs.getString("tvRules","{}"));
    reports=new JSONObject(prefs.getString("tr1Report","{}"));
   }catch(Exception ignored){}
   rebuildFixed();
  }
  if(!windowVisible||!foreground||isDestroyed()||requestedTR||disconnected())return;
  requestedTR=true;
  int session=trSession;
  NetworkPolicy.ReportReader reader=trReader;
  trRequest=catalogPool.submit(()->{
   JSONObject rules=null,result=null;
   try{rules=new JSONObject(reader.get(Feeds.RULES));}catch(Exception ignored){}
   if(Thread.currentThread().isInterrupted())return;
   try{result=new JSONObject(reader.get(Feeds.RULES.replace("events.json","bein.json")));}catch(Exception ignored){}
   final JSONObject fresh=rules,measured=result;
   timer.post(()->{
    if(isDestroyed()||session!=trSession)return;
    if(fresh!=null&&fresh.optJSONArray("sports")!=null){
     tvRules=fresh;
     prefs.edit().putString("tvRules",fresh.toString()).apply();
    }
    if(measured!=null&&measured.optJSONArray("sources")!=null){
     reports=measured;prefs.edit().putString("tr1Report",reports.toString()).apply();
    }
    if(stopped){rebuildFixed();refresh();}
   });
  });
 }
 void updatePool(){
  if(health==null)return;
  try{
   candidatesTR=Catalog.sources(health.merge(tvRules,reports,System.currentTimeMillis()),personal);
   fixedGroups=health.menu(candidatesTR,System.currentTimeMillis(),failedTR);
   invalidateAll();
   if(!sports&&foreground&&stopped&&trProbe==null&&nextTR()!=null)queueTR(200);
  }catch(JSONException ignored){}
 }
 void rememberTR(String url,boolean success,int score,boolean low){
  rememberTR(url,success,score,low,0,null);
 }
 void rememberTR(String url,boolean success,int score,boolean low,int height,androidx.media3.common.Format format){
  if(health==null||disconnected()||!success&&!low&&!verifiedNetwork())return;
  long now=System.currentTimeMillis();
  if(success)failedTR.remove(url);
  if(low)health.low(url,now);else health.observe(url,success,score,now);
  if(success&&height>=1080)health.measured(url,height,format==null?0:Math.round(format.frameRate),format==null?0:format.bitrate);
  prefs.edit().putString("tr1History",health.history.toString()).apply();
 }
 final Runnable trNext=this::auditNext;
 TRProbe trProbe;
 void queueTR(long delay){
  timer.removeCallbacks(trNext);
  if(!sports&&foreground&&stopped&&!isDestroyed())timer.postDelayed(trNext,delay);
 }
 void cancelTR(){
  timer.removeCallbacks(trNext);
  if(trProbe!=null)trProbe.close();
 }
 void auditNext(){
  if(trProbe!=null||sports||!foreground||!stopped||isDestroyed()||health==null)return;
  if(disconnected())return;
  String best=nextTR();
  if(best==null)return;
  trProbe=new TRProbe(this,best,1080);
  trProbe.open();
 }
 void completedTR(String url,boolean success){
  checkedTR.add(url);
  if(success)failedTR.remove(url);else failedTR.add(url);
 }
 String nextTR(){
  String best=null;int rank=-1;
  for(Catalog.Source source:candidatesTR)for(String url:source.urls){
   if(checkedTR.contains(url))continue;
   int h=health.metric(url,"height");
   if(h<1080)h=source.height;
   int score=(Math.min(h,4320)*241+health.fps(url,h))*101+health.score(url);
   if(score>rank){best=url;rank=score;}
  }
  return best;
 }
 void rebuildFixed(){
  all.removeIf(row->row.length>4||row[1].equals("Kişisel • M3U"));
  Set<String> known=new HashSet<>();
  for(String[] row:all)known.add(row[2]);
  for(String[] row:personal){
   if(!Catalog.personalTR(row[0])&&known.add(row[1]))all.add(new String[]{row[0],"Kişisel • M3U",row[1],""+all.size()});
  }
  updatePool();
  for(int i=0;i<fixedGroups.size();i++){
   Catalog.Source src=fixedGroups.get(i);
   all.add(new String[]{src.title(),"Spor",src.urls.get(0),""+all.size(),"",health.caption(src,src.urls.get(0)),src.key});
  }
 }
 int minHeight(){
  if(fixedPlaying)for(Catalog.Source src:fixedGroups)if(src.urls.contains(playing))return src.height;
  return fixedPlaying||selectedGame!=null?LiveGate.MIN_HEIGHT:tvPlaying?720:0;
 }
 boolean managedLive(){return fixedPlaying||selectedGame!=null;}
 void applyCatalog(Catalog cat,String status){
  runOnUiThread(()->{if(isDestroyed())return;
   if(!prefs.getBoolean("tvNamedFavorites",false)&&!cat.bestHeight.isEmpty()){
    SharedPreferences.Editor edit=prefs.edit();
    cat.legacyIndex.forEach((name,id)->{
     if(id<120&&prefs.getBoolean("fav"+id,false))edit.putBoolean("favoriteTV:"+name,true);
    });
    edit.putBoolean("tvNamedFavorites",true).apply();
   }
   channelHeights=cat.bestHeight;
   all=cat.rows;intl=cat.international;backups=cat.backups;catalogStatus=status;
   byChannel.clear();domestic.clear();
   for(String[] row:all)for(String link:backups.get(row[2])){index(row[0],link);domestic.add(link);}
   for(String row:intl){String[] fields=row.split("\t",2);index(fields[0],fields[1]);}
   invalidateAll();
   rebuildFixed();
   refresh();
  });
 }
 void loadCatalog(){
  new Thread(()->{
   boolean cached=false;
   try(Scanner sc=new Scanner(openFileInput("channels.json"),"UTF-8")){
    applyCatalog(new Catalog(sc.useDelimiter("\\A").next()),"Son kayıt");cached=true;
   }catch(Exception ignored){}
   try{
    String raw=Feeds.get(Catalog.URL);Catalog cat=new Catalog(raw);
    applyCatalog(cat,"GitHub");
    android.util.AtomicFile file=new android.util.AtomicFile(new File(getFilesDir(),"channels.json"));
    FileOutputStream os=file.startWrite();
    try{os.write(raw.getBytes("UTF-8"));file.finishWrite(os);}catch(Exception e){file.failWrite(os);}
   }catch(Exception e){
    if(!cached)try{applyCatalog(new Catalog(Catalog.fallback(Feeds.get("https://iptv-org.github.io/iptv/countries/tr.m3u"))),"Yedek liste");}
    catch(Exception failed){runOnUiThread(()->{catalogStatus="Liste alınamadı";refresh();});}
   }
  }).start();
 }
 void matchTab(boolean external){
  if(!sports)tab(true);
  if(sourceDialog!=null)sourceDialog.dismiss();
  vlcMode=external;style(football,!external);style(vlcTab,external);
  updateHeadline();refreshList();
 }
 void tab(boolean s){
  vlcMode=false;style(vlcTab,false);
  stopScores();cancelTR();quiet();sports=s;player.setVisibility(stopped?8:0);updateHeadline();info.setVisibility(stopped?8:0);style(channels,!s);style(football,s);star.setVisibility(s?8:0);findViewById(1240).setVisibility(s?0:8);((TextView)findViewById(1234)).setText(s?"Yenile":"Kategori ▾");search.setHint(s?"Takım veya lig ara":"Kanal ara");search.setText("");if(!s&&stopped){loadFixed();rebuildFixed();}refresh();if(s&&foreground){startScores();schedule();}}
 LinearLayout strip;
 Icon pause,zoom,screen; TextView quality; volatile int playId;
 boolean full,paused,stopped=true,ready;
 int vw=16,vh=9;
 String playing,label;
 ArrayList<Feeds.Match> fixtures=new ArrayList<>();
 final List<String> leagues=Collections.emptyList();
 List<String> intl=new ArrayList<>();
 class ScreenVideo extends SurfaceView{
  ScreenVideo(){super(Main.this);}
  protected void onMeasure(int w,int h){
   int x=MeasureSpec.getSize(w),y=MeasureSpec.getSize(h);
   if(x==0||y==0){super.onMeasure(w,h);return;}
   int[] size=Directory.frame(x,y,vw,vh,full&&!mini.active?aspect:1);
   setMeasuredDimension(size[0],size[1]);
  }
 }
 int aspect;
 class Icon extends View{
  final String type;
  final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
  Icon(String kind,String hint,OnClickListener action){
   super(Main.this);type=kind;setContentDescription(hint);setFocusable(true);setOnClickListener(action);
   android.graphics.drawable.StateListDrawable face=new android.graphics.drawable.StateListDrawable();
   face.addState(new int[]{android.R.attr.state_focused},surface(0xff52221d,0xff301614,mint,32));
   face.addState(new int[]{android.R.attr.state_pressed},surface(0xff52221d,0xff301614,mint,32));
   face.addState(new int[]{},new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));setBackground(face);
  }
  protected void onDraw(Canvas c){
   super.onDraw(c);c.save();c.translate(getWidth()/2f,getHeight()/2f);
   float f=getResources().getDisplayMetrics().density;c.scale(f,f);
   pen.setColor(isPressed()||isFocused()?Color.WHITE:mint);pen.setStyle(Paint.Style.FILL);pen.setStrokeWidth(2.2f);pen.setStrokeCap(Paint.Cap.ROUND);
   if(type.equals("pause")){
    if(!isFocused()&&!isPressed()){pen.setColor(mint);c.drawCircle(0,0,20,pen);pen.setColor(bg);}
    if(stopped||paused){
     Path p=new Path();p.moveTo(-6,-9);p.lineTo(9,0);p.lineTo(-6,9);p.close();c.drawPath(p,pen);
    }else{c.drawRoundRect(-7,-9,-2,9,1.2f,1.2f,pen);c.drawRoundRect(2,-9,7,9,1.2f,1.2f,pen);}
   }else if(type.equals("stop"))c.drawRoundRect(-7,-7,7,7,2,2,pen);
   else if(type.equals("sound")){
    Path p=new Path();p.moveTo(-10,-3);p.lineTo(-6,-3);p.lineTo(-1,-8);p.lineTo(-1,8);p.lineTo(-6,3);p.lineTo(-10,3);p.close();c.drawPath(p,pen);pen.setStyle(Paint.Style.STROKE);
    if(muted){c.drawLine(4,-3,10,3,pen);c.drawLine(4,3,10,-3,pen);}
    else{c.drawArc(-5,-6,5,6,-42,84,false,pen);c.drawArc(-10,-10,10,10,-42,84,false,pen);}
   }else if(type.equals("aspect")){
    pen.setStyle(Paint.Style.STROKE);c.drawRoundRect(-11,-7,11,7,2,2,pen);c.drawLine(-5,-3,-5,3,pen);c.drawLine(5,-3,5,3,pen);
   }else{
    for(int k=0;k<4;k++){float a=full?4:9,b=full?10:3;c.drawLine(a,a,a,b,pen);c.drawLine(a,a,b,a,pen);c.rotate(90);}
   }
   c.restore();
  }
 }
 boolean muted;
 ExoPlayer engine;
 Player.Listener playbackListener;
 boolean browsing;
 int waitGeneration;
 final LiveBalance balance=new LiveBalance();
 final MatchMonitor monitor=new MatchMonitor();
 final Map<String,Long> unstable=new HashMap<>();
 boolean waitingForNetwork;
 boolean verifiedNetwork(){
  try{
   android.net.ConnectivityManager m=getSystemService(android.net.ConnectivityManager.class);
   android.net.NetworkCapabilities c=m.getNetworkCapabilities(m.getActiveNetwork());
   return c!=null&&c.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED);
  }catch(RuntimeException e){return false;}
 }
 boolean disconnected(){
  try{return getSystemService(android.net.ConnectivityManager.class).getActiveNetwork()==null;}
  catch(RuntimeException e){return false;}
 }
 void reconnect(int token){
  if(token!=playId||stopped||!waitingForNetwork)return;
  if(disconnected()||paused){timer.postDelayed(()->reconnect(token),2000);return;}
  waitingForNetwork=false;
  if(selectedGame!=null&&gate.unavailable.contains(playing))nextMatchSource();
  else start();
 }
 void syncWindow(){
  if(stopped||waitingForNetwork||!managedLive()||!engine.getPlayWhenReady()||
     engine.getPlaybackState()!=Player.STATE_READY||!engine.isCurrentMediaItemLive()||engine.isPlayingAd())return;
  long dest=balance.position(SystemClock.elapsedRealtime(),engine.getDuration(),
    engine.getCurrentPosition(),engine.isCurrentMediaItemSeekable());
  if(dest==LiveBalance.DEFAULT)engine.seekToDefaultPosition();
  else if(dest>=0)engine.seekTo(dest);
 }
 void syncSoon(){
  int token=playId;
  timer.post(()->{if(token==playId)syncWindow();});
 }
 void quiet(){
  cancelTR();timer.removeCallbacks(hdTick);
  browsing=false;seq++;reportPending=false;ranking=false;matching=false;
  timer.removeCallbacks(tick);timer.removeCallbacks(pulse);
  if(probe!=null){gate.attempted.remove(probe.link);probe.close();}
  // These checks lost their callback when the generation changed.
  gate.attempted.removeAll(gate.sampling);gate.sampled.removeAll(gate.sampling);
  resolving.clear();gate.sampling.clear();
 }
 // Only the visible playback window may prevent sleep. Background audio and
 // catalogue probes use a separate lifecycle and must never wake the display.
 boolean windowVisible;
 void updateScreen(int state,boolean play){
  boolean keep=windowVisible&&!stopped&&play&&(state==Player.STATE_READY||state==Player.STATE_BUFFERING);
  int flag=WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
  if(((getWindow().getAttributes().flags&flag)!=0)!=keep)getWindow().setFlags(keep?flag:0,flag);
 }
 void stoppedUi(){
  recovering=false;timer.removeCallbacks(hdTick);stopped=true;refreshChannelMarker();updateScreen(Player.STATE_IDLE,false);ready=false;paused=false;mini.refresh();playId++;waitGeneration++;
  if(!sports&&foreground)timer.post(()->{if(stopped&&!sports&&!isDestroyed()){loadFixed();rebuildFixed();refresh();}});
  pause.invalidate();again.setText("▶ Yeniden aç");again.setVisibility(0);reveal();
  if(foreground&&sports&&!isFinishing())timer.post(()->{if(stopped&&foreground&&sports&&!isDestroyed())schedule();});
 }

 Icon sound;
 void ratioMenu(){
  String[] names={"Ekrana yay · Kırpmaz, yatay genişletir","Oranı koru · Görüntünün tamamı","Yakınlaştır · Kenarları kırpar"};
  dialog().setTitle("Görüntü boyutu").setSingleChoiceItems(names,aspect,(d,i)->{
   aspect=i;prefs.edit().putInt("aspect",i).apply();video.requestLayout();reveal();d.dismiss();
  }).show();
 }
 void hideTools(){strip.setVisibility(View.GONE);outputs.setVisibility(View.GONE);}
 Runnable hide=()->{if(ready&&!paused)hideTools();};
 void reveal(){if(mini.active||isInPictureInPictureMode()){hideTools();return;}outputs.setVisibility(View.VISIBLE);strip.setVisibility(View.VISIBLE);pause.invalidate();screen.invalidate();timer.removeCallbacks(hide);timer.postDelayed(hide,3000);}
 ExoPlayer newPlayer(String url){
  androidx.media3.datasource.DefaultHttpDataSource.Factory http=MediaInput.http(url);
  return new ExoPlayer.Builder(this).setMediaSourceFactory(new androidx.media3.exoplayer.source.DefaultMediaSourceFactory(
   new androidx.media3.datasource.DefaultDataSource.Factory(this,http))).build();
 }
 final Map<String,Long> verifiedAt=new HashMap<>();
 String preparedStream="";
 boolean reused;
 void playbackFrame(){
  if(selectedGame==null||preparedStream.isEmpty())return;
  int h=engine.getVideoSize().height;
  if(h<=0)return;
  boolean live=engine.isCurrentMediaItemLive()&&engine.isCurrentMediaItemDynamic();
  if(Feeds.supported(playing))resolved.put(playing,preparedStream);
  heights.put(preparedStream,h);
  gate.attempted.add(preparedStream);gate.finish(preparedStream,preparedStream,live,h>0);
  scan.measured(playing,h);invalidateAll();
  if(live&&h>0){
   verifiedAt.put(preparedStream,android.os.SystemClock.elapsedRealtime());
  }
  debounce();
 }
 void setupPlayer(){

  aspect=prefs.getInt("aspect",0);video=new ScreenVideo();player.addView(video,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
  again=button("▶  İlk kanalı aç",v->{if(recovering||waitingForNetwork)return;if(playing==null)play(fixedGroups.isEmpty()?0:all.size()-fixedGroups.size());else start();});
  player.addView(again,new FrameLayout.LayoutParams(-2,dp(44),Gravity.CENTER));
  strip=line(false);
  strip.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0x00000000,0x97000000,0xe6060909}));
  pause=new Icon("pause","Duraklat veya oynat",v->{
   if(stopped){if(playing==null)play(fixedGroups.isEmpty()?0:all.size()-fixedGroups.size());else start();return;}
   if(!ready)return;
   if(paused){engine.play();paused=false;}else{engine.pause();paused=true;}
   reveal();
  });
  strip.addView(pause,dp(48),dp(48));
  strip.addView(new Icon("stop","Durdur",v->{if(tv)tvBack();else halt();}),dp(46),dp(48));
  sound=new Icon("sound","Sesi aç veya kapat",v->{
   muted=!muted;float x=muted?0:1;
   engine.setVolume(x);
   sound.invalidate();reveal();
  });
  strip.addView(sound,dp(44),dp(48));
  strip.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));

  quality=button("Kalite",v->{reveal();qualityMenu();});
  quality.setPadding(0,0,0,0);quality.setTextSize(13);quality.setTextColor(mint);quality.setContentDescription("Kaynak ve çözünürlük seç");quality.setBackground(reactive(false,false));
  strip.addView(quality,dp(57),dp(48));
  zoom=new Icon("aspect","Görüntü boyutu",v->{reveal();ratioMenu();});
  strip.addView(zoom,dp(46),dp(48));
  screen=new Icon("full","Tam ekran",v->toggle());strip.addView(screen,dp(48),dp(48));
  outputs=line(false);
  player.addView(outputs,new FrameLayout.LayoutParams(-2,dp(48),Gravity.TOP|Gravity.END));
  if(mini.supported){
   TextView small=button("▣",v->mini.enter(true));
   small.setPadding(0,0,0,0);small.setContentDescription("Küçük pencere");
   outputs.addView(small,dp(48),dp(48));
  }

  player.addView(strip,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
  player.setOnClickListener(v->{if(ready&&strip.isShown())hideTools();else reveal();});
  video.setOnClickListener(v->player.performClick());
  engine=PlaybackService.acquire(this);
  if(tv&&Build.VERSION.SDK_INT>=30)frameSync=new TvFrameSync(video,engine,matchFps());
  engine.setVideoSurfaceView(video);
  playbackListener=new Player.Listener(){
   public void onEvents(Player p,Player.Events events){
    if(!stopped&&!PlaybackService.active&&p.getMediaItemCount()==0)stoppedUi();
    updateScreen(p.getPlaybackState(),p.getPlayWhenReady());
    if(!stopped&&events.containsAny(Player.EVENT_TIMELINE_CHANGED,Player.EVENT_PLAYBACK_STATE_CHANGED,Player.EVENT_PLAY_WHEN_READY_CHANGED))syncSoon();
   }
   public void onPlayWhenReadyChanged(boolean play,int reason){
    if(!stopped&&!recovering){paused=!play;if(paused&&selectedGame!=null)monitor.buffering(false);pause.invalidate();mini.refresh();scheduleHdCheck();}
   }
   public void onPlayerError(PlaybackException error){
    if(stopped||recovering)return;
    lastIssue=PlaybackIssue.describe(error);
    if(PlaybackIssue.terminal(error)){
     reused=false;
     if(selectedGame!=null)rejectMedia(playing,preparedStream);
    }
    if(error.errorCode==PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW&&!liveRetry){
     liveRetry=true;engine.seekToDefaultPosition();engine.prepare();return;
    }
    nextMatchSource();
   }
   public void onTracksChanged(androidx.media3.common.Tracks tracks){
    if(!stopped&&managedLive())selectMatchTrack(playId);
   }
   public void onVideoSizeChanged(VideoSize size){
    if(stopped||recovering||size.width<=0||size.height<=0)return;
    vw=size.width;vh=size.height;video.requestLayout();
    if(minHeight()>0&&!stopped&&(vh<minHeight()||fixedPlaying&&vw<1920)){
     int token=playId;
     timer.post(()->{
      if(token==playId&&!stopped&&minHeight()>0&&(vh<minHeight()||fixedPlaying&&vw<1920)){lastIssue="Görüntü "+minHeight()+"p altında";if(fixedPlaying)rememberTR(playing,false,0,true);playbackFrame();nextMatchSource();}
     });
     return;
    }
    if(ready&&!stopped&&selectedGame!=null&&engine.isCurrentMediaItemLive()&&engine.isCurrentMediaItemDynamic())playbackFrame();
    quality.setText(vh+"p");info.setText(label+" · "+vw+"×"+vh+" · "+Feeds.tier(vw,vh));
   }
   public void onRenderedFirstFrame(){
    if(stopped||recovering)return;
    if(selectedGame!=null&&engine.getVideoSize().height>0&&!LiveGate.fullHd(engine.getVideoSize().height))return;
    rollbackSource=null;recoveryUsed=false;
    if(selectedGame!=null&&LiveGate.fullHd(engine.getVideoSize().height))matchLinks.recovered(selectedGame,playing,preparedStream);
    if(selectedGame!=null)monitor.mark(playing,"first_frame_"+engine.getVideoSize().height);
    ready=true;lastIssue="";mini.refresh();
    if(fixedPlaying){
     int owner=playId;
     timer.postDelayed(()->{
      if(owner==playId&&!stopped&&engine.isPlaying()&&BeinHealth.acceptable(vw,vh,minHeight(),
        engine.getAudioFormat()!=null,engine.isCurrentMediaItemLive()&&engine.isCurrentMediaItemDynamic(),true))
       rememberTR(playing,true,98,false,vh,engine.getVideoFormat());
     },15000);
    }
    playbackFrame();again.setVisibility(8);reveal();
    scheduleHdCheck();
   }
   public void onPlaybackStateChanged(int state){
    if(stopped)return;
    if(selectedGame!=null&&ready)monitor.buffering(!paused&&state==Player.STATE_BUFFERING);
    if(state==Player.STATE_ENDED){nextMatchSource();return;}
    int wait=++waitGeneration;
    if(state==Player.STATE_BUFFERING){
     boolean repeated=ready&&!paused&&balance.stall(SystemClock.elapsedRealtime())&&automatic&&!matchQueue.isEmpty();
     int id=playId;
     timer.postDelayed(()->{
      if(id!=playId||wait!=waitGeneration||stopped||paused||engine.getPlaybackState()!=Player.STATE_BUFFERING)return;
      if(!liveRetry&&matchQueue.isEmpty()&&engine.isCurrentMediaItemLive()){
       liveRetry=true;engine.seekToDefaultPosition();engine.prepare();
       timer.postDelayed(()->{if(id==playId&&wait==waitGeneration&&!stopped&&!paused&&engine.getPlaybackState()==Player.STATE_BUFFERING)nextMatchSource();},16000);
      }else nextMatchSource();
     },repeated?3000:ready?10000:25000);
    }
   }
  };
  engine.addListener(playbackListener);
  if(PlaybackService.active&&engine.getCurrentMediaItem()!=null){
   stopped=false;paused=!engine.getPlayWhenReady();ready=engine.getPlaybackState()==Player.STATE_READY;
   activeChannel=PlaybackService.channelKey;
   label=PlaybackService.title;fixedPlaying=label.startsWith(Catalog.TR1+" (");tvPlaying=PlaybackService.tvChannel;info.setText(label);again.setVisibility(View.GONE);
   if(engine.getCurrentMediaItem().localConfiguration!=null)
    playing=preparedStream=engine.getCurrentMediaItem().localConfiguration.uri.toString();
  }
 }
 void halt(){
  stoppedUi();engine.stop();engine.clearMediaItems();PlaybackService.end(this);
 }
 void qualityMenu(){
  if(cast!=null&&cast.connected()){
   dialog().setTitle("Oynatma").setItems(new String[]{"Bu yayını TV’ye gönder","Telefon üzerinden aktar","Görüntü kalitesi"},(d,i)->{
    if(i<2)cast.send(i==1);else resolutionMenu();
   }).show();
  }else resolutionMenu();
 }
 void resolutionMenu(){
  if(fixedPlaying){
   fixedSources();return;
  }
  if(selectedGame!=null){
   dialog().setTitle("Maç kalitesi")
    .setSingleChoiceItems(new String[]{"En yüksek · 1080p ve üzeri","Dengeli · 1080p ve üzeri"},preferHd()?0:1,(d,i)->{
     prefs.edit().putBoolean("matchHd",i==0).apply();
     configure(0);selectMatchTrack(playId);scheduleHdCheck();d.dismiss();
    }).setPositiveButton("Kaynaklar",(d,i)->sources(selectedGame))
    .setNegativeButton("Kapat",null).show();
   return;
  }
  String[] choices={"Otomatik · 720p ve üzeri","En yüksek · Daha fazla veri","En fazla 1080p","720p"};
  dialog().setTitle("Görüntü kalitesi").setSingleChoiceItems(choices,tvQuality(),(d,i)->{
   prefs.edit().putInt("resolution",i).apply();configure(i);d.dismiss();
  }).show();
 }
 int tvQuality(){
  int saved=prefs.getInt("resolution",1);
  return saved>=0&&saved<=3?saved:1;
 }
 void selectMatchTrack(int owner){
  timer.post(()->{
   if(stopped||isDestroyed()||owner!=playId||!managedLive())return;
   androidx.media3.common.TrackSelectionOverride top=MatchTracks.choose(engine.getCurrentTracks(),fixedPlaying||preferHd(),minHeight());
   if(top==null)return;
   androidx.media3.common.TrackSelectionParameters params=engine.getTrackSelectionParameters();
   if(!top.equals(params.overrides.get(top.mediaTrackGroup)))
    engine.setTrackSelectionParameters(params.buildUpon().setOverrideForType(top).build());
  });
 }
 boolean preferHd(){return prefs.getBoolean("matchHd",true);}
 void configure(int i){
  // Media3 may otherwise exceed the minimum when only SD tracks remain.
  if(engine.getTrackSelector() instanceof androidx.media3.exoplayer.trackselection.DefaultTrackSelector){
   androidx.media3.exoplayer.trackselection.DefaultTrackSelector selector=
    (androidx.media3.exoplayer.trackselection.DefaultTrackSelector)engine.getTrackSelector();
   selector.setParameters(selector.buildUponParameters().setExceedVideoConstraintsIfNecessary(!managedLive()));
  }
  boolean hd=fixedPlaying||selectedGame!=null&&preferHd();
  int h=managedLive()?Integer.MAX_VALUE:i==2?1080:i==3?720:Integer.MAX_VALUE;
  engine.setTrackSelectionParameters(engine.getTrackSelectionParameters().buildUpon().clearOverridesOfType(androidx.media3.common.C.TRACK_TYPE_VIDEO).setViewportSize(Integer.MAX_VALUE,Integer.MAX_VALUE,true).setMinVideoSize(fixedPlaying?1920:0,minHeight()).setForceHighestSupportedBitrate(hd||i==1).setMaxVideoSize(Integer.MAX_VALUE,h).build());
 }
 boolean liveRetry;
 void start(){
  recovering=false;lastIssue="";liveRetry=false;waitingForNetwork=false;balance.reset();waitGeneration++;
  if(playing==null)return;
  if(selectedGame!=null)monitor.start(playing);
  player.setVisibility(0);updateHeadline();info.setVisibility(0);
  if(tv){full=true;resize();pause.requestFocus();}
  quiet();stopped=true;engine.stop();ready=false;paused=false;again.setText("Bağlanıyor…");again.setVisibility(0);
  quality.setText("Oto");info.setText(label);reveal();
  int token=++playId;stopped=false;preparedStream="";reused=false;
  PlaybackService.tvChannel=tvPlaying;
  PlaybackService.channelKey=activeChannel;
  refreshChannelMarker();
  mini.refresh();configure(managedLive()?0:tvQuality());
  if(foreground)PlaybackService.begin(this,selectedGame==null?label:selectedGame.name(),managedLive()&&playing.startsWith("http:")&&Feeds.validSport(playing));
  else if(PlaybackService.ahead!=null)PlaybackService.ahead.reset(managedLive()&&playing.startsWith("http:")&&Feeds.validSport(playing));
  if(Feeds.supported(playing)){
   String link=playing;
   String cached=resolved.get(link);
   if(selectedGame!=null&&cached!=null&&!NetworkPolicy.expired(cached,System.currentTimeMillis())&&gate.passed.containsKey(cached)&&gate.allowed(selectedGame,cached)&&
      LiveGate.fullHd(heights.getOrDefault(cached,0))&&(!preferHd()||heights.get(cached)>=Scout.height(label))&&verifiedAt.containsKey(cached)&&
      android.os.SystemClock.elapsedRealtime()-verifiedAt.get(cached)<90000){
    reused=true;prepareStream(cached,token);return;
   }
   String route=selectedGame==null?"":selectedGame.routes.getOrDefault(link,"");
   String alternate=selectedGame==null?"":selectedGame.alternatePages.getOrDefault(link,"");
   resolver.execute(()->{
    if(token!=playId)return;
    String result="";
    if(!alternate.isEmpty())try{result=Feeds.resolve(link,alternate);}catch(Exception ignored){}
    if(result.isEmpty())try{result=Feeds.resolve(link,route);}catch(Exception ignored){}
    if(result.isEmpty()&&Feeds.playerPage(route)&&token==playId)
     try{result=Feeds.resolve(link,"");}catch(Exception ignored){}
    final String stream=result;
    runOnUiThread(()->{
     if(token!=playId||stopped||isDestroyed())return;
     if(stream.isEmpty())nextMatchSource();else prepareStream(stream,token);
    });
   });
   timer.postDelayed(()->{if(token==playId&&!stopped&&!ready&&!paused&&(selectedGame==null||preparedStream.isEmpty()))nextMatchSource();},24000);
  }else prepareStream(playing,token);
 }
 final java.util.concurrent.ExecutorService resolver=java.util.concurrent.Executors.newFixedThreadPool(2);
 void prepareStream(String stream,int token){
  if(selectedGame!=null&&(NetworkPolicy.expired(stream,System.currentTimeMillis())||gate.unavailable.contains(stream))){
   reused=false;lastIssue="Yayın adresi geçersiz";nextMatchSource();return;
  }
  if(selectedGame!=null)monitor.mark(playing,"media3_prepare");
  preparedStream=stream;
  MediaItem.Builder media=new MediaItem.Builder().setUri(stream);
  if(managedLive())media.setLiveConfiguration(new MediaItem.LiveConfiguration.Builder()
    .setTargetOffsetMs(LiveBalance.TARGET).setMinOffsetMs(LiveBalance.MIN).setMaxOffsetMs(LiveBalance.MAX).setMinPlaybackSpeed(0.99f).setMaxPlaybackSpeed(1.03f).build());
  if(StreamOptions.forUrl(stream).isEmpty())engine.setMediaItem(media.build());
  else engine.setMediaSource(new androidx.media3.exoplayer.source.DefaultMediaSourceFactory(MediaInput.http(stream)).createMediaSource(media.build()));
  engine.prepare();engine.play();
  timer.postDelayed(()->firstFrameTimeout(token),selectedGame==null?30000:15000);
 }
 void firstFrameTimeout(int token){
  if(token!=playId||stopped||ready)return;
  if(paused){
   if(selectedGame!=null)timer.postDelayed(()->firstFrameTimeout(token),15000);
   return;
  }
  // Audio-only media can enter STATE_READY without ever showing a picture.
  if(selectedGame==null&&engine.getPlaybackState()==Player.STATE_READY)return;
  if(selectedGame!=null)lastIssue="İlk görüntü alınamadı";
  nextMatchSource();
 }
 void play(int i){play(i,null);}
 void play(int i,String preferred){
  if(i<0||i>=all.size()){Toast.makeText(this,catalogStatus,0).show();return;}
  matchQueue.clear();selectedGame=null;activeChannel=channelKey(all.get(i));label=all.get(i)[0];playing=all.get(i)[2];
  fixedPlaying=all.get(i).length>4;tvPlaying=!fixedPlaying;
  if(fixedPlaying){
   automatic=true;
   int chosen=i-(all.size()-fixedGroups.size());
   if(preferred!=null&&fixedGroups.get(chosen).urls.contains(preferred))playing=preferred;
   for(int offset=0;offset<fixedGroups.size();offset++){
    int j=offset==0?chosen:offset<=chosen?offset-1:offset;
    Catalog.Source src=fixedGroups.get(j);
    for(String url:src.urls)if(!playing.equals(url))matchQueue.add(new String[]{src.title(),url});
   }
  }else for(String url:backups.getOrDefault(playing,Collections.emptyList()))if(!playing.equals(url))matchQueue.add(new String[]{label,url});
  start();
 }
 void toggle(){
  if(tv){if(full)tvBack();else{full=true;resize();pause.requestFocus();}return;}
  full=!full;resize();setRequestedOrientation(full?android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE:android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
  if(!full)timer.postDelayed(()->{if(!full&&!isFinishing()&&getResources().getConfiguration().orientation==1)setRequestedOrientation(-1);},1200);
 }
 void bars(){
  if(Build.VERSION.SDK_INT>=28){
   WindowManager.LayoutParams p=getWindow().getAttributes();
   int mode=full?(Build.VERSION.SDK_INT>=30?3:1):0;
   if(p.layoutInDisplayCutoutMode!=mode){p.layoutInDisplayCutoutMode=mode;getWindow().setAttributes(p);}
  }
  if(Build.VERSION.SDK_INT>=30){
   WindowInsetsController c=getWindow().getInsetsController();
   if(c!=null){c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
    if(full)c.hide(WindowInsets.Type.systemBars());else c.show(WindowInsets.Type.systemBars());}
  }else getWindow().getDecorView().setSystemUiVisibility(full?5894:0);
  if(full)root.setPadding(0,0,0,0);
  root.requestApplyInsets();
 }
 void resize(){
  updateHeadline();bars();top.setVisibility(full?8:0);controls.setVisibility(full?8:0);
  screen.setContentDescription(full?"Küçült":"Tam ekran");screen.invalidate();zoom.setVisibility(full?0:8);
  player.setLayoutParams(new LinearLayout.LayoutParams(-1,full?-1:Math.min(getResources().getDisplayMetrics().widthPixels*9/16,getResources().getDisplayMetrics().heightPixels/3)));
  strip.setPadding(dp(full?28:6),dp(15),dp(full?28:6),dp(full?10:2));video.requestLayout();reveal();
 }
 public void onWindowFocusChanged(boolean b){super.onWindowFocusChanged(b);if(b&&root!=null&&full)bars();}
 void tvBack(){
  halt();full=false;resize();player.setVisibility(View.GONE);updateHeadline();info.setVisibility(View.GONE);list.requestFocus();
 }
 public boolean dispatchKeyEvent(KeyEvent e){
  if(tv&&full){
   int k=e.getKeyCode();
   if(k==KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE||k==KeyEvent.KEYCODE_MEDIA_PAUSE||k==KeyEvent.KEYCODE_MEDIA_PLAY||k==KeyEvent.KEYCODE_MEDIA_STOP){
    if(e.getAction()==KeyEvent.ACTION_DOWN&&e.getRepeatCount()==0){
     if(k==KeyEvent.KEYCODE_MEDIA_STOP)tvBack();
     else if(k==KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE||(k==KeyEvent.KEYCODE_MEDIA_PLAY&&paused)||(k==KeyEvent.KEYCODE_MEDIA_PAUSE&&!paused))pause.performClick();
    }
    return true;
   }
   if(k==KeyEvent.KEYCODE_BACK){if(e.getAction()==KeyEvent.ACTION_UP)tvBack();return true;}
   if(k==KeyEvent.KEYCODE_MENU&&selectedGame!=null){if(e.getAction()==KeyEvent.ACTION_DOWN&&e.getRepeatCount()==0)sources(selectedGame);return true;}
   if(k==KeyEvent.KEYCODE_DPAD_CENTER||k==KeyEvent.KEYCODE_ENTER||k>=19&&k<=22){
    if(e.getAction()==KeyEvent.ACTION_DOWN){
     boolean hidden=!strip.isShown();reveal();
     if(hidden){pause.requestFocus();return true;}
    }
   }
  }
  return super.dispatchKeyEvent(e);
 }
 void leaveTv(){
  if(tv&&!isChangingConfigurations()&&(!stopped||PlaybackService.active))tvBack();
 }
 @Override protected void onStart(){
  super.onStart();windowVisible=true;
  updateScreen(engine.getPlaybackState(),engine.getPlayWhenReady());
 }
 @Override protected void onStop(){
  endTRSession();
  windowVisible=false;updateScreen(Player.STATE_IDLE,false);
  // Some TV launchers switch apps without delivering onUserLeaveHint.
  leaveTv();
  super.onStop();
 }
 protected void onUserLeaveHint(){
  super.onUserLeaveHint();
  if(tv){leaveTv();return;}
  if(Build.VERSION.SDK_INT<31&&mini!=null)mini.enter(false);
 }
 public void onBackPressed(){if(full)toggle();else if(!stopped&&PlaybackService.active)moveTaskToBack(true);else super.onBackPressed();}
 public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);if(mini!=null&&player!=null){full=mini.active||isInPictureInPictureMode()||c.orientation==Configuration.ORIENTATION_LANDSCAPE&&!stopped;resize();}}
 boolean onlyStreams(){return prefs.getBoolean("onlyStreams",true);}
 boolean autoTvMatches(){return tv&&!prefs.contains("onlyStreams");}
 void chooseTvMatches(){
  String[] choices={"Otomatik · Yayın yoksa tüm maçlar","Sadece yayını olan maçlar","Tüm canlı maçlar"};
  dialog().setTitle("Canlı Maçlar").setSingleChoiceItems(choices,autoTvMatches()?0:onlyStreams()?1:2,(d,i)->{
   SharedPreferences.Editor editor=prefs.edit();
   if(i==0)editor.remove("onlyStreams");else editor.putBoolean("onlyStreams",i==1);
   editor.apply();d.dismiss();refresh();
  }).setNegativeButton("Kapat",null).show();
 }
 void refresh(){
  if(isDestroyed()||isFinishing())return;
  if(sports){pump();considerUpgrade();}
  refreshList();
 }
 void refreshList(){if(list==null||backgroundScan)return;
  ArrayList<String[]> previous=shown;shown=new ArrayList<>();String q=norm(search.getText().toString()).replace("saudi","suudi");
  int hidden=0;
  if(sports){
   int alternatives=0;
   for(Feeds.Match game:matchLinks.failures.keySet())if(!matchLinks.options(game).isEmpty())alternatives++;
   String tabText=alternatives==0?"VLC":"VLC · "+alternatives;
   if(!tabText.contentEquals(vlcTab.getText()))vlcTab.setText(tabText);
   boolean require=onlyStreams();
   for(String[] row:games){
    if(!q.isEmpty()&&!row[4].contains(q))continue;
    Feeds.Match m=fixtures.get(Integer.parseInt(row[3]));
    if(vlcMode){
     if(matchLinks.failures.containsKey(m)&&!matchLinks.options(m).isEmpty())shown.add(row);
    }else if(!require||((hasStream(m)||!sharedOptions(m).isEmpty())&&
       (!matchLinks.failures.containsKey(m)||!watchOptions(m).isEmpty()||!optionsFor(m,true).isEmpty())))shown.add(row);
    else hidden++;
   }
   // A TV verifies sources independently. Keep live fixtures accessible
   // while waiting for its first playable stream, respecting explicit filters.
   if(!vlcMode&&shown.isEmpty()&&autoTvMatches()){
    hidden=0;
    for(String[] row:games)if(q.isEmpty()||row[4].contains(q))shown.add(row);
   }
   String warning=board==null||board.errors.isEmpty()?"":board.errors.get(0)+
     (board.errors.size()>1?" +"+(board.errors.size()-1):"")+" · Kaynak sorunu";
   if(hidden>0)warning="Yayın filtresi "+hidden+" maçı gizledi"+(warning.isEmpty()?"":"\n")+warning;
   notice.setText(warning);notice.setVisibility(warning.isEmpty()?View.GONE:View.VISIBLE);
  }else{
   notice.setVisibility(View.GONE);
   for(String[] a:all)if((!only||prefs.getBoolean(favoriteKey(Integer.parseInt(a[3])),false))&&(filter.isEmpty()||filter.equals(a[1]))&&norm(a[0]+a[1]).contains(q))shown.add(a);
   shown.sort((a,b)->Integer.compare(b.length,a.length));
   notice.setText(shown.size()+" kanal · "+(filter.isEmpty()?catalogStatus:filter));
  }
  boolean empty=sports&&shown.isEmpty();
  emptyMatches.setVisibility(empty?View.VISIBLE:View.GONE);
  list.setVisibility(empty?View.GONE:View.VISIBLE);
  if(empty){
   String reason=board==null?"Canlı maçlar aranıyor…":board.message(!board.success&&disconnected());
   if(hidden>0)reason="Eşleşen maçları görmek için Ayarlar’dan yayın filtresini kapatın.";
   if(reason.isEmpty())reason=!q.isEmpty()?"Aramayla eşleşen maç bulunamadı":
     browsing&&(reportPending||matching||ranking||!dirty.isEmpty()||!resolving.isEmpty()||
       !gate.sampling.isEmpty()||probe!=null||requestedEvents.size()>eventResults.size())?
       "1080p ve üzeri yayınlar kontrol ediliyor…":"Henüz 1080p veya üzeri yayın doğrulanamadı";
   if(onlyStreams()&&!autoTvMatches()&&!games.isEmpty()&&q.isEmpty())
    reason=games.size()+" canlı maç · "+reason+(tv?"\nAyarlar → Canlı Maçlar → Tüm canlı maçlar":"");
   if(vlcMode)reason=!q.isEmpty()?"Aramayla eşleşen VLC yayını yok":
     matchLinks.failures.keySet().stream().anyMatch(matchLinks::pending)?"VLC yayınları kontrol ediliyor…":
     "Lydia’nın açamadığı ve bu cihazda doğrulanan 1080p ve üzeri yayınlar burada görünür.";
   emptyMatches.setText(reason);
  }
  updateList(previous);
  if(sports&&refreshSheet!=null)refreshSheet.run();
  if(tv&&sports&&!shown.isEmpty()&&!full&&!search.hasFocus()&&(getCurrentFocus()==null||football.hasFocus()))list.requestFocus();
 }
 void updateList(List<String[]> previous){
  int first=list.getFirstVisiblePosition();
  boolean same=sports&&previous.size()==shown.size();
  if(same)for(int i=0;i<shown.size();i++)if(previous.get(i)!=shown.get(i)){same=false;break;}
  if(same){
   for(int i=0;i<list.getChildCount()&&first+i<shown.size();i++){
    Object tag=list.getChildAt(i).getTag();
    if(tag instanceof MatchCard)((MatchCard)tag).bind(fixtures.get(Integer.parseInt(shown.get(first+i)[3])));
   }
   return;
  }
  int anchor=tv&&list.hasFocus()?list.getSelectedItemPosition():first;
  View child=anchor>=first?list.getChildAt(anchor-first):null;
  int offset=child==null?0:child.getTop()-list.getPaddingTop();
  int target=sports&&child!=null&&anchor<previous.size()?shown.indexOf(previous.get(anchor)):-1;
  ((BaseAdapter)list.getAdapter()).notifyDataSetChanged();
  if(target>=0&&target!=anchor)list.setSelectionFromTop(target,offset);
 }
 volatile int seq;
 final java.util.concurrent.ExecutorService catalogPool=java.util.concurrent.Executors.newFixedThreadPool(5);
 volatile Directory directory=Directory.build(Collections.emptyList());

 // Publish completed batches in arrival order. A slow playlist cannot delay
 // the first directory, and a later refresh keeps the old index until complete.
 volatile long lastDirectory;
 synchronized void loadDirectory(int ticket){
  if(ticket!=seq)return;
  java.util.concurrent.CompletionService<String> completed=new java.util.concurrent.ExecutorCompletionService<>(catalogPool);
  List<java.util.concurrent.Future<String>> jobs=new ArrayList<>();
  boolean cold=directory.urls.isEmpty();
  try{
   jobs.add(completed.submit(()->Feeds.get(Feeds.WORLD.replace("live.json","sports.m3u"))));
   Scout config=scout;
   if(System.currentTimeMillis()-configAt>1800000){
    java.util.concurrent.Future<String> update=read(Scout.CONFIG);
    try{config=new Scout(update.get(1500,java.util.concurrent.TimeUnit.MILLISECONDS));installScout(config,ticket);}
    catch(Exception slow){
     // Use the current configuration immediately and keep the refresh running.
     discovery.execute(()->{
      try{Scout next=new Scout(update.get());installScout(next,ticket);}
      catch(Exception ignored){}
     });
    }
   }
   for(String url:config==null?Arrays.asList(Directory.URLS):config.catalogs){
    if(ticket!=seq)return;
    jobs.add(completed.submit(()->ticket==seq?Feeds.get(url):""));
   }
   List<String> texts=new ArrayList<>();
   int pending=jobs.size();
   while(pending>0&&ticket==seq){
    java.util.concurrent.Future<String> done=completed.poll(250,java.util.concurrent.TimeUnit.MILLISECONDS);
    if(done==null)continue;
    pending--;
    String body=result(done);
    if(!body.contains("#EXTINF"))continue;
    texts.add(body);
    if(cold&&pending>0&&(texts.size()==1||texts.size()==5||texts.size()==15)){
     Directory partial=Directory.build(texts);
     if(ticket!=seq)return;
     if(!partial.urls.isEmpty()){
      directory=partial;
      timer.post(()->{if(ticket==seq&&sports){invalidateAll();debounce();}});
     }
    }
   }
   if(ticket!=seq)return;
   Directory update=Directory.build(texts);
   if(ticket==seq&&!update.urls.isEmpty()){directory=update;lastDirectory=SystemClock.elapsedRealtime();}
  }catch(InterruptedException stop){Thread.currentThread().interrupt();}
   catch(RuntimeException invalid){if(ticket==seq)android.util.Log.w("Lydia","Katalog güncellenemedi");}
  finally{for(java.util.concurrent.Future<String> job:jobs)if(!job.isDone())job.cancel(true);}
 }
 final Set<String> domestic=new HashSet<>();
 final Map<String,List<String[]>> byChannel=new HashMap<>();
 JSONObject sportsCatalog=new JSONObject();
 final Map<Feeds.Match,LinkedHashMap<String,String>> cachedStreams=new IdentityHashMap<>();
 void index(String title,String url){byChannel.computeIfAbsent(Feeds.stationKey(title),k->new ArrayList<>()).add(new String[]{title,url});}
 final LiveScan scan=new LiveScan();
 final java.util.concurrent.ExecutorService indexes=java.util.concurrent.Executors.newFixedThreadPool(6);
 final LiveGate gate=new LiveGate();
 final java.util.concurrent.ExecutorService lookup=java.util.concurrent.Executors.newFixedThreadPool(LiveScan.SLOTS);
 final Set<String> resolving=new HashSet<>(),lateHints=new HashSet<>();
 final Map<String,String> resolved=new HashMap<>();
 final Map<String,Integer> heights=new HashMap<>(),frameRates=new HashMap<>(),bitrates=new HashMap<>();
 void resolveCandidate(String link,String route){
  if(!resolving.add(link))return;
  monitor.mark(link,"resolve_start");
  int ticket=seq;
  String alternate="";
  boolean hd=false;
  for(Feeds.Match game:fixtures)if(LiveGate.fullHd(game.videoHeights.getOrDefault(link,0))){
   hd=true;alternate=game.alternatePages.getOrDefault(link,"");break;
  }
  final String second=alternate;
  final boolean confirmed=hd;
  lookup.execute(()->{
   if(ticket!=seq)return;
   String result="";
   if(!second.isEmpty())try{result=Feeds.resolve(link,second,true);}catch(Exception ignored){}
   if(result.isEmpty())try{result=Feeds.resolve(link,route,!confirmed);}catch(Exception ignored){}
   // The provider can replace the embedded player between index updates.
   if(ticket==seq&&result.isEmpty()&&Feeds.playerPage(route))
    try{result=Feeds.resolve(link,"",true);}catch(Exception ignored){}
   Feeds.Sample sample=null;
   String issue="";
   if(ticket==seq&&!result.isEmpty())try{
    sample=Feeds.videoSample(result,VideoHeight::read);
    if(sample==null)issue="empty_sample";
   }catch(Feeds.Denied blocked){issue="denied";}
    catch(java.net.SocketTimeoutException timeout){issue="sample_timeout";}
    catch(Exception unavailable){issue="sample_error";}
   // Local discovery has no server measurement. A first-read timeout still
   // deserves one re-resolution, even for a never-before-seen player.
   boolean retrying=sample==null&&!issue.isEmpty()&&!issue.equals("denied")&&ticket==seq;
   if(retrying){
    try{
     String retry=Feeds.resolve(link,route,true);
     if(!retry.isEmpty()&&ticket==seq){
      result=retry;sample=Feeds.videoSample(retry,VideoHeight::read);
     }
    }catch(Feeds.Denied blocked){issue="denied";}catch(Exception ignored){}
   }
   final String initialIssue=issue;
   final String stream=result;
   int size=sample==null?0:VideoHeight.read(sample.data);
   final int height=size;
   final int estimate=sample==null?0:sample.kbps;
   final int target=sample==null?0:sample.decoderTarget;
   timer.post(()->{
    if(ticket!=seq||isDestroyed())return;
    resolving.remove(link);
    if(!stopped&&ready&&link.equals(playing)&&gate.passed.containsKey(preparedStream)){debounce();return;}
    if(!initialIssue.isEmpty())monitor.mark(link,initialIssue);
    if(initialIssue.equals("denied")){
     rejectMedia(link,stream);resolved.put(link,"");invalidateAll();debounce();return;
    }
    if(retrying)monitor.mark(link,height>0?"retry_measured":"retry_unmeasured");
    monitor.bind(link,stream);
    monitor.mark(link,stream.isEmpty()?"resolution_failed":height==0?"resolved_unmeasured":"sample_"+height+"p");
    resolved.put(link,stream);
    // A resolved address without a measurable sample still needs a direct
    // HLS check before the hardware decoder gets the last word.

    // A segment can start between keyframes. Leave unknown sizes for the
    // Media3 first-frame check instead of completing an unmeasured probe.
    if(height==0&&target>=1080&&!stream.isEmpty()&&(probe==null||!stream.equals(probe.link))){
     gate.sampled(stream,0,target);
     monitor.mark(stream,"decoder_pending_"+target);
    }
    if(height>0){
     if(estimate>0)bitrates.put(stream,estimate);
     scan.measured(link,height);heights.put(stream,height);verifiedAt.put(stream,SystemClock.elapsedRealtime());
     if(probe==null||!stream.equals(probe.link))gate.sampled(stream,height,target);
     if(!LiveGate.fullHd(height)||target>height)monitor.mark(stream,"decoder_pending_"+target);
    }
    for(Feeds.Match game:fixtures)if(game.web.containsValue(link)){
     invalidateMatch(game);
    }
    if(height>0){verifiedAt.put(stream,android.os.SystemClock.elapsedRealtime());}
    debounce();
   });
  });
 }
 static final int SAMPLE_SLOTS=5;
 final java.util.concurrent.ExecutorService samplePool=java.util.concurrent.Executors.newFixedThreadPool(SAMPLE_SLOTS);
 final Map<String,Map<String,List<FixtureFeeds.Item>>> fixtureLists=new LinkedHashMap<>();
 final java.util.concurrent.ExecutorService feedReaders=java.util.concurrent.Executors.newFixedThreadPool(3);
 void installScout(Scout next,int ticket){
  if(ticket!=seq)return;
  Scout old=scout;
  scout=next;configAt=System.currentTimeMillis();
  if(old==null||!next.fixtures.equals(old.fixtures))timer.post(()->{
   if(ticket!=seq||isDestroyed()||!sports||!scanActive())return;
   fixtureLists.keySet().removeIf(feed->old==null||!Objects.equals(old.fixtures.get(feed),next.fixtures.get(feed)));
   invalidateAll();debounce();fetchFixtureLists(ticket);
  });
 }
 final Map<String,Integer> fixturePending=new HashMap<>();
 void fetchFixtureLists(int ticket){
  Scout sources=scout;
  if(sources==null)return;
  sources.fixtures.forEach((feed,hosts)->{
   if(Objects.equals(fixturePending.put(feed,ticket),ticket))return;
   feedReaders.execute(()->{
   if(ticket!=seq)return;
   try{
    String playlist=Feeds.quick(feed);
    if(!playlist.contains("#EXTINF:")&&!playlist.trim().equals("#EXTM3U"))return;
    Map<String,List<FixtureFeeds.Item>> index=FixtureFeeds.index(
      FixtureFeeds.parse(playlist,hosts,System.currentTimeMillis()));
    timer.post(()->{
     if(ticket!=seq||isDestroyed()||!sports)return;
     if(scout==null||!hosts.equals(scout.fixtures.get(feed)))return;
     fixtureLists.put(feed,index);invalidateAll();debounce();
    });
   }catch(Exception ignored){}
   finally{timer.post(()->{
    if(fixturePending.remove(feed,ticket)&&ticket==seq&&scanActive()&&sports&&!isDestroyed()
       &&scout!=null&&scout.fixtures.containsKey(feed)&&!hosts.equals(scout.fixtures.get(feed)))fetchFixtureLists(ticket);
   });}
   });
  });
 }
 void sampleDirect(String url,int owner){
  samplePool.execute(()->{
   if(owner!=seq)return;
   int value=0,peak=0;
   try{
    Feeds.Sample sample=Feeds.liveSample(url,VideoHeight::read);

    if(sample!=null){
     value=VideoHeight.read(sample.data);peak=sample.decoderTarget;

    }
   }catch(Feeds.Denied denied){value=-1;}catch(Exception ignored){}
   int height=value,target=peak;
   timer.post(()->{
    if(owner!=seq||isDestroyed())return;
    monitor.mark(url,height<0?"denied":height==0?"sample_failed":"sample_"+height+"p");
    gate.sampled(url,height,target);
    if(height>=0&&(!LiveGate.fullHd(height)||target>height))monitor.mark(url,"decoder_pending_"+target);
    if(height>0)heights.put(url,height);
    if(height>0)verifiedAt.put(url,SystemClock.elapsedRealtime());
    if(LiveGate.fullHd(height))retryCounts.remove(url);
    debounce();
   });
  });
 }
 boolean foreground,backgroundScan;
 boolean scanActive(){return foreground||backgroundScan;}
 void stopBackgroundScan(){
  if(!backgroundScan)return;
  backgroundScan=false;
  stopScores();
  quiet();
 }
 Probe probe;
 void resetProbe(){resetProbe(false);}
 void resetProbe(boolean renew){
  ranking=false;matching=false;dirty.clear();retryCounts.clear();
  if(renew){
   long now=System.currentTimeMillis();
   Set<String> activeUrls=new HashSet<>();
   for(Feeds.Match game:fixtures)if(game.live(now))activeUrls.addAll(candidates(game).values());
   gate.renew(activeUrls,verifiedAt,SystemClock.elapsedRealtime(),now);
   pruneMedia();
   cachedStreams.values().forEach(links->links.values().retainAll(gate.passed.keySet()));
  }else{
   cachedStreams.clear();fixtureLists.clear();gate.reset();verifiedAt.clear();
   resolved.clear();heights.clear();frameRates.clear();bitrates.clear();
  }
  currentCatalog=renew?NetworkPolicy.cached(System.currentTimeMillis()):"";reportPending=false;polling.clear();pulseRound=0;
  if(probe!=null)probe.close();
  guideTargets.clear();reverseGuides.clear();streamRows.clear();timer.removeCallbacks(pulse);timer.removeCallbacks(joinGuides);joinScheduled=false;scan.reset();requestedEvents.clear();eventResults.clear();resolving.clear();lateHints.clear();
 }
 void pruneMedia(){
  Set<String> media=new HashSet<>(gate.passed.values());
  verifiedAt.keySet().retainAll(media);heights.keySet().retainAll(media);
  frameRates.keySet().retainAll(media);bitrates.keySet().retainAll(media);
  resolved.values().retainAll(media);
 }
 // A successful check stays visible during revalidation, but never indefinitely.
 void maintainChecks(){
  refreshPersonalIfNeeded();
  long elapsed=SystemClock.elapsedRealtime(),now=System.currentTimeMillis();
  retryCounts.keySet().removeIf(url->!gate.attempted.contains(url)&&!gate.sampled.contains(url));
  for(String url:new ArrayList<>(gate.passed.keySet())){
   String media=gate.passed.get(url);
   if(LiveGate.expired(media,verifiedAt,elapsed,now)){
    monitor.mark(url,"expired_recheck");gate.targets.remove(url);
    gate.passed.remove(url);gate.attempted.remove(url);gate.sampled.remove(url);
    resolved.values().removeIf(media::equals);heights.remove(media);verifiedAt.remove(media);
   }else if(elapsed-verifiedAt.get(media)>=LiveGate.RECHECK_MS&&!gate.sampling.contains(url)
      &&(probe==null||!probe.link.equals(url))){
    if(gate.attempted.remove(url))gate.sampled.remove(url);
   }
  }
 }
 void scanReport(){
  int candidates=0,readyCount=0,shared=0,checking=0;
  for(Feeds.Match m:fixtures){
   Map<String,String> links=cachedStreams.get(m);
   boolean catalogReady=!sharedOptions(m).isEmpty();
   if(!catalogReady&&(links==null||links.isEmpty()))continue;
   candidates++;
   if(catalogReady||hasStream(m))readyCount++;
   else if(gate.conflicts.containsAll(links.values()))shared++;
   else if(looking(m))checking++;
  }
  android.util.Log.i("LydiaScan","live="+fixtures.size()+" noCandidate="+(fixtures.size()-candidates)
   +" sharedOnly="+shared+" checking="+checking+" unverified="+(candidates-shared-checking-readyCount)
   +" verified="+readyCount+" deniedUrls="+gate.unavailable.size()+" resolving="+resolving.size());
 }
 void pump(){
  if(!sports||!scanActive()||isDestroyed()||(!browsing&&!watchScan()))return;
  List<Map<String,String>> rows=new ArrayList<>();
  List<Map<String,String>> recent=new ArrayList<>();
  long now=System.currentTimeMillis();
  for(Feeds.Match m:fixtures){
   Map<String,String> options=candidates(m);
   if(options.isEmpty()||!LiveGate.eligible(m,now))continue;
   if(m.start>0&&now-m.start<600000&&!hasStream(m))recent.add(options);
   else rows.add(options);
  }
  rows.addAll(0,recent);
  updateCandidates();
  gate.index(rows);
  gate.attribute(fixtures,cachedStreams,resolved);
  for(String url:gate.conflicts)monitor.mark(url,"ambiguous_fixture");
  for(String url:gate.owners.keySet())monitor.mark(url,"unique_event");
  rankCandidates();
  if(!browsing){
   // One lightweight transport check, no second decoder during playback.
   Map<String,String> pending=new LinkedHashMap<>(candidates(selectedGame));
   // A low label can describe the first rendition of an adaptive master.
   pending.values().removeIf(url->url.equals(preparedStream)||url.equals(playing));
   for(String url:gate.samples(Collections.singletonList(pending),heights,1))sampleDirect(url,seq);
   return;
  }
  for(String url:gate.samples(rows,heights,SAMPLE_SLOTS))sampleDirect(url,seq);
  if(probe!=null)return;
  String link=gate.next(rows,heights);
  if(link==null)return;
  monitor.mark(link,"decoder_start");
  probe=new Probe(link);probe.open(link);
 }
 boolean ranking;
 void rankCandidates(){
  int slots=(browsing?LiveScan.SLOTS:1)-resolving.size();
  if(ranking||slots<=0)return;
  List<Feeds.Match> allLinks=new ArrayList<>();
  for(Feeds.Match m:fixtures){
   if(m.web.isEmpty()||!browsing&&m!=selectedGame)continue;
   boolean pending=false;
   for(String url:m.web.values())if(!gate.unavailable.contains(url)&&!resolved.containsKey(url)&&!resolving.contains(url)&&Feeds.supported(url)){
    pending=true;break;
   }
   if(!pending)continue;
   allLinks.add(m.copy());
  }
  if(allLinks.isEmpty())return;
  int ticket=seq;
  ranking=true;
  Set<String> done=new HashSet<>(resolved.keySet()),running=new HashSet<>(resolving);
  done.addAll(gate.unavailable);
  if(!browsing)done.add(playing);
  LiveScan snapshot=new LiveScan();
  snapshot.previous.putAll(scan.previous);snapshot.current.putAll(scan.current);
  snapshot.last.putAll(scan.last);snapshot.turn=scan.turn;
  lookup.execute(()->{
   if(ticket!=seq)return;
   Map<String,String> next=new LinkedHashMap<>();
   try{
    long now=System.currentTimeMillis();
    next.putAll(snapshot.batch(allLinks,done,running,slots,now));
   }catch(RuntimeException badRow){android.util.Log.w("Lydia","Yayın sıralaması güncellenemedi");}finally{
    timer.post(()->{
     if(ticket!=seq||isDestroyed())return;
     ranking=false;
     scan.turn=snapshot.turn;
     for(String link:next.keySet()){
      if(resolved.containsKey(link)||fixtures.stream().noneMatch(m->m.web.containsValue(link)))continue;
      scan.last.put(link,snapshot.last.get(link));
      resolveCandidate(link,next.get(link));
     }
    });
   }
  });
 }
 final Map<String,Integer> retryCounts=new HashMap<>();
 void retryProbe(String url,int owner){
  int count=retryCounts.merge(url,1,Integer::sum);
  if(count>2)return; // later attempts use the normal maintenance interval
  monitor.mark(url,"retry_scheduled_"+count);
  timer.postDelayed(()->{
   if(owner!=seq||!sports||!scanActive()||!browsing||isDestroyed()||
      !Integer.valueOf(count).equals(retryCounts.get(url))||gate.passed.containsKey(url)||
      gate.sampling.contains(url)||gate.unavailable.contains(url)||gate.conflicts.contains(url)||
      probe!=null&&url.equals(probe.link))return;
   for(Feeds.Match game:fixtures){
    Map<String,String> row=cachedStreams.get(game);
    if(row==null||!row.containsValue(url)||!gate.allowed(game,url)||!game.live(System.currentTimeMillis()))continue;
    gate.attempted.remove(url);gate.sampled.remove(url);heights.remove(url);
    monitor.mark(url,"retry_start_"+count);debounce();break;
   }
  },count==1?5000:15000);
 }
 class Probe implements Player.Listener{
  final String link;
  final int ticket=seq;
  String stream;
  ExoPlayer check;
  Surface surface;
  android.graphics.SurfaceTexture texture;
  final Runnable timeout=this::timedOut;
  void timedOut(){monitor.mark(link,"decoder_timeout");finish(false);}
  boolean waitingForUpgrade,rendered;
  final Runnable settle=()->{
   if(probe==this&&check!=null&&rendered&&check.isCurrentMediaItemLive()&&check.isCurrentMediaItemDynamic()&&videoHeight()>0)finish(true);
  };
  Probe(String link){this.link=link;}
  void open(String media){
   if(probe!=this||ticket!=seq)return;
   if(media==null||media.isEmpty()){finish(false);return;}
   timer.postDelayed(timeout,15000);
   stream=media;
   try{
    texture=new android.graphics.SurfaceTexture(false);
    surface=new Surface(texture);
    check=newPlayer(media);
    check.setVolume(0);
    check.setTrackSelectionParameters(check.getTrackSelectionParameters().buildUpon()
      .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_AUDIO,true)
      .setViewportSize(Integer.MAX_VALUE,Integer.MAX_VALUE,true)
      .setMinVideoSize(0,1080).setForceHighestSupportedBitrate(true).build());
    check.setVideoSurface(surface);
    check.addListener(this);
    check.setMediaItem(MediaItem.fromUri(media));
    check.prepare();
   }catch(RuntimeException failure){finish(false);}
  }
  // TV codecs can report size or a live timeline after the first rendered frame.
  public void onTracksChanged(androidx.media3.common.Tracks tracks){
   if(probe!=this||ticket!=seq||check==null)return;
   androidx.media3.common.TrackSelectionOverride top=MatchTracks.highest(tracks);
   if(top==null)return;
   androidx.media3.common.TrackSelectionParameters params=check.getTrackSelectionParameters();
   if(!top.equals(params.overrides.get(top.mediaTrackGroup)))
    check.setTrackSelectionParameters(params.buildUpon().setOverrideForType(top).build());
  }
  public void onRenderedFirstFrame(){rendered=true;confirmFrame();}
  public void onEvents(Player player,Player.Events events){if(rendered)confirmFrame();}
  void confirmFrame(){
   if(probe!=this||ticket!=seq||check==null)return;
   if(!check.isCurrentMediaItemLive()||!check.isCurrentMediaItemDynamic()||videoHeight()<=0)return;
   if(videoHeight()>=Math.max(1080,gate.targets.getOrDefault(link,0)))finish(true);
   else if(!waitingForUpgrade){
    waitingForUpgrade=true;timer.postDelayed(settle,2600);
   }
  }
  int videoHeight(){
   int height=check.getVideoSize().height;
   androidx.media3.common.Format format=check.getVideoFormat();
   return height>0||format==null?height:format.height;
  }
  public void onPlayerError(PlaybackException error){
   if(probe!=this||ticket!=seq)return;
   if(PlaybackIssue.terminal(error))rejectMedia(link,stream);
   monitor.mark(link,"decoder_error_"+error.errorCode);
   finish(false);
  }
  void finish(boolean frame){
   if(probe!=this||ticket!=seq)return;
   if(frame&&check!=null){
    androidx.media3.common.Format f=check.getVideoFormat();
    int max=videoHeight();
    int fps=f==null?0:Math.max(0,Math.round(f.frameRate));
    int kbps=f==null?0:Math.max(0,f.bitrate/1000);
    frame=max>0;
    if(max>0){
     heights.put(link,max);frameRates.put(link,fps);bitrates.put(link,kbps);
     for(Map.Entry<String,String> route:resolved.entrySet())if(link.equals(route.getValue()))scan.measured(route.getKey(),max);
    }
   }
   monitor.mark(link,frame?(LiveGate.fullHd(videoHeight())?"probe_frame_":"below_minimum_")+videoHeight()+"p":"probe_failed");
   gate.targets.remove(link);
   if(frame&&LiveGate.fullHd(videoHeight())){
    retryCounts.remove(link);
    for(Feeds.Match game:matchLinks.failures.keySet())matchLinks.recovered(game,playbackLink(game,link),link);
   }
   if(!frame&&!gate.conflicts.contains(link)&&!gate.unavailable.contains(link)){
    // Retry transient decoder failures after the first pass.
    retryProbe(link,ticket);
    for(Feeds.Match game:fixtures){
     Map<String,String> row=cachedStreams.get(game);
     if(row!=null&&row.containsValue(link)&&gate.allowed(game,link))matchLinks.rejected(game,playbackLink(game,link),link);
    }
   }
   gate.finish(link,stream,check!=null&&check.isCurrentMediaItemLive()&&check.isCurrentMediaItemDynamic(),frame);
   if(frame&&gate.passed.containsKey(link)){verifiedAt.put(link,android.os.SystemClock.elapsedRealtime());}
   close();
   timer.post(()->{if(ticket==seq&&scanActive())refresh();});
  }
  void close(){
   probe=null;timer.removeCallbacks(timeout);timer.removeCallbacks(settle);

   if(check!=null){check.removeListener(this);check.release();}
   if(surface!=null)surface.release();
   if(texture!=null)texture.release();
  }
 }
 LiveGate.Shared shared=new LiveGate.Shared(0);
 Map<String,String> sharedOptions(Feeds.Match m){
  Map<String,String> options=shared.options(m,System.currentTimeMillis());
  if(options.isEmpty())return options;
  Map<String,String> safe=new LinkedHashMap<>(options);
  long elapsed=SystemClock.elapsedRealtime();
  safe.values().removeIf(url->{
   String media=resolved.getOrDefault(url,url);
   Integer measured=heights.get(media);
   Long when=verifiedAt.get(media);
   return measured!=null&&measured>0&&!LiveGate.fullHd(measured)&&when!=null&&elapsed-when<LiveGate.RECHECK_MS;
  });
  safe.keySet().removeIf(label->!LiveGate.fullHd(Scout.height(label)));
  safe.values().removeIf(u->{
   String media=resolved.getOrDefault(u,u);
   if(gate.unavailable.contains(u)||gate.unavailable.contains(media)||NetworkPolicy.expired(u,System.currentTimeMillis()))return true;
   boolean conflict=!gate.allowed(m,u)||!gate.allowed(m,media);
   if(conflict)monitor.mark(u,"conflict");
   return conflict;
  });
  return safe;
 }
 LinkedHashMap<String,String> watchOptions(Feeds.Match m){return optionsFor(m,false);}
 LinkedHashMap<String,String> optionsFor(Feeds.Match m,boolean guesses){
  LinkedHashMap<String,String> local=direct(m);
  Map<String,String> extra=sharedOptions(m);

  // Preserve the best measured rendition for a route. The player reports
  // the actual decoded size independently, including any bandwidth fallback.
  Map<String,String> labels=new HashMap<>();
  for(Map.Entry<String,String> e:local.entrySet())labels.put(playbackLink(m,e.getValue()),e.getKey());
  for(Map.Entry<String,String> e:extra.entrySet()){
   String url=e.getValue(),key=e.getKey();
   String route=playbackLink(m,url),prior=labels.get(route);
   if(prior!=null){
    String media=resolved.getOrDefault(route,url);
    if(recentMeasurement(media)||Scout.height(prior)>=Scout.height(key))continue;
    local.remove(prior);
   }
   while(local.containsKey(key))key+=" +";
   local.put(key,url);labels.put(route,key);
  }
  local.values().removeIf(url->stationGuess(m,url)!=guesses);
  LinkedHashMap<String,String> ordered=Scout.order(local,domestic,false);
  // A single close-up is inconclusive. Use picture evidence within a resolution tier.
  if(ordered.size()>1){
   Map<String,Integer> signals=new HashMap<>(),access=new HashMap<>();
   Map<String,Integer> history=new HashMap<>(),fps=new HashMap<>(),rate=new HashMap<>();
   boolean recent=System.currentTimeMillis()-shared.stamp<1500000L;
   for(Map.Entry<String,String> e:ordered.entrySet()){
    String key=e.getKey(),route=playbackLink(m,e.getValue()),media=resolved.getOrDefault(route,e.getValue());
    // The current device is the best signal for availability on its network.
    access.put(key,(recentMeasurement(media)?0:2)+(domestic.contains(media)||Scout.local(key)?0:1));
    signals.put(key,recent?shared.evidence(route,e.getValue()):1);
    history.put(key,monitor.score(route));
    fps.put(key,Math.max(Scout.fps(key),frameRates.getOrDefault(media,0)));
    rate.put(key,Math.max(Scout.rate(key),bitrates.getOrDefault(media,0)));
   }
   List<String> keys=new ArrayList<>(ordered.keySet());
   keys.sort(Comparator.<String>comparingInt(k->signals.get(k)==3?0:1)
      .thenComparingInt(k->-Scout.height(k))
      .thenComparingInt(k->history.get(k)<0?1:0)
      .thenComparingInt(access::get).thenComparingInt(k->-signals.get(k)).thenComparingInt(k->-history.get(k))
      .thenComparingInt(k->-fps.get(k)).thenComparingInt(k->-rate.get(k)));
   for(String key:keys)ordered.put(key,ordered.remove(key));
  }
  // Keep temporarily failing links available for manual retry, but try healthy ones first.
  long now=SystemClock.elapsedRealtime();
  if(!unstable.isEmpty())for(String key:new ArrayList<>(ordered.keySet())){
   String media=ordered.get(key);
   if(unstable.getOrDefault(playbackLink(m,media),0L)>now||unstable.getOrDefault(media,0L)>now)
    ordered.put(key,ordered.remove(key));
  }
  if(matchLinks.failures.containsKey(m))ordered.values().removeIf(media->{
   String route=playbackLink(m,media);
   boolean blocked=matchLinks.failed(m,route,resolved.getOrDefault(route,media));
   if(blocked)monitor.mark(route,"prior_playback_error");
   return blocked;
  });
  return ordered;
 }
 boolean recentMeasurement(String media){
  Long stamp=verifiedAt.get(media);
  long now=SystemClock.elapsedRealtime();
  return stamp!=null&&now>=stamp&&now-stamp<LiveGate.RECHECK_MS&&LiveGate.fullHd(heights.getOrDefault(media,0));
 }
 LinkedHashMap<String,String> direct(Feeds.Match m){
  if(!hasStream(m))return new LinkedHashMap<>();
  Map<String,String> visible=gate.playable(m,candidates(m),heights,System.currentTimeMillis());
  LinkedHashMap<String,String> measured=new LinkedHashMap<>();
  for(Map.Entry<String,String> entry:visible.entrySet()){
   int h=heights.getOrDefault(entry.getValue(),0);
   String label=entry.getKey();
   int fps=frameRates.getOrDefault(entry.getValue(),0),rate=bitrates.getOrDefault(entry.getValue(),0);
   if(rate>0)label=Scout.RATE.matcher(label).replaceAll("").trim();
   if(h>0)label="▶ "+h+"p · "+(fps>0?fps+"fps · ":"")+(rate>0?"≈"+rate+"kbps · ":"")+label.replaceFirst("^▶ +([0-9]+p · )?","");
   if(measured.containsKey(label))label+=" · "+(measured.size()+1);
   measured.put(label,entry.getValue());
  }
  return Scout.order(measured,domestic,false);
 }
 // The UI only reads completed matches. A single worker consumes small batches,
 // so a burst of catalogue updates cannot queue a full scan per callback.
 final java.util.concurrent.ExecutorService candidatePool=java.util.concurrent.Executors.newSingleThreadExecutor();
 final Set<Feeds.Match> dirty=new LinkedHashSet<>();
 boolean matching;
 void invalidateAll(){dirty.addAll(fixtures);}
 void invalidateMatch(Feeds.Match m){if(cachedStreams.containsKey(m))dirty.add(m);}
 boolean hasStream(Feeds.Match m){
  if(gate.passed.isEmpty())return false;
  for(String url:candidates(m).values()){
   String media=gate.passed.get(url);
   if(media!=null&&gate.allowed(m,url)&&LiveGate.fullHd(heights.getOrDefault(media,0)))
    return LiveGate.eligible(m,System.currentTimeMillis());
  }
  return false;
 }
 LinkedHashMap<String,String> candidates(Feeds.Match m){
  long now=System.currentTimeMillis();
  if(!m.airIds.isEmpty()&&m.airIds.values().removeIf(stop->stop<=now)){
   cachedStreams.remove(m);dirty.add(m);
  }
  LinkedHashMap<String,String> current=cachedStreams.get(m);
  if(current==null){
   current=new LinkedHashMap<>();cachedStreams.put(m,current);dirty.add(m);
  }
  if(!current.isEmpty())current.values().removeIf(url->NetworkPolicy.expired(url,now));
  return current;
 }
 void retainVerified(Feeds.Match game,LinkedHashMap<String,String> links,long elapsed,long now){
  if(!game.live(now)||gate.passed.isEmpty())return;
  Map<String,String> prior=cachedStreams.get(game);
  if(prior==null)return;
  for(Map.Entry<String,String> entry:prior.entrySet()){
   String url=entry.getValue(),media=gate.passed.get(url);
   if(media==null||links.containsValue(url)||gate.conflicts.contains(url)||gate.unavailable.contains(url)
      ||!LiveGate.fullHd(heights.getOrDefault(media,0))||LiveGate.expired(media,verifiedAt,elapsed,now)
      ||NetworkPolicy.expired(url,now))continue;
   String label=entry.getKey();
   while(links.containsKey(label))label+=" +";
   links.put(label,url);
   if(prior instanceof MatchCandidates&&links instanceof MatchCandidates&&((MatchCandidates)prior).specific.contains(url))
    ((MatchCandidates)links).specific.add(url);
  }
 }
 void updateCandidates(){
  if(matching||dirty.isEmpty()||!scanActive()||isDestroyed()||(!browsing&&(!watchScan()||!dirty.contains(selectedGame))))return;
  int ticket=seq;
  matching=true;
  Inputs inputs=new Inputs();
  Map<Feeds.Match,Feeds.Match> copies=new LinkedHashMap<>();
  Iterator<Feeds.Match> it=dirty.iterator();
  while(it.hasNext()&&copies.size()<16){
   Feeds.Match m=it.next();if(!browsing&&m!=selectedGame)continue;it.remove();copies.put(m,m.copy());
  }
  candidatePool.execute(()->{
   Map<Feeds.Match,LinkedHashMap<String,String>> results=new IdentityHashMap<>();
   for(Map.Entry<Feeds.Match,Feeds.Match> entry:copies.entrySet()){
    if(ticket!=seq)return;
    try{results.put(entry.getKey(),inputs.build(entry.getValue()));}
    catch(RuntimeException invalid){android.util.Log.w("Lydia","Yayın listesi işlenemedi");}
   }
   timer.post(()->{
    if(ticket!=seq||isDestroyed())return;
    matching=false;
    results.forEach((game,links)->{
     if(cachedStreams.containsKey(game)){
      retainVerified(game,links,SystemClock.elapsedRealtime(),System.currentTimeMillis());
      cachedStreams.put(game,links);
      for(String url:links.values())monitor.mark(url,"matched_candidate");
     }
    });
    updateCandidates();debounce();
   });
  });
 }
 // Collections in the snapshot are either copied or replaced as a whole.
 static final class MatchCandidates extends LinkedHashMap<String,String>{
  final Set<String> specific=new HashSet<>();
 }
 // Transport checks establish video quality, never the identity of a match.
 boolean stationGuess(Feeds.Match m,String url){
  String route=playbackLink(m,url);
  if(m.web.containsValue(route))return false;
  long age=System.currentTimeMillis()-shared.stamp;
  boolean reported=age>=-120000&&age<=1500000&&shared.rows.getOrDefault(m,Collections.emptyMap()).containsValue(url);
  if(reported&&(shared.evidence(route,url)==3||!shared.stationOnly.contains(url)))return false;
  Map<String,String> row=cachedStreams.get(m);
  if(row instanceof MatchCandidates&&row.containsValue(url))return !((MatchCandidates)row).specific.contains(url);
  return reported||m.stationOnly.contains(url);
 }
 final class Inputs {
  final LiveGate.Shared snapshot=Main.this.shared;
  final List<String[]> personal=new ArrayList<>(Main.this.personal);
  final List<Catalog.Source> candidatesTR=new ArrayList<>(Main.this.candidatesTR);
  final Set<String> domestic=new HashSet<>(Main.this.domestic);
  final Map<String,List<String[]>> byChannel=new HashMap<>(Main.this.byChannel);
  final Map<String,Map<String,List<FixtureFeeds.Item>>> fixtureLists=new LinkedHashMap<>(Main.this.fixtureLists);
  final Map<String,String> resolved=new HashMap<>(Main.this.resolved);
  final Directory directory=Main.this.directory;
  final JSONObject sportsCatalog=Main.this.sportsCatalog;
  LinkedHashMap<String,String> build(Feeds.Match m){
  MatchCandidates opts=new MatchCandidates();
   long checkTime=System.currentTimeMillis();
   for(String[] row:personal)if((row.length>2&&m.airIds.getOrDefault(row[2],0L)>checkTime)
      ||Directory.matches(m,row[0])&&Directory.VERSUS.matcher(row[0]).find()||m.inTitle(Feeds.norm(row[0])))opts.specific.add(row[1]);
   for(String url:m.checked.values())if(!m.stationOnly.contains(url))opts.specific.add(url);
   int slot=0;
   long now=System.currentTimeMillis();
   for(String[] row:personal)if(Feeds.listed(m,row,now)&&!opts.containsValue(row[1]))opts.put("▶ Listem "+(++slot)+" · "+row[0],row[1]);
   Map<String,String> hd=Feeds.sportOptions(m,sportsCatalog);
   opts.putAll(hd);
   // Require guide evidence for TR1. Never infer the broadcast from a club or league alone.
   if(Feeds.listed(m,"beIN Sports 1 TR")&&m.stations.keySet().stream().anyMatch(station->{
    StationId id=StationId.parse(station);
    return id!=null&&id.key.equals("beinsports1")&&id.region.equals("tr");
   })){
    int index=0;
    for(Catalog.Source source:candidatesTR)for(String url:source.urls)
     if(!opts.containsValue(url))opts.put("▶ "+source.height+"p · TR · "+Catalog.TR1+" · Ek "+(++index),url);
   }
   opts.putAll(m.checked);
   Map<String,String> events=new LinkedHashMap<>();
   FixtureFeeds.append(m,fixtureLists.values(),events,now,now-snapshot.stamp<=600000?snapshot.fixtureHints:Collections.emptyMap());
   opts.specific.addAll(events.values());
   events.forEach((label,url)->{
    if(opts.containsValue(url))return;
    while(opts.containsKey(label))label+=" +";
    opts.put(label,url);
   });
   for(Map.Entry<String,String> item:m.ranked().entrySet()){
    String link=item.getValue();
    if(!Feeds.supported(link)||opts.containsValue(link))continue;
    if(!resolved.containsKey(link))continue;
    String media=resolved.get(link);
    if(media.isEmpty())continue;
    String title=item.getKey().replace("LiveTV · ","").replace(" ↗","");
    int hint=m.videoHeights.getOrDefault(link,0);
    String key="▶ "+(hint>0?hint+"p · ":"")+title;
    for(int n=2;opts.containsKey(key);n++)key="▶ "+title+" · "+n;
    opts.put(key,media);
   }
   for(String channel:m.stations.keySet()){
    String k=Feeds.stationKey(channel.split(" · ")[0]);
    int j=0;
    for(String[] src:byChannel.getOrDefault(k,Collections.emptyList()))if(StationId.compatible(src[0],channel)&&(!domestic.contains(src[1])||Feeds.localStation(channel))&&!opts.containsValue(src[1]))opts.put("▶ "+src[0]+" · "+(++j),src[1]);
   }
   int n=0;
   opts.specific.addAll(directory.programme(m).keySet());
   for(Directory.Entry e:directory.find(m).values())if(!opts.containsValue(e.url))opts.put("▶ "+(e.height>0?e.height+"p · ":"")+e.label+(e.iso.isEmpty()?"":" · "+e.iso.toUpperCase(Locale.ROOT))+" · "+(++n),e.url);

   opts.values().removeIf(url->NetworkPolicy.expired(url,now));
   LinkedHashMap<String,String> ordered=Scout.order(opts,domestic,false);
   opts.clear();opts.putAll(ordered);return opts;
  }
 }
 final Set<String> failedSources=new HashSet<>();
 final ArrayDeque<String[]> matchQueue=new ArrayDeque<>();
 Feeds.Match selectedGame;
 boolean automatic;
 final Set<String> triedUpgrades=new HashSet<>();
 // Store the stable player link in the fallback queue. Temporary HLS URLs may
 // expire between the first check and the user's tap.
 String playbackLink(Feeds.Match game,String media){
  for(String link:game.web.values())if(media.equals(resolved.get(link)))return link;
  return media;
 }
 // During playback refresh the shared report and sample the selected match only.
 long firstPicture;
 boolean followingMatch(){
  return foreground&&sports&&!stopped&&ready&&!paused&&selectedGame!=null&&
    automatic&&preferHd()&&fixtures.contains(selectedGame)&&!isDestroyed();
 }
 boolean watchScan(){
  return foreground&&sports&&!stopped&&selectedGame!=null&&fixtures.contains(selectedGame)
     &&(recovering||ready&&!paused&&engine.isPlaying());
 }
 void recordQuality(){
  if(selectedGame==null||!ready||paused||stopped||!engine.isPlaying())return;
  androidx.media3.common.Format f=engine.getVideoFormat();
  int fps=f==null?0:Math.max(0,Math.round(f.frameRate)),rate=f==null?0:Math.max(0,f.bitrate/1000);
  if(fps>0)frameRates.put(preparedStream,fps);
  if(rate>0)bitrates.put(preparedStream,rate);
  monitor.sample(playing,engine.getVideoSize().height,fps,rate,engine.getCurrentLiveOffset());
 }
 void scheduleHdCheck(){
  timer.removeCallbacks(hdTick);
  if(selectedGame==null||stopped||!ready||paused||!foreground)return;
  firstPicture=SystemClock.elapsedRealtime();
  timer.postDelayed(hdTick,10000);
 }
 void retryMatchChecks(Feeds.Match game){
  long now=SystemClock.elapsedRealtime();
  for(String media:candidates(game).values()){
   if(media.equals(preparedStream)||media.equals(playing)||gate.sampling.contains(media)||gate.unavailable.contains(media))continue;
   if(!gate.passed.containsKey(media)||heights.getOrDefault(media,0)<4320&&
      now-verifiedAt.getOrDefault(media,0L)>=LiveGate.RECHECK_MS){
    gate.sampled.remove(media);gate.attempted.remove(media);
   }
  }
  for(String link:game.web.values()){
   String media=resolved.get(link);
   if(media==null||link.equals(playing)||media.equals(preparedStream)||resolving.contains(link))continue;
   if(media.isEmpty()||NetworkPolicy.expired(media,System.currentTimeMillis())||
     heights.getOrDefault(media,0)<4320&&now-verifiedAt.getOrDefault(media,0L)>=LiveGate.RECHECK_MS)
    resolved.remove(link);
  }
 }
 final Runnable hdTick=new Runnable(){
  public void run(){
   if(selectedGame==null||stopped||!ready||paused||!foreground)return;
   recordQuality();
   if(!sports||!fixtures.contains(selectedGame)){timer.postDelayed(this,30000);return;}
   fetchFixtureLists(seq);
   refreshPersonalIfNeeded();
   invalidateMatch(selectedGame);
   loadReport(seq);considerUpgrade();
   if(stopped||!ready||paused)return;
   timer.postDelayed(this,30000);
   if(watchScan()){
    retryMatchChecks(selectedGame);
    if(!selectedGame.event.isEmpty()){
     requestedEvents.remove(selectedGame.eventId);eventResults.remove(selectedGame.eventId);
     requestEvents(Collections.singletonList(selectedGame),seq);
    }
    invalidateMatch(selectedGame);pump();
   }
  }
 };
 String[] betterSource(Feeds.Match current,int height){
  for(Map.Entry<String,String> e:watchOptions(current).entrySet()){
   String next=playbackLink(current,e.getValue());
   int h=Scout.height(e.getKey());
   if(!LiveGate.fullHd(h))continue;
   if(shared.evidence(playing,preparedStream)==3&&shared.evidence(next,e.getValue())!=3)continue;
   if(unstable.getOrDefault(next,0L)>SystemClock.elapsedRealtime()||next.equals(playing)||e.getValue().equals(preparedStream)||failedSources.contains(next)
       ||triedUpgrades.contains(next)||!LiveScan.upgrade(1,height,h))continue;
   return new String[]{e.getKey(),next};
  }
  return null;
 }
 int checkingUpgrade=-1;
 String rollbackSource;
 // Do not stop a working stream merely because another host advertised UHD.
 // Two separate segment reads must agree, and callbacks belong to one playId.
 static int sampleDecision(int required,int measured,byte[] previous,byte[] current,int retries){
  if(!LiveGate.fullHd(required)||measured<required||current==null)return -1;
  if(previous==null)return 0;
  if(!Arrays.equals(previous,current))return 1;
  return retries>0?0:-1;
 }
 void checkUpgrade(String[] choice,int owner,String stream,int first,byte[] prior,int retries){
  int required=Scout.height(choice[0]);
  String url=choice[1],route=selectedGame.routes.getOrDefault(url,"");
  String alternate=selectedGame.alternatePages.getOrDefault(url,"");
  samplePool.execute(()->{
   String media=stream;
   int measured=0;byte[] fingerprint=null;
   try{
    if(media.isEmpty()){
     if(Feeds.supported(url)){
      if(!alternate.isEmpty())try{media=Feeds.resolve(url,alternate,true);}catch(Exception ignored){}
      if(media.isEmpty())try{media=Feeds.resolve(url,route,true);}catch(Exception ignored){}
      if(media.isEmpty()&&Feeds.playerPage(route))media=Feeds.resolve(url,"",true);
     }else media=url;
    }
    Feeds.Sample s=Feeds.liveSample(media,VideoHeight::read);
    if(s!=null){
     measured=VideoHeight.read(s.data);
     fingerprint=java.security.MessageDigest.getInstance("SHA-256").digest(s.data);
    }
   }catch(Exception ignored){}
   final byte[] digest=fingerprint;
   final String checked=media;
   final int size=measured;
   timer.post(()->{
    if(checkingUpgrade!=owner)return;
    if(!upgradeCurrent(owner,url,required)){checkingUpgrade=-1;return;}
    int decision=sampleDecision(required,size,prior,digest,retries);
    if(decision<0){
     monitor.mark(url,size>=required?"upgrade_unchanged":size>0?"upgrade_lower_"+size:"upgrade_unverified");
     unstable.put(url,SystemClock.elapsedRealtime()+60000);
     checkingUpgrade=-1;
     // A bad UHD link must not delay the next candidate until the next 30s tick.
     timer.postDelayed(()->{if(owner==playId)considerUpgrade();},500);
     return;
    }
    if(decision==0){
     timer.postDelayed(()->{
      if(checkingUpgrade!=owner)return;
      if(upgradeCurrent(owner,url,required))checkUpgrade(choice,owner,checked,size,digest,prior==null?retries:retries-1);
      else checkingUpgrade=-1;
     },prior==null?4500:6500);
     return;
    }
    checkingUpgrade=-1;
    if(!gate.allowed(selectedGame,checked)||NetworkPolicy.expired(checked,System.currentTimeMillis()))return;
    if(Feeds.supported(url))resolved.put(url,checked);
    verifiedAt.put(checked,SystemClock.elapsedRealtime());heights.put(checked,Math.min(first,size));
    gate.finish(checked,checked,true,true);
    monitor.mark(url,"upgrade_verified");
    switchUpgrade(choice);
   });
  });
 }
 boolean upgradeCurrent(int owner,String url,int required){
  if(owner!=playId||!followingMatch()||!engine.isPlaying())return false;
  int height=engine.getVideoSize().height;
  String[] best=betterSource(selectedGame,height);
  return best!=null&&url.equals(best[1])&&required==Scout.height(best[0]);
 }
 void considerUpgrade(){
  if(!followingMatch()||checkingUpgrade==playId||SystemClock.elapsedRealtime()-firstPicture<9500||!engine.isPlaying())return;
  int height=engine.getVideoSize().height;
  if(height<1)return;
  String[] choice=betterSource(selectedGame,height);
  if(choice==null)return;
  checkingUpgrade=playId;
  checkUpgrade(choice,playId,"",0,null,1);
 }
 void switchUpgrade(String[] choice){
  rollbackSource=playing;
  triedUpgrades.add(choice[1]);
  matchQueue.removeIf(row->row[1].equals(choice[1])||row[1].equals(playing));
  matchQueue.addFirst(new String[]{label,playing});
  Toast.makeText(this,Scout.height(choice[0])+"p yayın deneniyor",Toast.LENGTH_SHORT).show();
  playSource(choice[0],choice[1]);
 }
 void playMatch(Feeds.Match game,String name,Map<String,String> options){

  automatic=true;recoveryUsed=false;rollbackSource=null;tvPlaying=false;fixedPlaying=false;selectedGame=game;failedSources.clear();triedUpgrades.clear();matchQueue.clear();
  String first=playbackLink(game,options.get(name));
  Set<String> seen=new HashSet<>();seen.add(first);
  for(Map.Entry<String,String> e:options.entrySet()){
   if(!e.getKey().startsWith("▶")||e.getKey().startsWith("▶ Lig adayı")||!LiveGate.fullHd(Scout.height(e.getKey())))continue;
   String route=playbackLink(game,e.getValue());
   if(seen.add(route))matchQueue.add(new String[]{e.getKey(),route});
  }
  playSource(name,first);
 }
 boolean recovering,recoveryUsed;
 void rejectMedia(String route,String media){
  for(String key:new String[]{route,media}){
   if(key==null||key.isEmpty())continue;
   gate.unavailable.add(key);gate.passed.remove(key);verifiedAt.remove(key);
   monitor.mark(key,"access_unavailable");
  }
 }
 boolean canSwitch(String route,String title){
  String media=resolved.getOrDefault(route,route);
  long now=System.currentTimeMillis();
  return !stationGuess(selectedGame,route)&&LiveGate.fullHd(Scout.height(title))&&!failedSources.contains(route)&&!failedSources.contains(media)
   &&!gate.unavailable.contains(route)&&!gate.unavailable.contains(media)&&gate.allowed(selectedGame,route)
   &&gate.allowed(selectedGame,media)&&!NetworkPolicy.expired(route,now)&&!NetworkPolicy.expired(media,now)
   &&!matchLinks.failed(selectedGame,route,media);
 }
 void awaitAlternative(int owner,long deadline){
  if(owner!=playId||stopped||!recovering||isDestroyed())return;
  if(foreground&&sports&&fixtures.contains(selectedGame)&&selectedGame.live(System.currentTimeMillis())){
   for(Map.Entry<String,String> e:watchOptions(selectedGame).entrySet()){
    String route=playbackLink(selectedGame,e.getValue());
    if(canSwitch(route,e.getKey())){
     recovering=false;playSource(e.getKey(),route);return;
    }
   }
   if(SystemClock.elapsedRealtime()<deadline){
    timer.postDelayed(()->awaitAlternative(owner,deadline),500);return;
   }
  }
  recovering=false;halt();info.setText("1080p ve üzeri alternatif bulunamadı");
 }
 void nextMatchSource(){
  if(stopped||waitingForNetwork||recovering)return;
  if(managedLive()&&disconnected()){
   waitingForNetwork=true;int token=++playId;waitGeneration++;
   again.setText("Bağlantı bekleniyor…");again.setVisibility(View.VISIBLE);
   timer.postDelayed(()->reconnect(token),1500);return;
  }
  if(fixedPlaying){
   rememberTR(playing,false,0,false);
   if(!health.visible(playing,System.currentTimeMillis())){
    rebuildFixed();refresh();
   }
  }
  if(selectedGame!=null){

   monitor.mark(playing,ready?"interrupted":"no_frame");
   if(!reused||ready)monitor.observe(playing,-24);
  }
  if(reused&&!ready){verifiedAt.remove(preparedStream);resolved.remove(playing);start();return;}
  if(managedLive()){
   long now=SystemClock.elapsedRealtime();
   unstable.values().removeIf(expiry->expiry<=now);
   unstable.put(playing,now+120000);
   if(selectedGame!=null&&!preparedStream.isEmpty())unstable.put(preparedStream,now+120000);
  }
  if(selectedGame!=null){
   matchLinks.rejected(selectedGame,playing,preparedStream);
   String failed=resolved.remove(playing);
   if(failed==null)failed=playing;
   gate.passed.remove(failed);verifiedAt.remove(failed);invalidateAll();
   debounce();
  }
  if(selectedGame!=null){
   // Include better sources discovered after play began, without retry loops.
   LinkedHashMap<String,String> options=watchOptions(selectedGame);
   ArrayDeque<String[]> next=new ArrayDeque<>();
   Set<String> seen=new HashSet<>(failedSources);
   failedSources.add(playing);seen.add(playing);
   if(!preparedStream.isEmpty()){failedSources.add(preparedStream);seen.add(preparedStream);}
   for(Map.Entry<String,String> e:options.entrySet()){
    String u=playbackLink(selectedGame,e.getValue());
    if(seen.add(u))next.add(new String[]{e.getKey(),u});
   }
   for(String[] row:matchQueue){
    String media=resolved.getOrDefault(row[1],row[1]);
    if(gate.passed.containsKey(media)&&recentMeasurement(media)&&seen.add(row[1]))
     next.add(new String[]{"▶ "+heights.get(media)+"p",row[1]});
   }
   // A queued route must still be valid. A replaced playlist can reuse the same title.
   next.removeIf(row->!canSwitch(row[1],row[0]));
   List<String[]> sorted=new ArrayList<>(next);
   sorted.sort((a,b)->Integer.compare(Scout.height(b[0]),Scout.height(a[0])));
   next.clear();next.addAll(sorted);
   if(rollbackSource!=null){
    for(String[] row:matchQueue)if(rollbackSource.equals(row[1])&&canSwitch(row[1],row[0])){
     next.removeIf(item->item[1].equals(rollbackSource));next.addFirst(row);break;
    }
    rollbackSource=null;
   }
   matchQueue.clear();matchQueue.addAll(next);
  }
  if(!matchQueue.isEmpty()){
   long now=SystemClock.elapsedRealtime();
   int count=matchQueue.size();
   while(count-->0&&unstable.getOrDefault(matchQueue.peekFirst()[1],0L)>now)matchQueue.addLast(matchQueue.removeFirst());
   String[] next=matchQueue.removeFirst();
   Toast.makeText(this,"Diğer yayın deneniyor · "+next[0],0).show();
   playSource(next[0],next[1]);return;
  }
  if(selectedGame!=null&&foreground&&sports&&!recoveryUsed&&fixtures.contains(selectedGame)&&selectedGame.live(System.currentTimeMillis())){
   recoveryUsed=recovering=true;
   int owner=++playId;
   waitGeneration++;timer.removeCallbacks(hdTick);ready=false;
   again.setText("Yeni yayın aranıyor…");again.setVisibility(View.VISIBLE);
   refreshPersonalIfNeeded();fetchFixtureLists(seq);loadReport(seq);
   invalidateMatch(selectedGame);pump();
   awaitAlternative(owner,SystemClock.elapsedRealtime()+15000);
   return;
  }
  String cause=lastIssue.isEmpty()?"Yayın yanıt vermedi":lastIssue;
  halt();again.setText("Tekrar dene");
  info.setText(cause);
  Toast.makeText(this,cause,Toast.LENGTH_LONG).show();

 }
 void playSource(String name,String url){
  if(fixedPlaying){
   activeChannel=null;
   for(int i=0;i<fixedGroups.size();i++)if(fixedGroups.get(i).urls.contains(url)){
    activeChannel="fixed:"+fixedGroups.get(i).key;name=fixedGroups.get(i).title();
   }
  }
  if(selectedGame!=null){
   if(!LiveGate.fullHd(Scout.height(name))){lastIssue="1080p altında";nextMatchSource();return;}
   activeChannel=null;
  }
  label=name;playing=url;start();
 }
 void enrich(List<Feeds.Match> rows,int ticket,boolean complete,List<Feeds.Match> copies){
  Map<Feeds.Match,Feeds.Match> originals=new IdentityHashMap<>();
  for(int i=0;i<copies.size();i++)originals.put(copies.get(i),rows.get(i));
  Map<String,List<Feeds.Match>> groups=new LinkedHashMap<>();
  for(Feeds.Match m:copies)groups.computeIfAbsent(m.url.isEmpty()?m.path:"",k->new ArrayList<>()).add(m);
  List<java.util.concurrent.Future<?>> pending=new ArrayList<>();
  for(Map.Entry<String,List<Feeds.Match>> group:groups.entrySet()){
   if(ticket!=seq||pool.isShutdown())return;
   java.util.concurrent.Future<String> page=group.getKey().isEmpty()?null:read(Feeds.TV+group.getKey());
   for(Feeds.Match item:group.getValue()){
    if(item.url.isEmpty()&&page==null)continue;
    try{pending.add(pool.submit(()->{
     if(ticket!=seq)return;
     try{
      Feeds.Match copy=new Feeds.Match();copy.home=item.home;copy.away=item.away;copy.url=item.url;copy.start=item.start;
      copy.left.addAll(item.left);copy.right.addAll(item.right);
      if(page!=null)Feeds.guide(copy,result(page));
      if(copy.url.isEmpty())return;
      try{Feeds.extra(copy,Feeds.get(copy.url));}catch(Exception ignored){}
      runOnUiThread(()->{
       if(ticket!=seq||isDestroyed())return;
       Feeds.Match target=originals.get(item);
       target.left.addAll(copy.left);target.right.addAll(copy.right);target.url=copy.url;
       target.checked.putAll(copy.checked);target.stations.putAll(copy.stations);invalidateMatch(target);syncGuide(target);debounce();
      });
     }catch(Exception ignored){}
    }));}catch(java.util.concurrent.RejectedExecutionException closed){return;}
   }
  }
  for(java.util.concurrent.Future<?> f:pending)try{f.get(15,java.util.concurrent.TimeUnit.SECONDS);}catch(Exception ignored){}
  if(complete)runOnUiThread(()->{if(ticket==seq&&!isDestroyed()){refresh();}});
 }
 final Runnable repaint=()->{queued=false;refresh();};
 boolean queued;
 void debounce(){if(!queued){queued=true;timer.postDelayed(repaint,90);}}
 List<String[]> personal=new ArrayList<>();
 final java.util.concurrent.ExecutorService pool=java.util.concurrent.Executors.newFixedThreadPool(6);
 String result(java.util.concurrent.Future<String> f){
  // The fetch itself has connect/read timeouts. Waiting in the worker
  // queue must not consume the time available to read a later guide.
  try{return f.get();}
  catch(InterruptedException stop){Thread.currentThread().interrupt();return "";}
  catch(java.util.concurrent.ExecutionException|java.util.concurrent.CancellationException failed){return "";}
 }
 java.util.concurrent.Future<String> read(String u){
  int owner=seq;
  try{return pool.submit(()->owner==seq?Feeds.get(u):"");}catch(java.util.concurrent.RejectedExecutionException ex){return java.util.concurrent.CompletableFuture.completedFuture("");}
 }
 final MatchLinks matchLinks=new MatchLinks(this);
 String scoreDetails(){
  ScoreBoard current=board;
  StringBuilder text=new StringBuilder();
  if(current==null||current.completedAt==0)text.append("Kaynaklar kontrol ediliyor…");
  else text.append("Son kontrol · ").append(new java.text.SimpleDateFormat("HH:mm:ss",Locale.ROOT).format(new Date(current.completedAt)));
  if(current!=null&&current.success)text.append("\n").append(current.rows.size()).append(" farklı canlı maç");
  else if(current!=null&&!fixtures.isEmpty())text.append("\nÖnceki sonuçlar gösteriliyor");
  for(int i=0;i<ScoreBoard.NAMES.length;i++){
   String detail=current==null?null:current.details[i];
   text.append("\n\n").append(ScoreBoard.NAMES[i]).append(" · ").append(detail==null?"Bekleniyor…":detail);
  }
  return text.toString();
 }
 AlertDialog diagnostics;
 void showDiagnostics(){
  diagnostics=dialog().setTitle("Canlı maç kaynakları").setMessage(scoreDetails()).setPositiveButton("Kapat",null).create();
  diagnostics.setOnDismissListener(d->diagnostics=null);
  diagnostics.show();
 }
 void chooseList(){
  String[] entries={"M3U ekle","M3U listesini değiştir veya kanal JSON’u yükle","Kişisel listeyi kaldır"};
  int notificationIndex=mini.supported?4:3;
  int filterIndex=notificationIndex+1;
  int fpsIndex=filterIndex+1;
  int diagnosticsIndex=fpsIndex+(frameSync==null?0:1);
  entries=Arrays.copyOf(entries,diagnosticsIndex+1);
  entries[diagnosticsIndex]="Tanılama · Canlı maç kaynakları";
  if(frameSync!=null)entries[fpsIndex]="Otomatik FPS uyumu · "+(matchFps()?"Açık":"Kapalı");
  entries[filterIndex]=tv?"Canlı Maçlar · "+(autoTvMatches()?"Otomatik":onlyStreams()?"Yayını olanlar":"Tümü")
    :"Sadece yayını olan maçları göster · "+(onlyStreams()?"Açık":"Kapalı");
  entries[notificationIndex]="Arka plan ve bildirim ayarları";
  if(mini.supported){
   entries[3]="Otomatik küçük pencere · "+(mini.enabled()?"Açık":"Kapalı");
  }
  dialog().setTitle("Ayarlar")
   .setItems(entries,(d,i)->{
    if(i==diagnosticsIndex){showDiagnostics();return;}
    if(i==fpsIndex){toggleFps();return;}
    if(i==filterIndex&&tv){chooseTvMatches();return;}
    if(i==filterIndex){prefs.edit().putBoolean("onlyStreams",!onlyStreams()).apply();refresh();return;}
    if(i==notificationIndex){
     if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED&&!prefs.getBoolean("askedNotify",false)){
      prefs.edit().putBoolean("askedNotify",true).apply();
      requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},75);
     }else try{
      startActivity(new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
       .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,getPackageName()));
     }catch(ActivityNotFoundException missing){Toast.makeText(this,"Bildirim ayarları açılamadı",1).show();}
     return;
    }
    if(i==3){prefs.edit().putBoolean("autoPip",!mini.enabled()).apply();mini.refresh();return;}
    if(i==2){PersonalRefresh.remember(getContentResolver(),prefs,null,false);matchLinks.clear();personal.clear();StreamOptions.install(personal);rebuildFixed();invalidateAll();deleteFile("local.m3u");refresh();return;}
    Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
    try{startActivityForResult(pick,73+i);}catch(Exception ignored){Toast.makeText(this,"Dosya yöneticisi açılamadı",0).show();}
   }).setNegativeButton("Vazgeç",null).show();
 }
 boolean readingPersonal;
 long checkPersonalAfter;
 void refreshPersonalIfNeeded(){
  long now=System.currentTimeMillis(),elapsed=SystemClock.elapsedRealtime();
  if(personal.isEmpty()||readingPersonal||elapsed<checkPersonalAfter||isDestroyed())return;
  if(personal.stream().noneMatch(row->NetworkPolicy.expiring(row[1],now,PersonalRefresh.LEAD)))return;
  Set<String> docs=new HashSet<>(prefs.getStringSet(PersonalRefresh.KEY,Collections.emptySet()));
  if(docs.isEmpty())return;
  List<String[]> original=personal,copy=new ArrayList<>(original);
  readingPersonal=true;checkPersonalAfter=elapsed+20000;
  pool.execute(()->{
   List<String[]> fresh=PersonalRefresh.renewed(copy,PersonalRefresh.read(getContentResolver(),docs),System.currentTimeMillis());
   timer.post(()->{
    readingPersonal=false;
    if(isDestroyed()||personal!=original||!personal.equals(copy)||fresh.equals(copy))return;
    personal=fresh;StreamOptions.install(fresh);rebuildFixed();invalidateAll();debounce();
   });
  });
 }
 void loadPersonal(Uri uri,boolean append){
  List<String[]> prior=append?new ArrayList<>(personal):Collections.emptyList();
  new Thread(()->{
   try(InputStream in=uri==null?openFileInput("local.m3u"):getContentResolver().openInputStream(uri)){
    ByteArrayOutputStream b=new ByteArrayOutputStream();byte[] buf=new byte[8192];int n;
    while((n=in.read(buf))!=-1){if(b.size()+n>5000000)throw new IOException();b.write(buf,0,n);}
    String raw=b.toString("UTF-8");
    if(uri!=null&&!append&&raw.trim().startsWith("[")){
     Catalog imported=new Catalog(raw);
     try(FileOutputStream out=openFileOutput("channels.json",MODE_PRIVATE)){out.write(b.toByteArray());}
     applyCatalog(imported,"Yerel JSON");return;
    }
    List<String[]> incoming=Feeds.playlist(raw);
    if(incoming.isEmpty())throw new IOException();
    List<String[]> entries=Feeds.mergeLists(prior,incoming);
    if(uri!=null){
     android.util.AtomicFile file=new android.util.AtomicFile(getFileStreamPath("local.m3u"));
     FileOutputStream output=file.startWrite();
     try{
      int total=0;
      for(String[] row:entries){
       byte[] bytes=("#EXTINF:-1 tvg-id=\""+row[2]+"\","+row[0]+"\n"+(row.length>3&&!row[3].isEmpty()?"#EXTHTTP:"+row[3]+"\n":"")+row[1]+"\n").getBytes("UTF-8");
       if((total+=bytes.length)>5000000)throw new IOException();
       output.write(bytes);
      }
      file.finishWrite(output);
     }catch(Exception error){file.failWrite(output);throw error;}
    }
    runOnUiThread(()->{if(isDestroyed())return;
     if(uri!=null)PersonalRefresh.remember(getContentResolver(),prefs,uri,append);
     personal=entries;StreamOptions.install(personal);rebuildFixed();invalidateAll();refresh();if(uri!=null)Toast.makeText(this,entries.size()+" kayıtlı yayın",0).show();});
   }catch(Exception e){if(uri!=null)runOnUiThread(()->Toast.makeText(this,"Geçerli HLS, DASH veya JSON listesi bulunamadı · En çok 5 MB",1).show());}
  }).start();
 }
 protected void onActivityResult(int code,int status,Intent data){
  super.onActivityResult(code,status,data);
  if((code==73||code==74)&&status==RESULT_OK&&data!=null&&data.getData()!=null&&"content".equals(data.getData().getScheme()))loadPersonal(data.getData(),code==73);
 }
 protected void onDestroy(){MatchScanService.end(this);backgroundScan=false;reportPool.shutdownNow();matchLinks.release();if(sourceDialog!=null)sourceDialog.dismiss();if(frameSync!=null)frameSync.close();if(cast!=null)cast.close();cancelTR();seq++;resetProbe();stopScores();scorePool.shutdownNow();scoreSources.shutdownNow();linksPool.shutdownNow();candidatePool.shutdownNow();samplePool.shutdownNow();discovery.shutdownNow();catalogPool.shutdownNow();feedReaders.shutdownNow();scanWorker.shutdownNow();indexRefresh.shutdownNow();indexes.shutdownNow();lookup.shutdownNow();eventPool.shutdownNow();playId++;timer.removeCallbacksAndMessages(null);stopped=true;engine.removeListener(playbackListener);engine.clearVideoSurfaceView(video);PlaybackService.detach();pool.shutdownNow();resolver.shutdownNow();super.onDestroy();}
 volatile long configAt;
 void supplement(List<Feeds.Match> rows,List<Feeds.Match> copies,int ticket,Scout registry){
  if(registry==null||rows.isEmpty())return;

  Map<String,java.util.concurrent.Future<String>> chunks=new LinkedHashMap<>();
  for(String url:registry.guides.keySet())chunks.put(url,read(url));

  for(String url:chunks.keySet()){
   if(ticket!=seq)return;
   String html=result(chunks.get(url));if(html.isEmpty())continue;
   try{
    if(Scout.guide(copies,registry.guides.get(url),html)==0)continue;
    // Copy on the worker before processing the next guide.
    List<Map<String,String>> stations=new ArrayList<>();
    for(Feeds.Match copy:copies)stations.add(new LinkedHashMap<>(copy.stations));
    timer.post(()->{
     if(ticket!=seq||isDestroyed()||!sports)return;
     for(int i=0;i<Math.min(rows.size(),stations.size());i++){
      Feeds.Match item=rows.get(i);
      item.stations.putAll(stations.get(i));invalidateMatch(item);syncGuide(item);
     }
     debounce();
    });
   }catch(Exception ignored){}
  }
  // A guide can contribute a spelling without adding a station. Apply those
  // spellings together and rematch even when the channel map has not changed.
  timer.post(()->{
   if(ticket!=seq||isDestroyed()||!sports||rows.size()!=copies.size())return;
   boolean changed=false;
   for(int i=0;i<rows.size();i++){
    Feeds.Match item=rows.get(i),copy=copies.get(i);
    if(item.left.addAll(copy.left)|item.right.addAll(copy.right)){
     invalidateMatch(item);syncGuide(item);changed=true;
    }
   }
   if(changed){connectStreams();debounce();}
  });
 }
 // Resolve the live-event index immediately while the regional guides load.
 final java.util.concurrent.ExecutorService eventPool=java.util.concurrent.Executors.newFixedThreadPool(5);
 final Set<String> requestedEvents=new HashSet<>();
 final Map<String,Feeds.Match> eventResults=new HashMap<>();

 void mergeEvent(Feeds.Match item,Feeds.Match result){
  // Partial event responses must not evict a locally measured working stream.
  for(String link:item.web.values()){
   String media=resolved.get(link);
   if(media!=null&&gate.passed.containsKey(media))item.videoHeights.merge(link,heights.getOrDefault(media,0),Math::max);
  }
  Set<String> pending=new HashSet<>();
  for(String link:item.web.values()){
   String media=resolved.get(link);
   if(resolving.contains(link)||media!=null&&!media.isEmpty()&&
      (gate.sampling.contains(media)||probe!=null&&media.equals(probe.link)||
       !gate.attempted.contains(media)&&!gate.unavailable.contains(media)&&!NetworkPolicy.expired(media,System.currentTimeMillis()))){
    pending.add(link);
    if(!result.web.containsValue(link))monitor.mark(link,"retained_in_flight");
   }
  }
  LiveScan.reconcile(item,result,pending);
  for(String link:result.checked.values())if(!item.checked.containsValue(link))
   item.checked.put("▶ Etkinlik · "+(item.checked.size()+1),link);
  for(String route:result.web.values())if(!item.web.containsValue(route))
   monitor.mark(route,Feeds.supported(route)?"discovered":"unsupported_format");
  Competitions.append(item.web,result.web);
  Feeds.correct(item,sportsCatalog);
  invalidateMatch(item);
 }
 void requestEvents(List<Feeds.Match> items,int ticket){
  for(Feeds.Match item:items){
   if(item.event.isEmpty()||!LiveGate.eligible(item,System.currentTimeMillis())||!"Futbol".equals(item.sport))continue;
   Feeds.Match previous=eventResults.get(item.eventId);
   if(previous!=null)mergeEvent(item,previous);
   if(!requestedEvents.add(item.eventId))continue;
   Feeds.Match copy=new Feeds.Match();copy.event=item.event;copy.eventId=item.eventId;copy.multi=item.multi;
   eventPool.execute(()->{
    if(ticket!=seq)return;
    try{
     String html=Feeds.get(copy.event);
     Feeds.eventMedia(copy,html,copy.event);Feeds.players(copy,html);
     if(!copy.web.isEmpty()||!copy.checked.isEmpty()){
      Feeds.Match first=copy.copy();
      timer.post(()->{
       if(ticket!=seq||isDestroyed()||!sports)return;
       for(Feeds.Match current:fixtures)if(first.eventId.equals(current.eventId))mergeEvent(current,first);
       debounce();
      });
     }
     if(ticket==seq)Feeds.renewPlayers(copy,html);
    }catch(Exception ignored){}
    timer.post(()->{
     if(ticket!=seq||isDestroyed()||!sports)return;
     eventResults.put(copy.eventId,copy);
     for(Feeds.Match current:fixtures)if(copy.eventId.equals(current.eventId))mergeEvent(current,copy);
     debounce();
    });
   });
  }
 }
 String[] fastIndex(int ticket,long now){
  String[] pages=new String[LiveScan.INDEXES.length];
  java.util.concurrent.CompletionService<Integer> jobs=new java.util.concurrent.ExecutorCompletionService<>(indexes);
  String[] responses=new String[pages.length];
  try{
   for(int i=0;i<pages.length;i++){
    final int slot=(i+pages.length-1)%pages.length;
    jobs.submit(()->{
     if(ticket==seq)try{
      String url=LiveScan.INDEXES[slot];
      responses[slot]=Feeds.get(url);
      List<Feeds.Match> live=LiveScan.incoming(url,responses[slot],leagues,now);
      timer.post(()->acceptLive(live,ticket));
     }catch(Exception ignored){}
     return slot;
    });
   }
   long deadline=SystemClock.elapsedRealtime()+16500;

   for(int n=0;n<pages.length&&ticket==seq;n++){
    java.util.concurrent.Future<Integer> job=jobs.poll(Math.max(0,deadline-SystemClock.elapsedRealtime()),java.util.concurrent.TimeUnit.MILLISECONDS);
    if(job==null)break;
    int i=job.get();pages[i]=responses[i];

   }
  }catch(InterruptedException stop){Thread.currentThread().interrupt();}
   catch(java.util.concurrent.ExecutionException|java.util.concurrent.RejectedExecutionException closed){}

  return pages;
 }
 String currentCatalog="";
 final java.util.concurrent.ExecutorService reportPool=java.util.concurrent.Executors.newSingleThreadExecutor();
 NetworkPolicy.ReportReader reportReader=url->Feeds.readPage(url,3000,4500);
 boolean reportPending;
 void loadReport(int owner){
  if(reportPending||owner!=seq||isDestroyed()||!scanActive()||!sports)return;
  reportPending=true;
  NetworkPolicy.ReportReader reader=reportReader;
  reportPool.execute(()->{
   if(owner!=seq)return;
   long now=System.currentTimeMillis();
   String raw=NetworkPolicy.report(reader,now);
   long stamp=NetworkPolicy.stamp(raw,now);
   timer.post(()->{
    if(owner!=seq||isDestroyed())return;
    reportPending=false;
    if(!scanActive()||!sports||stamp<=0||stamp<shared.stamp||raw.equals(currentCatalog))return;
    currentCatalog=raw;
    if(!fixtures.isEmpty())connectStreams();
   });
  });
 }
 // Lightweight independent live checks between full guide refreshes.
 int pulseRound;
 final Set<String> polling=new HashSet<>();
 final java.util.concurrent.ExecutorService discovery=java.util.concurrent.Executors.newFixedThreadPool(4);
 // A new fixture can arrive after the full scan has already read its guides.
 void matchGuides(List<Feeds.Match> added,int ticket){
  if(added.isEmpty())return;
  discovery.execute(()->{
   if(ticket!=seq)return;
   try{Feeds.tr(added,Feeds.quick("https://www.sporekrani.com/"));}catch(Exception ignored){}
   if(ticket!=seq)return;
   try{Feeds.detect(added,Feeds.quick(Feeds.TV+"/schedules/"),"");}catch(Exception ignored){}
   timer.post(()->{
    if(ticket!=seq||!sports||!scanActive())return;
    List<Feeds.Match> targets=new ArrayList<>();
    Map<String,Feeds.Match> currentRows=new HashMap<>();
    for(Feeds.Match row:fixtures)currentRows.put(ScoreBoard.key(row),row);
    for(Feeds.Match guide:added){
     Feeds.Match current=currentRows.get(ScoreBoard.key(guide));
     if(current==null)continue;
     current.stations.putAll(guide.stations);
     if(current.url.isEmpty())current.url=guide.url;
     if(!current.url.isEmpty())targets.add(current);
     invalidateMatch(current);
    }
    debounce();
    if(!targets.isEmpty()){
     List<Feeds.Match> copies=new ArrayList<>();
     for(Feeds.Match target:targets)copies.add(target.copy());
     new Thread(()->enrich(targets,ticket,false,copies)).start();
    }
   });
  });
 }
 void acceptLive(List<Feeds.Match> fresh,int ticket){
  if(ticket!=seq||!scanActive()||!sports||isDestroyed()||fresh.isEmpty())return;
  showGames(fresh);
 }
 void pollLive(String url,int ticket){
  if(!polling.add(url))return;
  discovery.execute(()->{
   if(ticket!=seq)return;
   List<Feeds.Match> fresh=new ArrayList<>();
   try{fresh=LiveScan.incoming(url,Feeds.quick(url),leagues,System.currentTimeMillis());}catch(Exception ignored){}
   final List<Feeds.Match> found=fresh;
   timer.post(()->{
    if(ticket!=seq)return;
    polling.remove(url);acceptLive(found,ticket);
   });
  });
 }
 final Runnable pulse=new Runnable(){
  public void run(){
   if(!scanActive()||!sports||isDestroyed())return;
   int ticket=seq;
   timer.postDelayed(this,LiveScan.PULSE_MS);
   int round=pulseRound++;
   if(currentCatalog.isEmpty()?round%2==0:round%6==5)loadReport(ticket);
   if(round%3==2&&!fixtures.isEmpty())fetchFixtureLists(ticket);
   pollLive(Feeds.INDEX,ticket);
   pollLive(round%2==0?Feeds.SPORTS:Feeds.NOW,ticket);
   maintainChecks();
   if(round%2==0){
    scanReport();
    gate.retryFailures(probe==null?"":probe.link);
    if(round%4==0){
     // Let temporary transport failures re-enter the cheap check; never retry a denial here.
     gate.sampled.removeIf(url->!gate.attempted.contains(url)&&!gate.unavailable.contains(url));
     for(Feeds.Match game:fixtures)if(!hasStream(game))invalidateMatch(game);
    }
    for(Feeds.Match game:fixtures){
     if(game.web.isEmpty()&&game.event.isEmpty()||!LiveGate.eligible(game,System.currentTimeMillis()))continue;
     Map<String,String> links=direct(game);
     for(String link:game.web.values()){
      String media=resolved.get(link);
      if(media==null||(!stopped&&link.equals(playing))||resolving.contains(link))continue;
      // Give temporary failures a new player URL, including a low rendition
      // which may have been replaced during a live broadcast.
      if(media.isEmpty()||NetworkPolicy.expired(media,System.currentTimeMillis())||round%4==0&&!gate.passed.containsKey(media)
         &&!gate.sampling.contains(media)&&(probe==null||!media.equals(probe.link))){
       resolved.remove(link);invalidateMatch(game);
       gate.sampled.remove(media);gate.attempted.remove(media);heights.remove(media);
      }
     }
     if(game.event.isEmpty()||!eventResults.containsKey(game.eventId))continue;
     if(!links.isEmpty()&&round%4!=0)continue;
     requestedEvents.remove(game.eventId);eventResults.remove(game.eventId);
     requestEvents(Collections.singletonList(game),ticket);
    }
    refresh();
   }
  }
 };
 final java.util.concurrent.ExecutorService scanWorker=java.util.concurrent.Executors.newSingleThreadExecutor();
 final java.util.concurrent.ExecutorService indexRefresh=java.util.concurrent.Executors.newSingleThreadExecutor();
 boolean indexBusy;
 long started;
 void schedule(){
  if(!scanActive()||!sports||isDestroyed())return;
  if(browsing){
   maintainChecks();
   streamRows.values().removeIf(game->!game.live(System.currentTimeMillis()));
   connectStreams();debounce();
   timer.removeCallbacks(tick);timer.postDelayed(tick,LiveScan.INTERVAL_MS);
   if(SystemClock.elapsedRealtime()-lastDirectory>600000&&SystemClock.elapsedRealtime()-started>600000){
    int ticket=seq;
    discovery.submit(()->{loadDirectory(ticket);timer.post(()->{if(ticket==seq){invalidateAll();debounce();}});});
   }
   if(!indexBusy){
    int owner=seq;indexBusy=true;
    indexRefresh.execute(()->{
     try{if(owner==seq)fastIndex(owner,System.currentTimeMillis());}
     finally{timer.post(()->{if(owner==seq)indexBusy=false;});}
    });
   }
   return;
  }
  browsing=true;indexBusy=true;started=SystemClock.elapsedRealtime();
  int ticket=++seq;
  resetProbe(true);
  loadReport(ticket);
  if(!fixtures.isEmpty())connectStreams();
  fetchFixtureLists(ticket);
  invalidateAll();
  refresh();
  java.util.concurrent.Future<ScoreBoard> scores=scoreTask;

  timer.removeCallbacks(tick);timer.postDelayed(tick,LiveScan.INTERVAL_MS);
  timer.postDelayed(pulse,LiveScan.PULSE_MS);
  java.util.concurrent.Future<String[]> currentPages=indexRefresh.submit(()->{
   try{return fastIndex(ticket,System.currentTimeMillis());}
   finally{timer.post(()->{if(ticket==seq)indexBusy=false;});}
  });
  scanWorker.submit(()->{
   if(ticket!=seq)return;
   long now=System.currentTimeMillis();
   java.util.concurrent.Future<String> rules=read(Feeds.RULES);
   java.util.concurrent.Future<String> tr=read("https://www.sporekrani.com/");
   java.util.concurrent.Future<String> global=read(Feeds.TV+"/schedules/");
   java.util.concurrent.Future<String> utc=read(Scout.dated(now,0)),previous=read(Scout.dated(now,-1));
   if(directory.urls.isEmpty()||SystemClock.elapsedRealtime()-lastDirectory>600000)
    new Thread(()->{loadDirectory(ticket);runOnUiThread(()->{if(ticket==seq){invalidateAll();debounce();}});}).start();
   List<Feeds.Match> rows=new ArrayList<>();
   if(scores!=null)try{
    ScoreBoard current=scores.get(15,java.util.concurrent.TimeUnit.SECONDS);
    for(Feeds.Match m:current.rows)if(Competitions.includes(m))rows.add(m.copy());
   }catch(Exception ignored){}
   String[] livePages;
   try{livePages=currentPages.get(18,java.util.concurrent.TimeUnit.SECONDS);}catch(Exception failure){livePages=new String[LiveScan.INDEXES.length];}
   if(ticket!=seq)return;
   JSONObject updates=new JSONObject();
   try{updates=new JSONObject(result(rules));}catch(Exception ignored){}
   final JSONObject corrections=updates;
   if(corrections.has("sports"))runOnUiThread(()->{
    if(ticket==seq&&!isDestroyed()){sportsCatalog=corrections;for(Feeds.Match m:fixtures)Feeds.correct(m,corrections);invalidateAll();refresh();}
   });

   // Start station and local playlist matching even if regional guides are slow.
   List<Feeds.Match> early=new ArrayList<>();
   for(Feeds.Match item:rows)early.add(item.copy());
   try{LiveScan.merge(early,livePages,now);}catch(RuntimeException malformed){android.util.Log.w("Lydia","Geçersiz maç verisi");}
   if(!early.isEmpty())timer.post(()->{
    if(ticket!=seq||!scanActive()||!sports||isDestroyed())return;
    showGames(early);
   });
   String current=result(global),today=result(utc),yesterday=result(previous);
   try{Feeds.detect(rows,current,"");}catch(Exception ignored){}
   try{Feeds.detect(rows,today,"");}catch(Exception ignored){}
   try{Feeds.detect(rows,yesterday,"");}catch(Exception ignored){}
   try{Feeds.tr(rows,result(tr));}catch(Exception ignored){}
   if(ticket!=seq)return;
   Competitions.filter(rows);
   Map<String,java.util.concurrent.Future<String>> pages=new LinkedHashMap<>();
   for(String path:Scout.competitionPaths(rows,leagues,current,today,yesterday)){
    if(ticket!=seq)return;
    pages.put(path,read(Feeds.TV+path));
   }
   for(String path:pages.keySet()){
    if(ticket!=seq)return;
    try{Feeds.detect(rows,result(pages.get(path)),path);}catch(Exception ignored){}
   }
   try{LiveScan.merge(rows,livePages,now);}catch(RuntimeException malformed){android.util.Log.w("Lydia","Geçersiz maç verisi");}
   for(Feeds.Match item:rows)Feeds.correct(item,corrections);
   final List<Feeds.Match> snapshot=rows;
   List<Feeds.Match> guideCopies=new ArrayList<>();
   for(Feeds.Match game:snapshot)guideCopies.add(game.copy());
   runOnUiThread(()->{
    if(ticket!=seq||!sports||isDestroyed())return;

    showGames(snapshot);
   });
   supplement(snapshot,guideCopies,ticket,scout);
   if(ticket!=seq)return;
   // Guide enrichment does not depend on all catalogues completing.
   enrich(snapshot,ticket,true,guideCopies);
  });
 }
 void showGames(List<Feeds.Match> ms){
  // Keep the actual objects used by asynchronous guide enrichment.
  for(Feeds.Match m:ms){
   String key=ScoreBoard.key(m)+"|"+m.eventId+"|"+m.start;
   Feeds.Match previous=streamRows.put(key,m);
   if(previous!=null&&previous!=m)Competitions.combine(m,previous);
  }
  connectStreams();
 }
 // Only the score worker owns list membership. Programme updates may add
 // candidates to an existing card but cannot create or remove a fixture.
 final Map<String,Feeds.Match> streamRows=new LinkedHashMap<>();
 final Map<Feeds.Match,Feeds.Match> guideTargets=new IdentityHashMap<>();
 final java.util.concurrent.ExecutorService linksPool=java.util.concurrent.Executors.newSingleThreadExecutor();
 volatile int joinVersion,fixtureVersion;
 final Set<Feeds.Match> reverseGuides=new HashSet<>();
 void syncGuide(Feeds.Match item){
  Feeds.Match game=guideTargets.get(item);
  if(game==null)return;
  if(reverseGuides.contains(item)){
   item=item.copy();
   String home=item.home;item.home=item.away;item.away=home;
   Set<String> left=item.left;item.left=item.right;item.right=left;
  }
  Competitions.combine(game,item);invalidateMatch(game);
 }
 final Runnable joinGuides=this::joinStreams;
 void connectStreams(){
  if(joinScheduled)return;
  joinScheduled=true;
  timer.postDelayed(joinGuides,shared.rows.isEmpty()?30:120);
 }
 boolean joinScheduled;
 void joinStreams(){
  joinScheduled=false;
  int version=++joinVersion,ticket=seq,fixtureTicket=fixtureVersion;
  guideTargets.clear();reverseGuides.clear();
  if(!sports||!scanActive()||(!browsing&&!followingMatch()&&!watchScan())||(streamRows.isEmpty()&&currentCatalog.isEmpty())||fixtures.isEmpty())return;
  List<Feeds.Match> targets=new ArrayList<>(fixtures);
  Map<Feeds.Match,Feeds.Match> originals=new IdentityHashMap<>();
  List<Feeds.Match> guides=new ArrayList<>(),copy=new ArrayList<>();
  for(Feeds.Match m:streamRows.values()){
   Feeds.Match row=m.copy();guides.add(row);originals.put(row,m);
  }
  for(Feeds.Match m:targets)copy.add(m.copy());
  String catalog=currentCatalog;
  JSONObject rules=sportsCatalog;
  linksPool.execute(()->{
   if(ticket!=seq||fixtureTicket!=fixtureVersion||version!=joinVersion)return;
   long now=System.currentTimeMillis();
   // A guide may use an unrecognised competition label. It still has to
   // match an independently confirmed football fixture before it can be used.
   if(!catalog.isEmpty())try{Feeds.world(guides,catalog,now);}catch(Exception ignored){}
   guides.removeIf(m->!"Futbol".equals(m.sport)||!m.live(now));
   Map<Feeds.Match,Feeds.Match> hits=new LinkedHashMap<>();
   Set<Feeds.Match> reversed=new HashSet<>();
   ScoreBoard.Index index=new ScoreBoard.Index();
   for(Feeds.Match m:copy)index.register(m);
   index.learn(guides);
   LiveGate.Shared sharedResult=null;
   if(!catalog.isEmpty())try{sharedResult=LiveGate.Shared.read(catalog,now,index,rules);}catch(Exception ignored){}
   final LiveGate.Shared snapshot=sharedResult;
   // A slower local guide arriving must not invalidate the shared result
   // for the same score rows. A score refresh or session change still does.
   if(snapshot!=null)timer.post(()->{
    if(ticket!=seq||fixtureTicket!=fixtureVersion||isDestroyed())return;
    if(snapshot.stamp>=shared.stamp){
     snapshot.audit.forEach(monitor::mark);
     LiveGate.Shared bound=new LiveGate.Shared(snapshot.stamp);
     for(int i=0;i<copy.size();i++){
      snapshot.bind(copy.get(i),targets.get(i),bound);
     }
     bound.audit.putAll(snapshot.audit);
     bound.fixtureHints.putAll(snapshot.fixtureHints);
     if(!bound.fixtureHints.equals(shared.fixtureHints))invalidateAll();
     shared=bound;debounce();
     if(!browsing)considerUpgrade();
    }
   });
   // A listing cannot create a score row or bypass the local video probe.
   if(snapshot!=null&&snapshot.air!=null)try{Scout.air(copy,snapshot.air,now);}catch(Exception ignored){}
   for(Feeds.Match g:guides){
    if(ticket!=seq||version!=joinVersion)return;
    Feeds.correct(g,rules);
    Feeds.Match found=index.guide(g);
    if(found!=null&&index.reverse){
     String home=g.home;g.home=g.away;g.away=home;
     Set<String> left=g.left;g.left=g.right;g.right=left;
     if(originals.containsKey(g))reversed.add(originals.get(g));
    }
    if(found!=null)hits.put(g,targets.get(copy.indexOf(found)));
   }
   timer.post(()->{
    if(ticket!=seq||version!=joinVersion||isDestroyed())return;
    if(snapshot!=null&&snapshot.air!=null)for(int i=0;i<copy.size();i++){
     Feeds.Match target=targets.get(i);
     boolean changed=false;
     for(Map.Entry<String,String> station:copy.get(i).stations.entrySet())
      if(target.stations.putIfAbsent(station.getKey(),station.getValue())==null)changed=true;
     for(Map.Entry<String,Long> slot:copy.get(i).airIds.entrySet()){
      if(slot.getValue()>System.currentTimeMillis()&&slot.getValue()>target.airIds.getOrDefault(slot.getKey(),0L)){
       target.airIds.put(slot.getKey(),slot.getValue());changed=true;
      }
     }
     if(changed)invalidateMatch(target);
    }
    for(Map.Entry<Feeds.Match,Feeds.Match> hit:hits.entrySet()){
     Feeds.Match guide=hit.getKey(),game=hit.getValue(),original=originals.get(guide);
     if(!game.eventId.isEmpty()&&!guide.eventId.isEmpty()&&!game.eventId.equals(guide.eventId))continue;
     Competitions.combine(game,guide);
     if(original!=null){
      guideTargets.put(original,game);
      if(reversed.contains(original))reverseGuides.add(original);
      syncGuide(original);
     }else invalidateMatch(game);
     Feeds.correct(game,sportsCatalog);
     for(String link:guide.videoHeights.keySet()){
      if(!LiveGate.fullHd(guide.videoHeights.get(link))||!guide.routes.containsKey(link))continue;
      if("".equals(resolved.get(link))&&lateHints.add(link))resolved.remove(link);
     }
    }
    if(browsing)requestEvents(fixtures,ticket);
    debounce();
   });
  });
 }
 final java.util.concurrent.ExecutorService scorePool=java.util.concurrent.Executors.newFixedThreadPool(2);
 final java.util.concurrent.ExecutorService scoreSources=java.util.concurrent.Executors.newFixedThreadPool(ScoreBoard.URLS.length);
 java.util.concurrent.Future<ScoreBoard> scoreTask;
 ScoreBoard board;
 volatile int scoreGeneration;
 ScoreBoard.Reader scoreReader=url->Scout.SCORES.equals(url)?Feeds.readPage(url,3200,4300):Feeds.quick(url);
 final Runnable scoreTick=()->startScores();
 void stopScores(){
  scoreGeneration++;
  timer.removeCallbacks(scoreTick);
  if(scoreTask!=null&&!scoreTask.isDone())scoreTask.cancel(true);
 }
 int tickerRound;
 void confirmScores(int generation,List<Feeds.Match> matches){
  if(matches.isEmpty())return;
  int first=tickerRound;
  tickerRound=(tickerRound+2)%LiveResults.EXTRA.length;
  List<Feeds.Match> originals=new ArrayList<>(matches),copies=new ArrayList<>();
  for(Feeds.Match fixture:originals)copies.add(fixture.copy());
  ScoreBoard.Reader reader=scoreReader;
  scoreSources.execute(()->{
   List<Feeds.Match> observations=new ArrayList<>();
   for(int i=0;i<2;i++){
    if(Thread.currentThread().isInterrupted()||scoreGeneration!=generation)return;
    int slot=(first+i)%LiveResults.EXTRA.length;
    try{
     String body=reader.get(LiveResults.EXTRA[slot]);
     observations.addAll(new LiveResults(LiveResults.NAMES.length+slot,System.currentTimeMillis()).parse(body));
    }catch(Exception ignored){}
   }
   if(observations.isEmpty())return;
   ScoreBoard.Index idx=new ScoreBoard.Index();
   for(Feeds.Match m:copies)idx.register(m);
   idx.confirm(observations);
   timer.post(()->{
    if(scoreGeneration!=generation||!scanActive()||!sports||isDestroyed())return;
    boolean changed=false;
    for(int i=0;i<originals.size();i++){
     Feeds.Match m=originals.get(i),copy=copies.get(i);
     int position=fixtures.indexOf(m);if(position<0)continue;
     m.evidence.addAll(copy.evidence);
     if(m.left.addAll(copy.left)|m.right.addAll(copy.right)){
      String[] row=games.get(position);
      row[2]=m.search()+" "+m.country+" "+m.sport;
      row[4]=norm(m.name()+m.league+row[2]).replace("saudi","suudi");
      invalidateMatch(m);changed=true;
     }
    }
    if(changed){connectStreams();debounce();}
   });
  });
 }
 void startScores(){
  stopScores();
  if(!scanActive()||!sports||isDestroyed())return;
  int generation=scoreGeneration;
  timer.postDelayed(scoreTick,ScoreBoard.PERIOD);
  boolean preview=fixtures.isEmpty();
  scoreTask=scorePool.submit(()->{
   ScoreBoard update=ScoreBoard.load(scoreReader,leagues,scoreSources,11000,preview?first->timer.post(()->{
    if(generation==scoreGeneration&&scanActive()&&sports&&!isDestroyed())applyScores(first);
   }):null);
   timer.post(()->{
    if(generation!=scoreGeneration||!scanActive()||!sports||isDestroyed())return;
    applyScores(update);
    if(update.success)confirmScores(generation,fixtures);
    if(!update.success){
     timer.removeCallbacks(scoreTick);timer.postDelayed(scoreTick,15000);
    }
   });
   return update;
  });
 }
 long lastScores=-1;
 void applyScores(ScoreBoard update){
  board=update;
  if(diagnostics!=null&&diagnostics.isShowing())diagnostics.setMessage(scoreDetails());
  long now=SystemClock.elapsedRealtime();
  if(update.success)lastScores=now;
  else if(lastScores>=0&&now-lastScores<90000&&!fixtures.isEmpty()){refreshList();return;}
  ScoreBoard.Index previous=null;
  Map<Feeds.Match,Integer> positions=new IdentityHashMap<>();
  Map<String,Integer> old=new HashMap<>();
  for(int i=0;i<fixtures.size();i++)old.put(ScoreBoard.key(fixtures.get(i)),i);
  ArrayList<Feeds.Match> next=new ArrayList<>();
  ArrayList<String[]> display=new ArrayList<>();
  List<Feeds.Match> added=new ArrayList<>();
  for(Feeds.Match incoming:update.rows){
   Integer index=old.remove(ScoreBoard.key(incoming));
   if(index!=null&&incoming.start>0&&fixtures.get(index).start>0
     &&Math.abs(incoming.start-fixtures.get(index).start)>600000)index=null;
   if(index==null&&!old.isEmpty()){
    if(previous==null){
     previous=new ScoreBoard.Index();
     Set<String> exact=new HashSet<>();
     for(Feeds.Match fresh:update.rows)exact.add(ScoreBoard.key(fresh));
     for(int i:old.values()){
      Feeds.Match prior=fixtures.get(i);
      if(!exact.contains(ScoreBoard.key(prior))){previous.register(prior);positions.put(prior,i);}
     }
    }
    Feeds.Match same=previous.guide(incoming);
    if(same!=null&&!previous.reverse&&old.remove(ScoreBoard.key(same),positions.get(same))){
     index=positions.get(same);
     incoming.alias(incoming.home,incoming.away);
    }
   }
   Feeds.Match m;
   String[] row;
   if(index!=null){
    m=fixtures.get(index);row=games.get(index);
    m.time=incoming.time;m.score=incoming.score;
    if(!incoming.homeCode.isEmpty())m.homeCode=incoming.homeCode;
    if(!incoming.awayCode.isEmpty())m.awayCode=incoming.awayCode;
    m.evidence.clear();m.evidence.addAll(incoming.evidence);
    if(!m.left.containsAll(incoming.left)||!m.right.containsAll(incoming.right)){
     m.left.addAll(incoming.left);m.right.addAll(incoming.right);invalidateMatch(m);
     row[2]=m.search()+" "+m.country+" "+m.sport;
     row[4]=norm(m.name()+m.league+row[2]).replace("saudi","suudi");
    }
    if(!m.stations.entrySet().containsAll(incoming.stations.entrySet()))invalidateMatch(m);
    m.stations.putAll(incoming.stations);
    if(incoming.start>0)m.start=incoming.start;
   }else{
    m=incoming.copy();added.add(m.copy());
    String searchTerms=m.search()+" "+m.country+" "+m.sport;
    row=new String[]{m.name(),m.league,searchTerms,"",norm(m.name()+m.league+searchTerms).replace("saudi","suudi")};
   }
   row[3]=""+next.size();display.add(row);next.add(m);
  }
  fixtureVersion++;joinVersion++;games=display;fixtures=next;
  Set<Feeds.Match> retained=new HashSet<>(next);
  matchLinks.retain(retained);
  cachedStreams.keySet().retainAll(retained);dirty.retainAll(retained);
  refreshList();
  if(browsing||followingMatch())connectStreams();
  if(browsing){
   if(!added.isEmpty())matchGuides(added,seq);
   debounce();
  }
 }
 AlertDialog sourceDialog;
 Runnable refreshSheet;
 void sourceSheet(String title,List<String> labels,java.util.function.IntConsumer choose){
  sourceSheet(title,"YAYIN SEÇ  ·  "+labels.size()+" KAYNAK",labels,choose);
 }
 void sourceSheet(String title,String caption,List<String> labels,java.util.function.IntConsumer choose){
  sourceSheet(title,caption,labels,choose,null,null);
 }
 void sourceSheet(String title,String caption,List<String> labels,java.util.function.IntConsumer choose,
                  java.util.function.IntConsumer vlc,java.util.function.IntPredicate canVlc){
  if(isDestroyed()||isFinishing()||labels.isEmpty())return;
  if(sourceDialog!=null)sourceDialog.dismiss();
  refreshSheet=null;
  LinearLayout sheet=line(true);
  sheet.setBackground(surface(0xff211d1c,bg,rule,18));
  sheet.setPadding(dp(16),dp(16),dp(16),dp(12));
  TextView header=detail(caption,mint);header.setTag("sourceCaption");sheet.addView(header,-1,-2);
  TextView heading=print(title,tv?24:21,paper);
  heading.setMaxLines(2);heading.setEllipsize(TextUtils.TruncateAt.END);
  heading.setPadding(0,dp(6),0,dp(10));sheet.addView(heading,-1,-2);
  if(vlc!=null){
   LinearLayout bar=line(false);
   bar.addView(scanTitle(vlcMode?"VLC":"LYDIA",vlcMode?amber:mint,vlcMode?"vlcScan":"lydiaScan"),-1,dp(30));
   sheet.addView(bar,-1,-2);
  }
  ListView choices=new ListView(this);choices.setTag("sourceList");
  choices.setDivider(new android.graphics.drawable.ColorDrawable(rule));choices.setDividerHeight(dp(1));
  choices.setSelector(reactive(false,true));
  AlertDialog dialog=dialog().setView(sheet).create();sourceDialog=dialog;
  choices.setItemsCanFocus(vlc!=null);
  choices.setAdapter(new BaseAdapter(){
   public int getCount(){return labels.size();}
   public Object getItem(int i){return labels.get(i);}
   public long getItemId(int i){return i;}
   public View getView(int i,View old,ViewGroup parent){
    TextView item=text(String.format(Locale.ROOT,"%02d   ",i+1)+labels.get(i),tv?16:15,paper);
    item.setMinHeight(dp(58));item.setPadding(dp(12),dp(10),dp(12),dp(10));
    if(vlc==null||!canVlc.test(i))return item;
    LinearLayout row=line(false);
    item.setFocusable(true);item.setBackground(reactive(false,false));
    String bound=labels.get(i);
    item.setOnClickListener(v->{if(i<labels.size()&&bound.equals(labels.get(i))){dialog.dismiss();choose.accept(i);}});
    row.addView(item,new LinearLayout.LayoutParams(0,-2,1));
    if(canVlc.test(i)){
     TextView action=vlcButton();
     action.setContentDescription((i+1)+". kaynağı VLC’de aç");
     action.setOnClickListener(v->{if(i<labels.size()&&bound.equals(labels.get(i))){dialog.dismiss();vlc.accept(i);}});
     row.addView(action,dp(tv?118:96),dp(48));
    }
    return row;
   }
  });
  sheet.addView(choices,new LinearLayout.LayoutParams(-1,-2,1));
  choices.setOnItemClickListener((p,v,i,id)->{dialog.dismiss();choose.accept(i);});
  TextView close=text("Kapat",15,mint);close.setGravity(Gravity.CENTER);close.setFocusable(true);
  close.setBackground(reactive(false,false));close.setOnClickListener(v->dialog.dismiss());
  sheet.addView(close,-1,dp(48));
  dialog.setOnDismissListener(d->{if(sourceDialog==dialog){sourceDialog=null;refreshSheet=null;}});
  Window window=dialog.getWindow();
  window.setGravity(Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
  window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
  dialog.show();
  android.util.DisplayMetrics dm=getResources().getDisplayMetrics();
  window.setLayout(Math.min(dm.widthPixels,dp(640)),Math.min((int)(dm.heightPixels*.89),dp((vlc==null?168:212)+Math.min(labels.size(),9)*80)));
  if(tv){choices.requestFocus();choices.setSelection(0);}
 }
 void fixedSources(){
  ArrayList<Catalog.Source> sorted=new ArrayList<>(fixedGroups);
  sorted.sort(Comparator.comparingInt(src->-src.height));
  List<String> urls=new ArrayList<>(),labels=new ArrayList<>();
  for(Catalog.Source src:sorted)for(String url:src.urls){
   if(src.height<1080||urls.contains(url)||NetworkPolicy.expired(url,System.currentTimeMillis()))continue;
   urls.add(url);labels.add(health.caption(src,url)+" · "+(src.event?"Maç yayını":"7/24")+(url.equals(playing)?" · Oynatılıyor":""));
  }
  if(urls.isEmpty()){Toast.makeText(this,"Güncel kaynak bulunamadı",0).show();return;}
  sourceSheet(Catalog.TR1,labels,i->{
   String url=urls.get(i);
   if(url.equals(playing)&&!stopped)return;
   for(int k=0;k<fixedGroups.size();k++)if(fixedGroups.get(k).urls.contains(url)){
    play(all.size()-fixedGroups.size()+k,url);return;
   }
   Toast.makeText(this,"Kaynak listesi değişti",0).show();
  });
 }
 int distinctVideos(Feeds.Match game,Map<String,String> links){
  Set<String> seen=new HashSet<>();
  for(String media:links.values()){
   String route=playbackLink(game,media);
   String finalUrl=resolved.getOrDefault(route,"");
   String hash=shared.samples.getOrDefault(route,shared.samples.get(media));
   seen.add(hash!=null?hash:finalUrl.isEmpty()?route:finalUrl);
  }
  return seen.size();
 }
 void sources(Feeds.Match game){
  if(game==null||!matchLinks.current(game))return;
  List<String> display=new ArrayList<>(),urls=new ArrayList<>();
  Set<String> exportable=new HashSet<>();
  populateSources(game,display,urls,exportable);
  if(urls.isEmpty())return;
  showSources(game,display,urls,exportable);
 }
 void populateSources(Feeds.Match game,List<String> display,List<String> urls,Set<String> exportable){
  LinkedHashMap<String,String> options=watchOptions(game);
  Map<String,Integer> originals=new HashMap<>();
  if(!vlcMode)for(Map.Entry<String,String> e:options.entrySet()){
   String media=e.getValue(),route=playbackLink(game,media);
   urls.add(route);
   String label=e.getKey().replaceFirst("^▶ *","");
   if(System.currentTimeMillis()-shared.stamp<1500000L){
    int hint=shared.evidence(route,media);
    if(hint==3)label+=" · Takımlar eşleşti";
    if(hint==2)label+=" · Saha görüldü";
    if(hint==0)label+=" · Maç teyitsiz";
   }
   if(unstable.getOrDefault(route,0L)>SystemClock.elapsedRealtime())label+=" · Son deneme başarısız";
   String hash=shared.samples.getOrDefault(route,shared.samples.get(media));
   if(hash!=null){
    Integer first=originals.putIfAbsent(hash,urls.size());
    if(first!=null)label+=" · "+first+". yayının yedeği";
   }
   display.add(label);
  }
  if(!vlcMode){
   int count=optionsFor(game,true).size();
   if(count>0){urls.add("");display.add("Maç eşleşmesi teyitsiz kanallar ("+count+")  ›");}
   return;
  }
  Map<String,String> transfer=matchLinks.options(game,options);
  exportable.addAll(transfer.keySet());
  for(Map.Entry<String,String> saved:transfer.entrySet())if(!urls.contains(saved.getKey())){
   urls.add(saved.getKey());display.add(saved.getValue());
  }
 }
 String captionFor(List<String> urls){
  int count=urls.size()-(urls.contains("")?1:0);
  return count==0?"MAÇ YAYINI TEYİT EDİLEMEDİ":"YAYIN SEÇ  ·  "+count+" BAĞLANTI";
 }
 void manualStations(Feeds.Match game){
  Map<String,String> guesses=optionsFor(game,true);
  List<String> media=new ArrayList<>(guesses.values());
  sourceSheet(game.name(),"KANAL TAHMİNLERİ  ·  FARKLI PROGRAM OLABİLİR",new ArrayList<>(guesses.keySet()),i->{
   if(!matchLinks.current(game)||i<0||i>=media.size())return;
   String url=media.get(i);
   for(boolean manual:new boolean[]{false,true})
    for(Map.Entry<String,String> e:optionsFor(game,manual).entrySet())if(url.equals(e.getValue())){
     playMatch(game,e.getKey(),Collections.singletonMap(e.getKey(),url));return;
    }
   Toast.makeText(this,"Kanal değişti, yeniden seçin",0).show();
  });
 }
 void showSources(Feeds.Match game,List<String> display,List<String> urls,Set<String> exportable){
  boolean external=vlcMode;
  sourceSheet(game.name(),captionFor(urls),display,i->{
   if(i<0||i>=urls.size())return;
   if(external){matchLinks.check(game,urls.get(i));return;}
   if(urls.get(i).isEmpty()){manualStations(game);return;}
   if(fixtures.contains(game)){
    LinkedHashMap<String,String> latest=watchOptions(game);
    for(Map.Entry<String,String> e:latest.entrySet())if(urls.get(i).equals(playbackLink(game,e.getValue()))){
     playMatch(game,e.getKey(),latest);return;
    }
   }
   Toast.makeText(this,"Yayın değişti, yeniden seçin",0).show();
  },i->{if(i>=0&&i<urls.size())matchLinks.check(game,urls.get(i));},i->exportable.contains(urls.get(i)));
  AlertDialog opened=sourceDialog;
  refreshSheet=()->{
   if(opened==null||!opened.isShowing())return;
   if(!matchLinks.current(game)){opened.dismiss();return;}
   View root=opened.getWindow().getDecorView();
   if(external!=vlcMode){opened.dismiss();return;}
   boolean pending=external?matchLinks.pending(game):looking(game);
   root.findViewWithTag(external?"vlcScan":"lydiaScan").setVisibility(pending?View.VISIBLE:View.GONE);
   List<String> labels=new ArrayList<>(),routes=new ArrayList<>();
   Set<String> allowed=new HashSet<>();
   populateSources(game,labels,routes,allowed);
   if(routes.isEmpty()){opened.dismiss();return;}

   // Retain row positions while a remote or touch selection is in progress.
   List<String> ordered=new ArrayList<>(urls);
   ordered.retainAll(routes);
   for(String route:routes)if(!ordered.contains(route))ordered.add(route);
   if(ordered.remove(""))ordered.add("");
   List<String> stable=new ArrayList<>();
   for(String route:ordered)stable.add(labels.get(routes.indexOf(route)));
   if(display.equals(stable)&&urls.equals(ordered)&&exportable.equals(allowed))return;
   display.clear();display.addAll(stable);urls.clear();urls.addAll(ordered);
   exportable.clear();exportable.addAll(allowed);
   TextView count=root.findViewWithTag("sourceCaption");
   count.setText(captionFor(urls));
   ListView choices=root.findViewWithTag("sourceList");
   ((BaseAdapter)choices.getAdapter()).notifyDataSetChanged();
   android.util.DisplayMetrics dm=getResources().getDisplayMetrics();
   opened.getWindow().setLayout(Math.min(dm.widthPixels,dp(640)),Math.min((int)(dm.heightPixels*.89),dp(212+Math.min(urls.size(),9)*80)));
  };
  refreshSheet.run();
 }
 Runnable tick=new Runnable(){public void run(){if(sports&&scanActive()){if(stopped)schedule();else quiet();}}};
 protected void onResume(){
  super.onResume();
  boolean continuing=backgroundScan&&sports&&stopped&&browsing;
  foreground=true; backgroundScan=false;
  MatchScanService.end(this);
  if(frameSync!=null)frameSync.visible(true);
  updateHeadline();
  if(sports&&!continuing)startScores();
  loadFixed();
  if(!sports&&stopped){rebuildFixed();refresh();}
  if(continuing){refresh();return;}
  if(!stopped&&PlaybackService.active){paused=!engine.getPlayWhenReady();pause.invalidate();syncSoon();scheduleHdCheck();return;}
  if(sports)schedule();else timer.postDelayed(tick,LiveScan.INTERVAL_MS);
 }
 protected void onPause(){
  if(frameSync!=null)frameSync.visible(false);
  // Start while the activity is still visible, before Android restricts service starts.
  backgroundScan=sports&&stopped&&browsing&&!isFinishing()&&!isChangingConfigurations()
    &&MatchScanService.begin(this);
  foreground=false;
  if(!backgroundScan){stopScores();quiet();}
  if(!stopped&&!PlaybackService.active)halt();
  super.onPause();
 }
}
