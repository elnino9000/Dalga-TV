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

import java.time.*;
import java.time.format.DateTimeFormatter;
import static app.dalgatv.izle.BroadcastGuide.*;

public class Main extends androidx.fragment.app.FragmentActivity implements Player.Listener {
 static final int BG=0xff101019,PANEL=0xff202031,TEXT=0xfff7f6ff,MUTED=0xffb5b4c9,LILAC=0xffc2acff,GREEN=0xff71f2c4;
 final Handler handler=new Handler(Looper.getMainLooper());
 boolean resumed;
 GuideStore store;
 GuideStore.Result data=new GuideStore.Result();
 SignalCheck check;
 boolean tv,foreground,loading,ready,stopped=true;
 int tab,playId,position,offset;
 boolean allTv,archive,freshEntry=true;
 final List<String> spares=new ArrayList<>();
 LinearLayout scope;
 final Map<String,Channel> visibleChannels=new LinkedHashMap<>();

 String query="",label="",preparedStream="",error="";
 Game selected;
 Channel current;
 Set<String> tried=new HashSet<>();
 SharedPreferences prefs;
 LinearLayout page,nav,outputs,controls,quick;
 HorizontalScrollView rail;
 String quickKey="";
 FrameLayout screen,cinema;
 AlertDialog picker;
 ListView list;
 TextView heading,sub,empty,quality,pause,refresh,stationTitle,resize;
 ProgressBar busy;
 boolean fill,frameSeen;
 int sizeToken;
 View mask;
 SurfaceView surface;
 TvFrameSync frameSync;
 ExoPlayer engine;
 CastOutput cast;
 final ArrayList<Row> items=new ArrayList<>();
 final Runnable cycle=()->load(false);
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
  TextView brand=txt("lydia",27,TEXT,true);brand.setLetterSpacing(-.05f);
  top.addView(brand);TextView live=txt("  ● LIVE  ",11,GREEN,true);live.setBackground(pill(0xff163731,9));live.setGravity(17);
  LinearLayout.LayoutParams badge=new LinearLayout.LayoutParams(-2,dp(24));badge.leftMargin=dp(8);top.addView(live,badge);
  top.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));
  refresh=button("↻",()->load(true));refresh.setTextSize(24);refresh.setContentDescription("Yenile");
  top.addView(refresh,dp(46),dp(44));top.addView(button("Ara",this::search),-2,dp(44));
  top.addView(button("•••",this::settings),-2,dp(44));page.addView(top,-1,dp(48));
  nav=box(false);page.addView(nav,-1,dp(68));
  String[] names={"Rehber","Takvim","Canlı TV"};
  for(int i=0;i<3;i++){int n=i;flex(nav,button(names[i],()->{tab=n;selected=null;query="";render(true);}),46);}
  heading=txt("",tv?27:24,TEXT,true);heading.setMaxLines(2);heading.setEllipsize(android.text.TextUtils.TruncateAt.END);
  sub=txt("",13,MUTED,false);sub.setPadding(0,dp(5),0,dp(10));page.addView(heading);page.addView(sub);
  scope=box(false);
  flex(scope,button("Yayıncılar",()->{archive=false;allTv=false;render(true);}),40);
  flex(scope,button("Tüm TV",()->{archive=false;allTv=true;render(true);}),40);
  flex(scope,button("Arşiv",()->{archive=true;allTv=false;render(true);}),40);
  page.addView(scope,-1,dp(50));
  rail=new HorizontalScrollView(this);quick=box(false);rail.addView(quick);
  rail.setHorizontalScrollBarEnabled(false);page.addView(rail,-1,dp(64));
  list=new ListView(this);list.setDivider(null);GradientDrawable ring=pill(0x126ef5c3,17);ring.setStroke(dp(2),GREEN);
  list.setSelector(ring);list.setDrawSelectorOnTop(true);
  list.setAdapter(adapter);list.setOnItemClickListener((p,v,i,id)->{if(i<items.size())items.get(i).action.run();});
  list.setOnItemLongClickListener((parent,v,i,id)->{
   if(i<0||i>=items.size())return false;
   Channel c=visibleChannels.get(items.get(i).id);
   if(c==null||check.ready(c).isEmpty())return false;
   showAlternatives(c);return true;
  });
  empty=txt("",16,MUTED,false);empty.setGravity(17);
  FrameLayout body=new FrameLayout(this);body.addView(list);body.addView(empty);list.setEmptyView(empty);
  page.addView(body,new LinearLayout.LayoutParams(-1,0,1));
  setupPlayer();render(true);
 }
 void load(boolean force){
  if(force)freshEntry=true;
  if(loading||!foreground)return;
  boolean refreshSources=freshEntry;
  freshEntry=false;
  if(refreshSources&&stopped){closePicker();check.restart();}
  loading=true;refresh.setText("…");handler.removeCallbacks(cycle);
  if(refreshSources)render(false);
  GuideStore owner=store;
  owner.load(refreshSources,instant->runOnUiThread(()->{
   if(!foreground||owner!=store)return;
   if(!isDestroyed()&&data.date==0&&selected==null&&stopped){
    if(instant.guide.broadcasters.isEmpty())instant.guide.broadcasters.putAll(data.guide.broadcasters);
    data=instant;render(false);
   }
  }),result->runOnUiThread(()->{
   if(!foreground||owner!=store||isDestroyed()||isFinishing())return;
   loading=false;refresh.setText("↻");
   if(freshEntry&&foreground){load(true);return;}
   error=result.success?"":"Veri alınamadı";
   if(result.success||data.date==0||!result.guide.games.isEmpty()||!result.guide.broadcasters.isEmpty()){
    if(result.pool.isEmpty()&&!refreshSources)result.pool.putAll(data.pool);
    data=result;
    scanStations();
    if(selected!=null){
     Feeds.Match hit=data.guide.index.guide(selected.match);
     selected=hit==null?null:data.guide.lookup.get(hit);
    }
   }
   if(!result.success&&data!=result){
    scanStations();
   }
   if(stopped)render(false);
   updatePicker();resumeRecovery();
   if(foreground)handler.postDelayed(cycle,stopped?35000:90000);
  }));
 }
 void scanStations(){
  if(!foreground)return;
  if(!stopped&&current!=null){
   if(ready&&engine.isPlaying()&&engine.getVideoSize().height>=1080)
    check.record(preparedStream,engine.getVideoSize().height,0);
   Channel latest=data.guide.broadcasters.get(current.id);
   if(latest==null)latest=data.pool.get(current.id);
   if(latest!=null){
    if(!latest.urls.isEmpty()){
     current=latest;
     spares.retainAll(latest.urls.keySet());
    }
    Channel backups=new Channel(current.name,current.region);
    backups.urls.putAll(current.urls);backups.urls.remove(preparedStream);
    check.scan(Collections.singletonList(backups));
   }
   return;
  }
  Channel first=data.guide.broadcasters.get(FIRST);
  if(first!=null)check.scan(Collections.singletonList(first));
  check.scan(data.guide.liveChannels());
  check.scan(data.guide.broadcasters.values());
 }
 void search(){
  EditText input=new EditText(this);input.setSingleLine();input.setText(query);input.setHint("Takım, ülke veya kanal");
  dialog().setTitle("Rehberde ara").setView(input).setPositiveButton("Ara",(d,w)->{query=input.getText().toString().trim();render(true);})
   .setNeutralButton("Temizle",(d,w)->{query="";render(true);}).show();
 }
 void settings(){
  dialog().setTitle("Lydia Live  ·  11.2").setItems(new String[]{"M3U listesi ekle","Kişisel listeleri kaldır","Kare hızı uyumu  ·  "+(matchFps()?"Açık":"Kapalı"),"Rehber durumu"},(d,i)->{
   if(i==0)try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION),11);}
   catch(Exception e){note("Dosya seçici bulunamadı");}
   if(i==1)dialog().setTitle("Tüm kişisel listeler kaldırılsın mı?").setMessage("Cihazdaki dosyalar korunur.").setPositiveButton("Kaldır",(x,y)->documents(null)).setNegativeButton("Vazgeç",null).show();
   if(i==2){toggleFps();note(matchFps()?"Uyum açık":"Uyum kapalı");}
   if(i==3){
    Collection<Channel> stations=data.guide.broadcasters.values();
    int linked=0,verified=0,sources=0;
    for(Channel c:stations){
     if(!c.urls.isEmpty())linked++;
     int count=check.allReady(c,Collections.emptySet()).size();
     if(count>0){verified++;sources+=count;}
    }
    dialog().setTitle("Kaynak durumu").setMessage(stations.size()+" bölgesel yayıncı\n"+linked+" adres eşleşmesi\n"+verified+" doğrulanmış kanal · "+sources+" kaynak\n"+check.pending.size()+" bekleyen ölçüm\n\n"+data.guides+" rehber yanıtı\n"+data.failed+" erişim sorunu\n"+data.pool.size()+" kanal kaydı\n\n"+error).setPositiveButton("Tamam",null).show();
   }
  }).show();
 }
 void documents(Intent selection){
  Set<String> docs=GuideStore.documents(prefs);
  if(selection==null){
   for(String doc:docs)try{getContentResolver().releasePersistableUriPermission(android.net.Uri.parse(doc),Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}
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
  prefs.edit().remove("personal").putStringSet("playlists",docs).apply();load(true);
 }
 @Override protected void onActivityResult(int id,int result,Intent data){
  super.onActivityResult(id,result,data);if(id==11&&result==RESULT_OK&&data!=null)documents(data);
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
 boolean matchGame(Game g){
  Feeds.Match m=g.match;
  if(matches(m.home+" "+m.away+" "+m.country+" "+m.league))return true;
  for(Channel c:g.channels.values())if(matches(c.searchText()))return true;
  return false;
 }
 String programme(Game g){
  List<Channel> names=new ArrayList<>(g.channels.values());
  names.remove(g.backup);
  names.sort(Comparator.comparingInt((Channel c)->-check.best(c))
   .thenComparingInt(c->"tr".equals(c.region)?0:1).thenComparingInt(c->-c.guides.size()));
  if(names.isEmpty())return "";
  Channel first=names.get(0);
  return "\n"+first.name+" · "+first.country()+(names.size()>1?"  +"+(names.size()-1):"");
 }
 void shortcuts(){
  List<Channel> stations=check.verified(data.guide.liveStations.values());
  stations.removeIf(c->!matches(c.searchText()));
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
    showAlternatives(station);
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
  items.clear();visibleChannels.clear();shortcuts();
  scope.setVisibility(tab==2?View.VISIBLE:View.GONE);
  for(int i=0;i<scope.getChildCount();i++){
   TextView control=(TextView)scope.getChildAt(i);
   boolean on=i==(archive?2:allTv?1:0);
   control.setBackground(states(on?GREEN:PANEL));control.setTextColor(on?BG:TEXT);
  }
  int measuring=0,playable=0;
  for(int i=0;i<3;i++){
   TextView v=(TextView)nav.getChildAt(i);v.setBackground(states(i==tab?LILAC:PANEL));v.setTextColor(i==tab?BG:TEXT);
  }
  heading.setText(selected!=null?"‹  "+selected.match.home+" – "+selected.match.away:tab==0?"Maç rehberi":tab==1?"Önümüzdeki 24 saat":"Canlı TV");
  heading.setOnClickListener(v->{if(selected!=null)backList();});heading.setFocusable(selected!=null);
  if(selected==null&&tab!=2){
   for(Game g:data.guide.games){
    Feeds.Match m=g.match;
    if(m.scheduled!=(tab==1)||!matchGame(g))continue;
    List<Channel> available=check.verified(g.channels.values());
    int count=available.size();
    boolean scanning=false;
    for(Channel c:g.channels.values())if(!Collections.disjoint(check.pending,c.urls.keySet()))scanning=true;
    String tag=count>0?"▶ "+check.best(available.get(0))+"p\n"+count+(m.scheduled?" kanal":" yayın"):scanning?"Ölçülüyor":g.channels.size()>0?"Rehber  ›":"Bekliyor";
    items.add(new Row(ScoreBoard.key(m),m.league+"  ·  "+time(m)+programme(g),m.home+"\n"+m.away,tag,count>0?GREEN:LILAC,()->open(g)));
   }
  }else{
   Map<String,Channel> source=selected!=null?selected.channels:data.guide.broadcasters;
   if(selected==null&&allTv){
    source=new LinkedHashMap<>(data.pool);
    for(Channel c:data.guide.broadcasters.values())if(!c.urls.isEmpty()||FIRST.equals(c.id))source.put(c.id,c);
   }
   ArrayList<Channel> channels=new ArrayList<>(source.values());
   channels.removeIf(c->!matches(c.searchText()));
   if(foreground&&!loading){
    if(selected==null&&allTv)check.scan(channels,true);
    else if(reset||selected!=null)check.scan(channels);
   }
   if(selected==null){
    for(Channel c:channels)if(!Collections.disjoint(c.urls.keySet(),check.pending))measuring++;
    if(allTv)channels.removeIf(c->!FIRST.equals(c.id)&&check.best(c)<1080);
    else if(!archive)channels.removeIf(c->!FIRST.equals(c.id)&&c.guides.isEmpty()&&check.best(c)<1080&&query.isEmpty());
   }
   channels.sort(Comparator.comparingInt((Channel c)->selected==null&&FIRST.equals(c.id)?0:1)
    .thenComparingInt(c->-check.best(c))
    .thenComparingInt(c->c.urls.isEmpty()?2:c.region.equals("tr")?0:1)
    .thenComparingInt(c->-c.guides.size()));
   for(Channel c:channels){
    int height=check.best(c);if(height>=1080)playable++;
    boolean pending=c.urls.keySet().stream().anyMatch(u->check.pending.contains(u));
    int count=check.allReady(c,Collections.emptySet()).size();
    String tag=height>0?"▶ "+height+"p"+(count>1?"\n"+count+" bağlantı":""):pending||loading?"Ölçülüyor":c.urls.isEmpty()?"Adres yok":"Teyitsiz";
    visibleChannels.put(c.id,c);
    String meta=selected!=null&&c==selected.backup?"Maç kaynağı":c.country();
    if(selected!=null&&selected.match.scheduled)meta+="  ·  Maç başlamadı";
    if(!c.guides.isEmpty())meta+="  ·  "+String.join(" • ",c.guides);
    items.add(new Row(c.id,meta,c.name,tag,height>0?GREEN:c.urls.isEmpty()?MUTED:LILAC,()->showAlternatives(c)));
   }
  }
  String hint=selected!=null?"kanal  ·  "+time(selected.match):tab==2?(archive?"kayıtlı yayıncı":allTv?"kanal · 1080p+":"yayıncı · "+playable+" izlenebilir")+(measuring>0?" · "+measuring+" ölçülüyor":""):"maç";
  sub.setText(items.size()+" "+hint+(query.isEmpty()?"":"  ·  "+query)+(error.isEmpty()?"":"  ·  "+error));
  empty.setText(!query.isEmpty()?"Aramayla eşleşen sonuç yok":selected!=null?"Yayıncı bilgisi henüz gelmedi":loading||data.date==0&&error.isEmpty()?"Rehber hazırlanıyor…":!error.isEmpty()?error:tab==0?"Şu an canlı maç yok":"Kayıt bulunamadı");
  if(tab==2&&archive&&items.isEmpty()&&query.isEmpty()&&!loading)empty.setText("Henüz kayıtlı yayıncı yok");
  if(tab==2&&!archive&&!allTv&&items.isEmpty()&&!loading)empty.setText("Eşleşen yayıncı yok");
  if(tab==2&&allTv&&items.isEmpty()&&error.isEmpty())empty.setText(
    loading||measuring>0?"Kanalların görüntü kalitesi ölçülüyor…":
    !query.isEmpty()?"Bu aramada 1080p yayın doğrulanmadı":
    "Şu an 1080p veya üzeri yayın doğrulanmadı");
  adapter.notifyDataSetChanged();
  if(reset)list.setSelection(0);
  else for(int i=0;i<items.size();i++){
   if(tv&&list.hasFocus()&&items.get(i).id.equals(active)){list.setSelection(i);break;}
   if(!tv&&items.get(i).id.equals(anchor)){list.setSelectionFromTop(i,y);break;}
  }
 }
 void backList(){selected=null;query="";render(true);list.setSelectionFromTop(position,offset);}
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
   if(picked.urls.isEmpty()){closePicker();load(true);return;}
   check.retry(picked);updatePicker();
  });
  if(!stopped&&ready&&engine.isPlaying()&&engine.getVideoSize().height>=1080)
   check.record(preparedStream,engine.getVideoSize().height,0);
  check.scan(Collections.singletonList(c));updatePicker();
 }
 void updatePicker(){
  if(picker==null||picked==null||!picker.isShowing())return;
  Channel c=stopped?visibleChannels.get(picked.id):current;
  if(c==null&&stopped&&tab==0&&selected==null)c=data.guide.liveStations.get(picked.id);
  if(c==null&&stopped&&tab==2)c=data.guide.broadcasters.get(picked.id);
  if(c==null&&stopped&&tab==2&&allTv)c=data.pool.get(picked.id);
  if(c==null||!c.id.equals(picked.id)){closePicker();return;}
  picked=c;
  List<String> links=check.allReady(c,Collections.emptySet());
  int pending=0;List<String> probes=new ArrayList<>();
  Map<String,Integer> failed=new LinkedHashMap<>();
  for(String url:c.urls.keySet()){
   SignalCheck.Signal signal=check.valid(url);
   if(check.pending.contains(url))pending++;
   else if(check.canMeasure(url))probes.add(url);
   else if(signal==null||signal.height<1080){
    String reason=NetworkPolicy.expired(url,System.currentTimeMillis())?"Adres süresi doldu":signal==null?"Ölçüm bekliyor":signal.reason;
    failed.merge(reason,1,Integer::sum);
   }
  }
  probes.sort(Comparator.comparingInt((String url)->-check.results.get(url).decoderTarget));
  StringBuilder signature=new StringBuilder();
  for(String url:links){
   SignalCheck.Signal s=check.results.get(url);
   signature.append(url).append('|').append(s.height).append('|').append(s.rate).append('|').append(check.history.summary(url));
  }
  String key=signature.toString()+probes+pending+failed.toString()+preparedStream+loading;
  if(menuKey.equals(key))return;
  menuKey=key;
  View focus=choices.findFocus();Object tag=focus==null?null:focus.getTag();
  choices.removeAllViews();
  TextView heading=txt(c.name,tv?24:21,TEXT,true);choices.addView(heading);
  String status=links.size()+" bağlantı  ·  "+check.ready(c).size()+" sunucu";
  if(pending>0)status+="  ·  "+pending+" ölçülüyor";
  TextView summary=txt(c.country()+"  ·  "+status,13,LILAC,true);
  summary.setPadding(0,dp(6),0,dp(14));choices.addView(summary);
  Map<String,Integer> hosts=new LinkedHashMap<>();
  for(String url:links){
   SignalCheck.Signal signal=check.results.get(url);
   String host=check.host(url);
   boolean extra=hosts.containsKey(host);
   hosts.putIfAbsent(host,hosts.size()+1);
   boolean playing=!stopped&&preparedStream.equals(url);
   String info="Sunucu "+hosts.get(host)+(extra?"  ·  Yedek":"")+(signal.rate>0?"  ·  "+signal.rate+" kbps":"");
   TextView row=button((playing?"●  İzleniyor   ":"▶   ")+signal.height+"p\n"+info,()->{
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
  recovering=false;renewed=false;current=c;requested=url;tried.clear();
  spares.clear();spares.addAll(check.allReady(c,Collections.emptySet()));advance();
 }
 List<String> alternatives(){
  List<String> all=check.allReady(current,tried);
  // Keep the session's tested backups
  // beyond the UI freshness window, but never reuse expired signed links.
  for(String u:spares)if(!tried.contains(u)&&!all.contains(u)&&check.valid(u)==null
    &&!NetworkPolicy.expired(u,System.currentTimeMillis()))all.add(u);
  return all;
 }
 boolean recovering,renewed;
 void resumeRecovery(){
  if(!recovering||stopped||!foreground||loading)return;
  if(!alternatives().isEmpty()){recovering=false;advance();return;}
  if(Collections.disjoint(check.pending,current.urls.keySet())){
   recovering=false;stopVideo();note("Yeni bir 1080p kaynak doğrulanamadı");
  }
 }
 void advance(){
  List<String> all=alternatives();
  if(requested!=null&&(all.remove(requested)||check.canMeasure(requested)))all.add(0,requested);
  requested=null;
  if(all.isEmpty()){
   if(renewed||!foreground||!data.guide.broadcasters.containsKey(current.id)&&!data.pool.containsKey(current.id)){
    stopVideo();note("Başka 1080p kaynak doğrulanamadı");return;
   }
   renewed=true;recovering=true;ready=false;int recoveryId=++playId;
   engine.stop();mask.setVisibility(View.VISIBLE);quality.setText(label+"  ·  Yeni kaynak aranıyor…");
   load(true);
   handler.postDelayed(()->{
    if(recovering&&playId==recoveryId){stopVideo();note("Kaynak yenileme zaman aşımına uğradı");}
   },45000);
   return;
  }
  String url=all.get(0);tried.add(url);
  int token=++playId;stopped=false;ready=false;label=current.name;preparedStream=url;
  page.setVisibility(View.GONE);cinema.setVisibility(View.VISIBLE);reveal();
  frameSeen=false;sizeToken++;stationTitle.setText(label);
  mask.setVisibility(View.VISIBLE);busy.setVisibility(View.VISIBLE);pause.requestFocus();quality.setText("Görüntü kontrol ediliyor…");
  getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  screen.setSystemUiVisibility(5894);
  engine.stop();engine.setVolume(0);
  engine.setTrackSelectionParameters(engine.getTrackSelectionParameters().buildUpon().clearOverridesOfType(C.TRACK_TYPE_VIDEO)
    .setViewportSize(Integer.MAX_VALUE,Integer.MAX_VALUE,true).setMinVideoSize(0,1080).setForceHighestSupportedBitrate(true).build());
  engine.setMediaItem(MediaItem.fromUri(url));engine.prepare();engine.play();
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
  engine=PlaybackService.acquire(this);engine.setVideoSurfaceView(surface);engine.addListener(this);
  frameSync=new TvFrameSync(surface,engine,matchFps());
  busy=new ProgressBar(this);
  busy.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(GREEN));
  cinema.addView(busy,new FrameLayout.LayoutParams(dp(42),dp(42),Gravity.CENTER));
  controls=box(true);controls.setPadding(dp(tv?36:16),dp(36),dp(tv?36:16),dp(tv?26:16));
  controls.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
    new int[]{0x00101019,0xbc090913,0xf0090912}));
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
  flex(outputs,button("‹  Geri",this::stopVideo),48);
  pause=button("Duraklat",()->{if(engine.getPlayWhenReady())engine.pause();else{engine.seekToDefaultPosition();engine.play();}reveal();});
  pause.setBackground(states(GREEN));pause.setTextColor(BG);pause.setPadding(0,0,0,0);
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
  TrackSelectionOverride override=MatchTracks.highest(tracks);
  if(override!=null)engine.setTrackSelectionParameters(engine.getTrackSelectionParameters().buildUpon().setOverrideForType(override).build());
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
 void showFrame(){
  check.record(preparedStream,engine.getVideoSize().height,0);
  mask.setVisibility(View.GONE);busy.setVisibility(View.GONE);
  ready=true;engine.setVolume(1);reveal();
  int stable=playId;
  handler.postDelayed(()->{if(!stopped&&ready&&stable==playId){renewed=false;tried.clear();tried.add(preparedStream);}},60000);
 }
 @Override public void onPlaybackStateChanged(int state){
  if(stopped)return;
  if(state==Player.STATE_BUFFERING)busy.setVisibility(View.VISIBLE);
  if(state==Player.STATE_READY&&ready&&mask.getVisibility()!=View.VISIBLE)busy.setVisibility(View.GONE);
  if(state==Player.STATE_ENDED){failed();return;}
  if(state==Player.STATE_BUFFERING&&ready){
   int token=playId;
   handler.postDelayed(()->{if(playId==token&&!stopped&&engine.getPlayWhenReady()&&engine.getPlaybackState()==Player.STATE_BUFFERING)failed();},15000);
  }
 }
 @Override public void onPlayWhenReadyChanged(boolean play,int reason){pause.setText(play?"Duraklat":"Oynat");}
 @Override public void onPlayerError(PlaybackException e){failed();}
 void stopVideo(){
  closePicker();fill=false;resize.setText("Sığdır");recovering=false;stopped=true;ready=false;playId++;engine.stop();engine.clearMediaItems();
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
 void pauseScanning(){
  foreground=false;loading=false;freshEntry=true;
  handler.removeCallbacks(cycle);
  closePicker();
  if(!store.closed)store.close();
  if(!check.closed)check.close();
 }
 void resumeScanning(){
  if(!resumed||foreground||isFinishing()||isDestroyed()||isInPictureInPictureMode())return;
  PowerManager power=getSystemService(PowerManager.class);
  KeyguardManager lock=getSystemService(KeyguardManager.class);
  if(power!=null&&!power.isInteractive()||lock!=null&&lock.isKeyguardLocked())return;
  if(store.closed)createScanners();
  foreground=true;
  load(false);
 }
 @Override protected void onResume(){
  super.onResume();resumed=true;frameSync.visible(true);resumeScanning();
  if(!stopped)reveal();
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
  resumed=false;pauseScanning();super.onPause();
 }
 @Override protected void onStop(){
  resumed=false;pauseScanning();
  if(!stopped)stopVideo();
  frameSync.visible(false);super.onStop();
 }
 @Override protected void onDestroy(){
  resumed=false;pauseScanning();unregisterReceiver(screenState);handler.removeCallbacksAndMessages(null);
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
