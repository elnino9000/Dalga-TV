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
import java.util.concurrent.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import static app.dalgatv.izle.BroadcastGuide.*;

public class Main extends androidx.fragment.app.FragmentActivity implements Player.Listener {
 static final int BG=0xff101019,PANEL=0xff202031,TEXT=0xfff7f6ff,MUTED=0xffb5b4c9,LILAC=0xffc2acff,GREEN=0xff71f2c4;
 final Handler handler=new Handler(Looper.getMainLooper());
 final ExecutorService catalogPool=Executors.newFixedThreadPool(2);
 GuideStore store;
 GuideStore.Result data=new GuideStore.Result();
 SignalCheck check;
 boolean tv,foreground,loading,background,ready,stopped=true;
 int tab,playId,position,offset;
 String query="",label="",preparedStream="",error="";
 Game selected;
 Channel current;
 Set<String> tried=new HashSet<>();
 SharedPreferences prefs;
 LinearLayout page,nav,outputs,controls,quick;
 HorizontalScrollView rail;
 String quickKey="";
 FrameLayout screen,cinema;
 ListView list;
 TextView heading,sub,empty,quality,pause,refresh;
 View mask;
 SurfaceView surface;
 TvFrameSync frameSync;
 ExoPlayer engine;
 CastOutput cast;
 final ArrayList<Row> items=new ArrayList<>();
 final Runnable cycle=()->load(false);
 final Runnable hide=()->{if(ready&&engine.isPlaying())controls.setVisibility(View.GONE);};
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
   GradientDrawable d=pill(0xff565275,15);d.setStroke(dp(2),GREEN);s.addState(new int[]{state},d);
  }
  s.addState(new int[]{},pill(color,15));return s;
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
  tv=(getResources().getConfiguration().uiMode&15)==Configuration.UI_MODE_TYPE_TELEVISION;
  prefs=getSharedPreferences("guide11",0);
  store=new GuideStore(this);check=new SignalCheck(()->render(false));
  screen=new FrameLayout(this);screen.setBackgroundColor(BG);setContentView(screen);
  getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
  page=box(true);screen.addView(page,-1,-1);
  page.setGravity(Gravity.TOP);
  page.setOnApplyWindowInsetsListener((v,i)->{
   int pad=dp(tv?42:16),top=dp(tv?18:12);
   v.setPadding(pad+i.getSystemWindowInsetLeft(),top+i.getSystemWindowInsetTop(),pad+i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;
  });
  LinearLayout top=box(false);
  TextView brand=txt("lydia",27,TEXT,true);brand.setLetterSpacing(-.05f);
  top.addView(brand);TextView live=txt("  ● LIVE  ",11,GREEN,true);live.setBackground(pill(0xff163731,9));live.setGravity(17);
  LinearLayout.LayoutParams badge=new LinearLayout.LayoutParams(-2,dp(24));badge.leftMargin=dp(8);top.addView(live,badge);
  top.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));
  refresh=button("↻",()->load(true));refresh.setTextSize(24);refresh.setContentDescription("Yenile");
  top.addView(refresh,dp(46),dp(44));top.addView(button("Ara",this::search),-2,dp(44));
  top.addView(button("•••",this::settings),-2,dp(44));page.addView(top,-1,dp(48));
  nav=box(false);page.addView(nav,-1,dp(68));
  String[] names={"Canlı","Takvim","Kanallar"};
  for(int i=0;i<3;i++){int n=i;flex(nav,button(names[i],()->{tab=n;selected=null;query="";render(true);}),46);}
  heading=txt("",tv?27:24,TEXT,true);heading.setMaxLines(2);heading.setEllipsize(android.text.TextUtils.TruncateAt.END);
  sub=txt("",13,MUTED,false);sub.setPadding(0,dp(5),0,dp(10));page.addView(heading);page.addView(sub);
  rail=new HorizontalScrollView(this);quick=box(false);rail.addView(quick);
  rail.setHorizontalScrollBarEnabled(false);page.addView(rail,-1,dp(64));
  list=new ListView(this);list.setDivider(null);GradientDrawable ring=pill(0x126ef5c3,17);ring.setStroke(dp(2),GREEN);
  list.setSelector(ring);list.setDrawSelectorOnTop(true);
  list.setAdapter(adapter);list.setOnItemClickListener((p,v,i,id)->{if(i<items.size())items.get(i).action.run();});
  empty=txt("",16,MUTED,false);empty.setGravity(17);
  FrameLayout body=new FrameLayout(this);body.addView(list);body.addView(empty);list.setEmptyView(empty);
  page.addView(body,new LinearLayout.LayoutParams(-1,0,1));
  setupPlayer();render(true);
 }
 void load(boolean force){
  if(loading||!foreground||!stopped)return;
  loading=true;refresh.setText("…");handler.removeCallbacks(cycle);
  store.load(force,instant->runOnUiThread(()->{
   if(!isDestroyed()&&data.date==0&&selected==null&&tab==0&&stopped){data=instant;render(false);}
  }),result->runOnUiThread(()->{
   if(isDestroyed()||isFinishing())return;
   loading=false;refresh.setText("↻");
   error=result.success?"":"Veri alınamadı";
   if(result.success||data.date==0){
    if(result.pool.isEmpty())result.pool.putAll(data.pool);
    data=result;
    check.scan(data.guide.liveChannels());
    if(selected!=null){
     Feeds.Match hit=data.guide.index.guide(selected.match);
     selected=hit==null?null:data.guide.lookup.get(hit);
    }
   }
   if(stopped)render(false);
   if(background){background=false;MatchScanService.end(this);}
   if(foreground)handler.postDelayed(cycle,35000);
  }));
 }
 void search(){
  EditText input=new EditText(this);input.setSingleLine();input.setText(query);input.setHint("Takım, ülke veya kanal");
  dialog().setTitle("Rehberde ara").setView(input).setPositiveButton("Ara",(d,w)->{query=input.getText().toString().trim();render(true);})
   .setNeutralButton("Temizle",(d,w)->{query="";render(true);}).show();
 }
 void settings(){
  dialog().setTitle("Lydia Live  ·  11.1").setItems(new String[]{"M3U listesi ekle","Kişisel listeyi kaldır","Kare hızı uyumu  ·  "+(matchFps()?"Açık":"Kapalı"),"Rehber durumu"},(d,i)->{
   if(i==0)try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION),11);}
   catch(Exception e){note("Dosya seçici bulunamadı");}
   if(i==1)document(null);
   if(i==2){toggleFps();note(matchFps()?"Uyum açık":"Uyum kapalı");}
   if(i==3)dialog().setTitle("Kaynak durumu").setMessage(data.guides+" rehber yanıtı\n"+data.failed+" erişim sorunu\n"+data.pool.size()+" kanal kaydı\n\n"+error).setPositiveButton("Tamam",null).show();
  }).show();
 }
 void document(android.net.Uri uri){
  String old=prefs.getString("personal","");
  if(uri!=null)try{getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(SecurityException e){note("Kalıcı okuma izni alınamadı");return;}
  String value=uri==null?"":uri.toString();
  if(!old.isEmpty()&&!old.equals(value))try{getContentResolver().releasePersistableUriPermission(android.net.Uri.parse(old),1);}catch(Exception ignored){}
  prefs.edit().putString("personal",value).apply();load(true);
 }
 @Override protected void onActivityResult(int id,int result,Intent data){
  super.onActivityResult(id,result,data);if(id==11&&result==RESULT_OK&&data!=null&&data.getData()!=null)document(data.getData());
 }
 void note(String msg){Toast.makeText(this,msg,Toast.LENGTH_SHORT).show();}
 static final class Row {
  String id,meta,title,tag;int color;Runnable action;
  Row(String key,String m,String h,String t,int c,Runnable r){id=key;meta=m;title=h;tag=t;color=c;action=r;}
 }
 final BaseAdapter adapter=new BaseAdapter(){
  public int getCount(){return items.size();}
  public Object getItem(int i){return items.get(i);}
  public long getItemId(int i){return items.get(i).id.hashCode();}
  public boolean hasStableIds(){return true;}
  public View getView(int i,View old,ViewGroup parent){
   Row r=items.get(i);LinearLayout wrap=box(false);wrap.setPadding(0,dp(4),0,dp(4));
   LinearLayout card=box(false);card.setBackground(pill(PANEL,17));card.setPadding(dp(15),dp(16),dp(12),dp(16));
   LinearLayout left=box(true);
   TextView meta=txt(r.meta,12,MUTED,false);meta.setMaxLines(2);meta.setPadding(0,0,0,dp(7));left.addView(meta);
   TextView title=txt(r.title,tv?20:17,TEXT,true);title.setLineSpacing(dp(3),1);left.addView(title);
   card.addView(left,new LinearLayout.LayoutParams(0,-2,1));
   TextView tag=txt(r.tag,13,r.color,true);tag.setGravity(17);tag.setBackground(pill(0xff151523,12));tag.setPadding(dp(8),dp(10),dp(8),dp(10));
   card.addView(tag);wrap.addView(card,-1,-2);return wrap;
  }
 };
 boolean matches(String s){return query.isEmpty()||Feeds.norm(s).contains(Feeds.norm(query));}
 void open(Game g){
  position=list.getFirstVisiblePosition();offset=list.getChildCount()==0?0:list.getChildAt(0).getTop();selected=g;query="";render(true);
 }
 String time(Feeds.Match m){
  return m.scheduled?Instant.ofEpochMilli(m.start).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd.MM  HH:mm")):ScoreBoard.minute(m);
 }
 void shortcuts(){
  List<Channel> stations=check.verified(data.guide.liveStations.values());
  stations.removeIf(c->!matches(c.name+" "+c.country()));
  rail.setVisibility(tab==0&&selected==null&&!stations.isEmpty()?View.VISIBLE:View.GONE);
  if(rail.getVisibility()!=View.VISIBLE)return;
  StringBuilder signature=new StringBuilder();
  for(Channel c:stations)signature.append(c.id).append(':').append(check.best(c)).append(';');
  if(signature.toString().equals(quickKey))return;
  quickKey=signature.toString();
  View focus=quick.findFocus();
  Object old=focus==null?null:focus.getTag();
  quick.removeAllViews();
  for(Channel c:stations){
   TextView v=button("▶  "+c.name+"   "+check.best(c)+"p\n"+c.country(),()->{
    Channel station=data.guide.liveStations.get(c.id);
    if(station==null||check.best(station)<1080){note("Yayın yeniden denetleniyor");check.scan(data.guide.liveChannels());return;}
    choose(station);
   });
   v.setTag(c.id);v.setTextColor(GREEN);v.setTextSize(tv?15:13);
   LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,dp(54));lp.rightMargin=dp(8);
   quick.addView(v,lp);if(c.id.equals(old))v.requestFocus();
  }
 }
 void render(boolean reset){
  if(!stopped||isDestroyed())return;
  int first=list.getFirstVisiblePosition(),y=list.getChildCount()>0?list.getChildAt(0).getTop():0;
  String anchor=first>=0&&first<items.size()?items.get(first).id:"";
  int focus=list.getSelectedItemPosition();String active=focus>=0&&focus<items.size()?items.get(focus).id:"";
  items.clear();shortcuts();
  for(int i=0;i<3;i++){
   TextView v=(TextView)nav.getChildAt(i);v.setBackground(states(i==tab?LILAC:PANEL));v.setTextColor(i==tab?BG:TEXT);
  }
  heading.setText(selected!=null?"‹  "+selected.match.home+" – "+selected.match.away:tab==0?"Şu an sahada":tab==1?"Önümüzdeki 24 saat":"TV kanalları");
  heading.setOnClickListener(v->{if(selected!=null)backList();});heading.setFocusable(selected!=null);
  if(selected==null&&tab!=2){
   for(Game g:data.guide.games){
    Feeds.Match m=g.match;
    if(m.scheduled!=(tab==1)||!matches(m.home+" "+m.away+" "+m.country+" "+m.league))continue;
    List<Channel> available=check.verified(g.channels.values());
    int count=tab==0?available.size():0;
    boolean scanning=false;
    for(Channel c:g.channels.values())if(!Collections.disjoint(check.pending,c.urls.keySet()))scanning=true;
    String tag=count>0?"▶ "+check.best(available.get(0))+"p\n"+count+" yayın":scanning?"Ölçülüyor":g.channels.size()>0?"Rehber  ›":"Bekliyor";
    items.add(new Row(ScoreBoard.key(m),m.league+"  ·  "+time(m),m.home+"\n"+m.away,tag,count>0?GREEN:LILAC,()->open(g)));
   }
  }else{
   ArrayList<Channel> channels=new ArrayList<>(selected!=null?selected.channels.values():data.pool.values());
   channels.removeIf(c->!matches(c.name+" "+c.country()));
   if(selected!=null&&!selected.match.scheduled)check.scan(channels);
   if(selected==null&&tab==2&&!query.isEmpty()&&channels.size()<=12)check.scan(channels);
   channels.sort(Comparator.comparingInt((Channel c)->-check.best(c))
    .thenComparingInt(c->c.urls.isEmpty()?2:c.region.equals("tr")?0:1)
    .thenComparingInt(c->-c.guides.size()));
   for(Channel c:channels){
    int height=check.best(c);
    boolean pending=c.urls.keySet().stream().anyMatch(u->check.pending.contains(u));
    String tag=selected!=null&&selected.match.scheduled?"Planlı":height>0?"▶ "+height+"p":c.urls.isEmpty()?"Rehber":pending?"Ölçülüyor":"Dene  ›";
    String meta=selected!=null&&c==selected.backup?"Maç kaynağı":c.country();
    if(!c.guides.isEmpty())meta+="  ·  "+String.join(" • ",c.guides);
    items.add(new Row(c.id,meta,c.name,tag,height>0?GREEN:c.urls.isEmpty()?MUTED:LILAC,()->choose(c)));
   }
  }
  String hint=selected!=null?"kanal  ·  "+time(selected.match):tab==2?"kanal":"maç";
  sub.setText(items.size()+" "+hint+(query.isEmpty()?"":"  ·  "+query)+(error.isEmpty()?"":"  ·  "+error));
  empty.setText(!query.isEmpty()?"Aramayla eşleşen sonuç yok":selected!=null?"Yayıncı bilgisi henüz gelmedi":loading||data.date==0&&error.isEmpty()?"Rehber hazırlanıyor…":!error.isEmpty()?error:tab==0?"Şu an canlı maç yok":"Kayıt bulunamadı");
  adapter.notifyDataSetChanged();
  if(reset)list.setSelection(0);
  else for(int i=0;i<items.size();i++){
   if(tv&&list.hasFocus()&&items.get(i).id.equals(active)){list.setSelection(i);break;}
   if(!tv&&items.get(i).id.equals(anchor)){list.setSelectionFromTop(i,y);break;}
  }
 }
 void backList(){selected=null;query="";render(true);list.setSelectionFromTop(position,offset);}
 void choose(Channel c){
  if(selected!=null&&selected.match.scheduled){note("Maç henüz başlamadı");return;}
  if(c.urls.isEmpty()){note("Yayıncı bilgisi var. Bu bölge için açılabilir kanal adresi yok.");return;}
  current=c;tried.clear();advance();
 }
 void advance(){
  List<String> all=new ArrayList<>(current.urls.keySet());
  all.removeIf(u->tried.contains(u)||NetworkPolicy.expired(u,System.currentTimeMillis()));
  all.sort(Comparator.comparingInt((String u)->-check.height(u))
    .thenComparingInt(u->check.valid(u)==null?-current.urls.get(u):-check.valid(u).rate));
  if(all.isEmpty()){stopVideo();note("Bu kanal için açılabilir 1080p veya üzeri yayın bulunamadı");return;}
  String url=all.get(0);tried.add(url);
  int token=++playId;stopped=false;ready=false;label=current.name;preparedStream=url;
  page.setVisibility(View.GONE);cinema.setVisibility(View.VISIBLE);reveal();
  mask.setVisibility(View.VISIBLE);pause.requestFocus();quality.setText(label+"  ·  Denetleniyor…");
  getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  screen.setSystemUiVisibility(5894);
  engine.stop();engine.setVolume(0);
  engine.setTrackSelectionParameters(engine.getTrackSelectionParameters().buildUpon().clearOverridesOfType(C.TRACK_TYPE_VIDEO)
    .setViewportSize(Integer.MAX_VALUE,Integer.MAX_VALUE,true).setMinVideoSize(0,1080).setForceHighestSupportedBitrate(true).build());
  engine.setMediaItem(MediaItem.fromUri(url));engine.prepare();engine.play();
  handler.postDelayed(()->{if(playId==token&&!ready&&!stopped)failed();},15000);
 }
 void failed(){
  if(stopped)return;
  check.record(preparedStream,0,0);
  int token=++playId;ready=false;engine.setVolume(0);mask.setVisibility(View.VISIBLE);
  handler.post(()->{if(playId==token&&!stopped)advance();});
 }
 void setupPlayer(){
  cinema=new FrameLayout(this);cinema.setBackgroundColor(Color.BLACK);cinema.setVisibility(View.GONE);screen.addView(cinema,-1,-1);
  surface=new SurfaceView(this);cinema.addView(surface,new FrameLayout.LayoutParams(-1,-1,17));
  mask=new View(this);mask.setBackgroundColor(Color.BLACK);cinema.addView(mask,-1,-1);
  engine=PlaybackService.acquire(this);engine.setVideoSurfaceView(surface);engine.addListener(this);
  frameSync=new TvFrameSync(surface,engine,matchFps());
  controls=box(true);controls.setPadding(dp(14),dp(12),dp(14),dp(20));controls.setBackgroundColor(0xd5101019);
  quality=txt("",15,TEXT,true);controls.addView(quality);
  outputs=box(false);controls.addView(outputs,-1,dp(62));
  flex(outputs,button("Geri",this::stopVideo),46);
  pause=button("Duraklat",()->{if(engine.getPlayWhenReady())engine.pause();else{engine.seekToDefaultPosition();engine.play();}reveal();});
  flex(outputs,pause,46);
  flex(outputs,button("Sonraki",()->{if(current.urls.size()>tried.size())advance();else note("Başka kaynak yok");}),46);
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
  int x=Math.min(w,(int)(h*ratio)),y=Math.min(h,(int)(w/ratio));
  if(surface.getLayoutParams().width!=x||surface.getLayoutParams().height!=y)surface.setLayoutParams(new FrameLayout.LayoutParams(x,y,17));
 }
 @Override public void onTracksChanged(Tracks tracks){
  if(stopped)return;
  TrackSelectionOverride override=MatchTracks.highest(tracks);
  if(override!=null)engine.setTrackSelectionParameters(engine.getTrackSelectionParameters().buildUpon().setOverrideForType(override).build());
 }
 @Override public void onVideoSizeChanged(VideoSize size){
  if(stopped||size.height<=0)return;
  if(size.height<1080||size.width<size.height){failed();return;}
  fit(size);mask.setVisibility(View.GONE);
  check.record(preparedStream,size.height,0);
  quality.setText(label+"  ·  "+size.width+" × "+size.height);
 }
 @Override public void onRenderedFirstFrame(){
  if(stopped||engine.getVideoSize().height<1080||engine.getVideoSize().width<engine.getVideoSize().height)return;
  ready=true;engine.setVolume(1);reveal();
 }
 @Override public void onPlaybackStateChanged(int state){
  if(stopped)return;
  if(state==Player.STATE_ENDED){failed();return;}
  if(state==Player.STATE_BUFFERING&&ready){
   int token=playId;
   handler.postDelayed(()->{if(playId==token&&!stopped&&engine.getPlayWhenReady()&&engine.getPlaybackState()==Player.STATE_BUFFERING)failed();},15000);
  }
 }
 @Override public void onPlayWhenReadyChanged(boolean play,int reason){pause.setText(play?"Duraklat":"Oynat");}
 @Override public void onPlayerError(PlaybackException e){failed();}
 void stopVideo(){
  stopped=true;ready=false;playId++;engine.stop();engine.clearMediaItems();
  getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);screen.setSystemUiVisibility(0);
  cinema.setVisibility(View.GONE);page.setVisibility(View.VISIBLE);render(false);
  if(foreground){handler.removeCallbacks(cycle);handler.postDelayed(cycle,1000);}
 }
 @Override public boolean dispatchKeyEvent(KeyEvent e){
  if(!stopped&&e.getAction()==KeyEvent.ACTION_DOWN&&controls.getVisibility()!=View.VISIBLE&&
   (e.getKeyCode()>=19&&e.getKeyCode()<=23||e.getKeyCode()==66)){reveal();pause.requestFocus();return true;}
  return super.dispatchKeyEvent(e);
 }
 @Override public void onBackPressed(){
  if(!stopped)stopVideo();else if(!query.isEmpty()){query="";render(true);}else if(selected!=null)backList();else super.onBackPressed();
 }
 @Override protected void onResume(){
  super.onResume();foreground=true;frameSync.visible(true);background=false;MatchScanService.end(this);
  if(stopped)load(false);else reveal();
 }
 @Override protected void onUserLeaveHint(){
  super.onUserLeaveHint();
  if(!tv&&ready&&!stopped&&engine.isPlaying()&&getPackageManager().hasSystemFeature("android.software.picture_in_picture")){
   try{enterPictureInPictureMode(new PictureInPictureParams.Builder().setAspectRatio(new android.util.Rational(16,9)).build());}catch(RuntimeException ignored){}
  }
 }
 @Override public void onPictureInPictureModeChanged(boolean enabled,Configuration config){
  super.onPictureInPictureModeChanged(enabled,config);
  if(enabled)controls.setVisibility(View.GONE);else if(!stopped)reveal();
 }
 void stopBackgroundScan(){background=false;handler.removeCallbacks(cycle);}
 @Override protected void onPause(){
  if(loading&&stopped&&!isFinishing())background=MatchScanService.begin(this);
  foreground=false;handler.removeCallbacks(cycle);super.onPause();
 }
 @Override protected void onStop(){
  if(!stopped)stopVideo();
  frameSync.visible(false);super.onStop();
 }
 @Override protected void onDestroy(){
  MatchScanService.end(this);store.close();check.close();catalogPool.shutdownNow();handler.removeCallbacksAndMessages(null);
  if(cast!=null)cast.close();frameSync.close();engine.removeListener(this);engine.stop();engine.clearVideoSurfaceView(surface);PlaybackService.detach();
  super.onDestroy();
 }
 static int sampleDecision(int required,int measured,byte[] previous,byte[] current,int retries){
  if(!LiveGate.fullHd(required)||measured<required||current==null)return -1;
  if(previous==null)return 0;
  if(!Arrays.equals(previous,current))return 1;
  return retries>0?0:-1;
 }
}
