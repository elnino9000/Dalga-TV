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

public class Main extends Activity {
 final int bg=0xff050507,panel=0xff202025,mint=0xff50d9ff,gray=0xffb4b4bf;
 LinearLayout root,top,buttons,controls;
 ScreenVideo video;
 FrameLayout player;
 TextView title,info,channels,football,star,notice,again;
 EditText search;
 ListView list;
 SharedPreferences prefs;
 boolean sports,only;
 int active=-1;
 String filter="";
 ArrayList<String[]> all=new ArrayList<>(),games=new ArrayList<>(),shown=new ArrayList<>();
 Handler timer=new Handler(Looper.getMainLooper());
 int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 LinearLayout line(boolean column){LinearLayout l=new LinearLayout(this);l.setOrientation(column?1:0);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
 TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextColor(color);t.setTextSize(size);if(size>=15)t.setTypeface(Typeface.DEFAULT_BOLD);t.setGravity(Gravity.CENTER_VERTICAL);t.setPadding(dp(10),dp(5),dp(10),dp(5));return t;}
 void style(TextView t,boolean selected){GradientDrawable b=new GradientDrawable();b.setColor(selected?mint:panel);b.setCornerRadius(dp(16));t.setBackground(b);t.setTextColor(selected?bg:Color.WHITE);}
 TextView button(String s,View.OnClickListener fn){TextView t=text(s,15,Color.WHITE);t.setTypeface(Typeface.DEFAULT_BOLD);t.setGravity(Gravity.CENTER);style(t,false);t.setOnClickListener(fn);t.setFocusable(true);return t;}
 void flex(LinearLayout l,View v,int h){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(h),1);p.setMargins(dp(3),dp(4),dp(3),dp(4));l.addView(v,p);}
 String norm(String s){return Feeds.norm(s);}
 public void onCreate(Bundle b){
  super.onCreate(b);
  prefs=getSharedPreferences("tv",MODE_PRIVATE);
  try(Scanner sc=new Scanner(getAssets().open("leagues.txt"),"UTF-8")){while(sc.hasNextLine())leagues.add(sc.nextLine());}catch(Exception ignored){}
  root=line(true);root.setBackgroundColor(bg);setContentView(root);
  if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((view,in)->{
   android.graphics.Insets v=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
   if(full)view.setPadding(0,0,0,0);else view.setPadding(v.left,v.top,v.right,v.bottom);return in;});
  top=line(false);root.addView(top,-1,dp(48));
  title=text("Dalga TV",26,Color.WHITE);title.setTypeface(Typeface.DEFAULT_BOLD);flex(top,title,44);
  star=button("☆ Favoriler",v->{only=!only;style(star,only);filter="";search.setText("");refresh();});top.addView(star,-2,dp(38));
  TextView add=button("Listeler",v->chooseList());add.setId(1240);top.addView(add,-2,dp(38));
  player=new FrameLayout(this);player.setBackgroundColor(Color.BLACK);root.addView(player);
  setupPlayer();
  controls=line(true);root.addView(controls,new LinearLayout.LayoutParams(-1,0,1));
  info=text("Kanal seçerek izlemeye başla",15,mint);info.setSingleLine();controls.addView(info,-1,dp(34));
  buttons=line(false);controls.addView(buttons);
  channels=button("TR Kanallar",v->tab(false));football=button("Canlı Maçlar",v->tab(true));flex(buttons,football,44);flex(buttons,channels,44);
  LinearLayout bar=line(false);controls.addView(bar);
  search=new EditText(this);search.setSingleLine();search.setTextSize(15);search.setHintTextColor(gray);search.setTextColor(Color.WHITE);
  search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int b,int c){}public void onTextChanged(CharSequence s,int a,int b,int c){}public void afterTextChanged(Editable s){refresh();}});
  flex(bar,search,44);TextView groups=button("Kategori ▾",v->{
   if(sports){schedule();return;}
   ArrayList<String> g=new ArrayList<>();g.add("Tümü");for(String[] a:all)if(!g.contains(a[1]))g.add(a[1]);
   new AlertDialog.Builder(this).setTitle("Kategoriler").setItems(g.toArray(new String[0]),(d,i)->{filter=i==0?"":g.get(i);refresh();}).show();
  });bar.addView(groups,-2,dp(40));groups.setId(1234);
  notice=text("",12,gray);controls.addView(notice);
  list=new ListView(this);controls.addView(list,new LinearLayout.LayoutParams(-1,0,1));list.setPadding(dp(9),dp(5),dp(9),dp(8));list.setDivider(new android.graphics.drawable.ColorDrawable(bg));list.setDividerHeight(dp(8));
  list.setAdapter(new BaseAdapter(){
   public int getCount(){return shown.size();}public Object getItem(int i){return shown.get(i);}public long getItemId(int i){return i;}
   public View getView(int i,View old,ViewGroup parent){
    String[] a=shown.get(i);int id=Integer.parseInt(a[3]);LinearLayout l=line(false);GradientDrawable card=new GradientDrawable();card.setCornerRadius(dp(19));card.setColor(!sports&&id==active?0xff12384a:0xff19191e);l.setBackground(card);
    if(sports){
     Feeds.Match game=fixtures.get(id);
     LinearLayout teams=line(true);
     TextView league=text((game.turkish()?"TR  ·  ":"")+(game.scheduled?"Program "+game.time:game.time)+"  ·  "+game.score+"   "+game.league,12,mint);league.setSingleLine();league.setEllipsize(TextUtils.TruncateAt.END);teams.addView(league);
     for(String name:new String[]{game.home,game.away}){
      TextView side=text(name,18,Color.WHITE);side.setSingleLine();side.setEllipsize(TextUtils.TruncateAt.END);teams.addView(side);
     }
     l.addView(teams,new LinearLayout.LayoutParams(0,-2,1));l.setPadding(dp(3),dp(6),dp(8),dp(6));
     Map<String,String> streams=direct(game);
     boolean nativeVideo=!streams.isEmpty();
     String first=nativeVideo?streams.keySet().iterator().next():"";
     Map<String,String> ranked=game.ranked();
     final String external=ranked.isEmpty()?"":ranked.values().iterator().next();
     boolean matchWeb=external.startsWith(Feeds.LIVE+"/webplayer")&&!first.startsWith("▶ Listem")&&game.checked.isEmpty();
     final boolean inApp=nativeVideo&&!matchWeb;
     boolean turkishWeb=!ranked.isEmpty()&&norm(ranked.keySet().iterator().next()).matches(".*(turkish|turkce|турецкий).*");
     String caption=!nativeVideo&&external.isEmpty()?"Adaylar":inApp?(first.startsWith("▶ Lig")?"Lig ▶":"▶ "+streams.size()):(external.startsWith("acestream:")?"Ace ↗":(turkishWeb?"TR ":"Web ")+game.web.size()+" ↗");
     View.OnClickListener watch=v->{
      if(inApp)playMatch(game,first,streams);
      else if(!external.isEmpty())open(external);
      else sources(game);
     };
     l.setOnClickListener(watch);l.setOnLongClickListener(v->{sources(game);return true;});
     LinearLayout actions=line(true);
     TextView watchButton=button(caption,watch);style(watchButton,inApp);
     actions.addView(watchButton,dp(82),dp(40));
     TextView more=button("•••",v->sources(game));more.setContentDescription("Tüm kaynaklar");
     more.setBackgroundColor(Color.TRANSPARENT);more.setTextColor(mint);actions.addView(more,dp(82),dp(40));l.addView(actions);
     return l;}
    l.addView(text(String.format(Locale.US,"%02d",id+1),14,mint),dp(50),dp(60));
    LinearLayout col=line(true);TextView n=text(a[0],18,Color.WHITE);n.setSingleLine();n.setEllipsize(TextUtils.TruncateAt.END);col.addView(n);col.addView(text(a[1],12,gray));flex(l,col,64);
    l.setOnClickListener(v->play(id));String key="fav"+id;
    TextView f=text(prefs.getBoolean(key,false)?"★":"☆",25,mint);f.setGravity(Gravity.CENTER);f.setOnClickListener(v->{prefs.edit().putBoolean(key,!prefs.getBoolean(key,false)).apply();refresh();});l.addView(f,dp(54),dp(54));return l;
   }});
  tab(true);resize();loadPersonal(null);loadCatalog();
 }
 Map<String,List<String>> backups=new HashMap<>();
 String catalogStatus="Liste indiriliyor…";
 void applyCatalog(Catalog cat,String status){
  runOnUiThread(()->{if(isDestroyed())return;
   all=cat.rows;intl=cat.international;backups=cat.backups;catalogStatus=status;
   byChannel.clear();domestic.clear();
   for(String[] row:all)for(String link:backups.get(row[2])){index(row[0],link);domestic.add(link);}
   for(String row:intl){String[] fields=row.split("\t",2);index(fields[0],fields[1]);}
   cachedStreams.clear();
   if(active>=0){active=-1;for(String[] row:all)if(row[0].equals(label))active=Integer.parseInt(row[3]);}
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
 void tab(boolean s){seq++;sports=s;player.setVisibility(s&&stopped?8:0);info.setVisibility(s&&stopped?8:0);style(channels,!s);style(football,s);star.setVisibility(s?8:0);findViewById(1240).setVisibility(s?0:8);((TextView)findViewById(1234)).setText(s?"Yenile":"Kategori ▾");search.setHint(s?"Takım ara":"Kanal ara");search.setText("");refresh();if(s&&hasWindowFocus())schedule();}
 LinearLayout strip;
 Icon pause,zoom,screen; TextView quality; int playId;
 boolean full,paused,stopped=true,ready;
 int vw=16,vh=9;
 String playing,label;
 ArrayList<Feeds.Match> fixtures=new ArrayList<>();
 List<String> leagues=new ArrayList<>(),intl=new ArrayList<>();
 class ScreenVideo extends SurfaceView{
  ScreenVideo(){super(Main.this);}
  protected void onMeasure(int w,int h){
   int x=MeasureSpec.getSize(w),y=MeasureSpec.getSize(h);
   if(x==0||y==0){super.onMeasure(w,h);return;}
   int[] size=Directory.frame(x,y,vw,vh,full?aspect:1);
   setMeasuredDimension(size[0],size[1]);
  }
 }
 int aspect;
 class Icon extends View{
  final String type;
  final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
  Icon(String kind,String hint,OnClickListener action){
   super(Main.this);type=kind;setContentDescription(hint);setFocusable(true);setOnClickListener(action);
   setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x44ffffff),null,null));
  }
  protected void onDraw(Canvas c){
   super.onDraw(c);c.save();c.translate(getWidth()/2f,getHeight()/2f);
   float f=getResources().getDisplayMetrics().density;c.scale(f,f);
   pen.setColor(isPressed()||isFocused()?Color.WHITE:mint);pen.setStyle(Paint.Style.FILL);pen.setStrokeWidth(2.2f);pen.setStrokeCap(Paint.Cap.ROUND);
   if(type.equals("pause")){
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
 Icon sound;
 void ratioMenu(){
  String[] names={"Ekrana yay · Kırpmaz, yatay genişletir","Oranı koru · Görüntünün tamamı","Yakınlaştır · Kenarları kırpar"};
  new AlertDialog.Builder(this).setTitle("Görüntü boyutu").setSingleChoiceItems(names,aspect,(d,i)->{
   aspect=i;prefs.edit().putInt("aspect",i).apply();video.requestLayout();reveal();d.dismiss();
  }).show();
 }
 Runnable hide=()->{if(ready&&!paused)strip.setVisibility(View.GONE);};
 void reveal(){strip.setVisibility(View.VISIBLE);pause.invalidate();screen.invalidate();timer.removeCallbacks(hide);timer.postDelayed(hide,3000);}
 void setupPlayer(){

  aspect=prefs.getInt("aspect",0);video=new ScreenVideo();player.addView(video,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
  again=button("▶  İlk kanalı aç",v->{if(playing==null)play(0);else start();});
  player.addView(again,new FrameLayout.LayoutParams(-2,dp(44),Gravity.CENTER));
  strip=line(false);
  strip.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0x00000000,0x78000000,0xb8000000}));
  pause=new Icon("pause","Duraklat veya oynat",v->{
   if(stopped){if(playing==null)play(0);else start();return;}
   if(!ready)return;
   if(paused){engine.play();paused=false;}else{engine.pause();paused=true;}
   reveal();
  });
  strip.addView(pause,dp(48),dp(48));
  strip.addView(new Icon("stop","Durdur",v->halt()),dp(46),dp(48));
  sound=new Icon("sound","Sesi aç veya kapat",v->{
   muted=!muted;float x=muted?0:1;
   engine.setVolume(x);
   sound.invalidate();reveal();
  });
  strip.addView(sound,dp(44),dp(48));
  strip.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));

  quality=button("Kalite",v->{reveal();qualityMenu();});
  quality.setPadding(0,0,0,0);quality.setTextSize(13);quality.setContentDescription("Kaynak ve çözünürlük seç");quality.setBackgroundColor(Color.TRANSPARENT);
  strip.addView(quality,dp(57),dp(48));
  zoom=new Icon("aspect","Görüntü boyutu",v->{reveal();ratioMenu();});
  strip.addView(zoom,dp(46),dp(48));
  screen=new Icon("full","Tam ekran",v->toggle());strip.addView(screen,dp(48),dp(48));
  player.addView(strip,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
  player.setOnClickListener(v->{if(ready&&strip.isShown())strip.setVisibility(View.GONE);else reveal();});
  video.setOnClickListener(v->player.performClick());
  engine=new ExoPlayer.Builder(this).build();
  engine.setVideoSurfaceView(video);
  engine.addListener(new Player.Listener(){
   public void onPlayerError(PlaybackException error){
    if(stopped)return;
    if(error.errorCode==PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW&&!liveRetry){
     liveRetry=true;engine.seekToDefaultPosition();engine.prepare();return;
    }
    nextMatchSource();
   }
   public void onVideoSizeChanged(VideoSize size){
    if(size.width<=0||size.height<=0)return;
    vw=size.width;vh=size.height;video.requestLayout();
    quality.setText(vh+"p");info.setText(label+" · "+vw+"×"+vh+" · "+Feeds.tier(vw,vh));
   }
   public void onRenderedFirstFrame(){
    if(stopped)return;ready=true;again.setVisibility(8);reveal();
   }
   public void onPlaybackStateChanged(int state){
    if(stopped)return;
    if(state==Player.STATE_ENDED){nextMatchSource();return;}
    if(state==Player.STATE_BUFFERING){
     int id=playId;
     timer.postDelayed(()->{if(id==playId&&!stopped&&!paused&&engine.getPlaybackState()==Player.STATE_BUFFERING)nextMatchSource();},16000);
    }
   }
  });
 }
 void halt(){
  playId++;stopped=true;ready=false;paused=false;engine.stop();engine.clearMediaItems();pause.invalidate();again.setText("▶ Yeniden aç");again.setVisibility(0);reveal();
 }
 void qualityMenu(){
  String[] choices={"Otomatik · Uyarlanabilir","En yüksek","En fazla 1080p","En fazla 720p","En fazla 480p"};
  new AlertDialog.Builder(this).setTitle("Görüntü kalitesi").setSingleChoiceItems(choices,prefs.getInt("resolution",0),(d,i)->{
   prefs.edit().putInt("resolution",i).apply();configure(i);d.dismiss();
  }).show();
 }
 void configure(int i){
  int h=i==2?1080:i==3?720:i==4?480:Integer.MAX_VALUE;
  engine.setTrackSelectionParameters(engine.getTrackSelectionParameters().buildUpon().setForceHighestSupportedBitrate(i==1).setMaxVideoSize(Integer.MAX_VALUE,h).build());
 }
 boolean liveRetry;
 void start(){
  liveRetry=false;
  if(playing==null)return;
  player.setVisibility(0);info.setVisibility(0);
  stopped=true;engine.stop();ready=false;paused=false;again.setText("Bağlanıyor…");again.setVisibility(0);
  quality.setText("Auto");info.setText(label);reveal();refresh();
  int token=++playId;stopped=false;
  configure(prefs.getInt("resolution",0));
  engine.setMediaItem(MediaItem.fromUri(playing));engine.prepare();engine.play();
  timer.postDelayed(()->{if(token==playId&&!stopped&&!paused&&!ready)nextMatchSource();},18000);
 }
 void play(int i){
  if(i<0||i>=all.size()){Toast.makeText(this,catalogStatus,0).show();return;}
  matchQueue.clear();selectedGame=null;active=i;label=all.get(i)[0];playing=all.get(i)[2];
  for(String url:backups.getOrDefault(playing,Collections.emptyList()))if(!playing.equals(url))matchQueue.add(new String[]{label,url});
  start();
 }
 void toggle(){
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
  bars();top.setVisibility(full?8:0);controls.setVisibility(full?8:0);
  screen.setContentDescription(full?"Küçült":"Tam ekran");screen.invalidate();zoom.setVisibility(full?0:8);
  player.setLayoutParams(new LinearLayout.LayoutParams(-1,full?-1:Math.min(getResources().getDisplayMetrics().widthPixels*9/16,getResources().getDisplayMetrics().heightPixels/3)));
  strip.setPadding(dp(full?28:6),dp(15),dp(full?28:6),dp(full?10:2));video.requestLayout();reveal();
 }
 public void onWindowFocusChanged(boolean b){super.onWindowFocusChanged(b);if(b&&root!=null&&full)bars();}
 public void onBackPressed(){if(full)toggle();else super.onBackPressed();}
 public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);full=c.orientation==Configuration.ORIENTATION_LANDSCAPE&&!stopped;resize();}
 void refresh(){if(list==null)return;shown.clear();String q=norm(search.getText().toString()).replace("saudi","suudi");
  if(sports){
   List<String[]> web=new ArrayList<>(),trOnly=new ArrayList<>(),possible=new ArrayList<>();
   for(String[] row:games){
    if(!q.isEmpty()&&!norm(row[0]+row[1]+row[2]).replace("saudi","suudi").contains(q))continue;
    Feeds.Match m=fixtures.get(Integer.parseInt(row[3]));
    Map<String,String> playable=direct(m);
    if(!playable.isEmpty()&&!domestic.containsAll(playable.values()))shown.add(row);
    else if(!m.web.isEmpty())web.add(row);
    else if(!playable.isEmpty())trOnly.add(row);
    else if(!directory.league(m).isEmpty())possible.add(row);
   }
   shown.addAll(web);shown.addAll(trOnly);
   shown.sort(Comparator.comparingInt(row->fixtures.get(Integer.parseInt(row[3])).turkish()?0:1));
   int confirmedRows=shown.size();
   int trCount=0;
   for(String[] row:shown)if(fixtures.get(Integer.parseInt(row[3])).turkish())trCount++;
   shown.addAll(possible);
   notice.setText(!scanning&&shown.isEmpty()?(q.isEmpty()?"Şu an eşleşen video yok · Yenile":"Aramanızla eşleşen yayın yok"):(scanning?"Taranıyor · ":"")+trCount+" Türk maçı · "+confirmedRows+" maç"+(possible.isEmpty()?"":" · "+possible.size()+" aday"));
  }else{
   for(String[] a:all)if((!only||prefs.getBoolean("fav"+a[3],false))&&(filter.isEmpty()||filter.equals(a[1]))&&norm(a[0]+a[1]).contains(q))shown.add(a);
   notice.setText(shown.size()+" kanal · "+(filter.isEmpty()?catalogStatus:filter));
  }
  ((BaseAdapter)list.getAdapter()).notifyDataSetChanged();
 }
 volatile int seq;
 volatile Directory directory=Directory.build(Collections.emptyList());
 long refreshed;
 synchronized void loadDirectory(){
  if(System.currentTimeMillis()-refreshed<21600000)return;
  List<java.util.concurrent.Future<String>> files=new ArrayList<>();
  for(String url:Directory.URLS)files.add(read(url));
  List<String> texts=new ArrayList<>();for(java.util.concurrent.Future<String> f:files)texts.add(result(f));
  Directory update=Directory.build(texts);
  if(update.urls.size()>=directory.urls.size()/2){
   directory=update;if(update.urls.size()>100)refreshed=System.currentTimeMillis();
  }
 }
 final Set<String> domestic=new HashSet<>();
 final Map<String,List<String[]>> byChannel=new HashMap<>();
 final Map<Feeds.Match,LinkedHashMap<String,String>> cachedStreams=new IdentityHashMap<>();
 void index(String title,String url){byChannel.computeIfAbsent(norm(title),k->new ArrayList<>()).add(new String[]{title,url});}
 LinkedHashMap<String,String> direct(Feeds.Match m){
  if(cachedStreams.containsKey(m))return cachedStreams.get(m);
  LinkedHashMap<String,String> opts=new LinkedHashMap<>();
  int slot=0;
  for(String[] row:personal)if(Feeds.listed(m,row[0])&&!opts.containsValue(row[1]))opts.put("▶ Listem "+(++slot)+" · "+row[0],row[1]);
  opts.putAll(m.checked);
  for(String channel:m.stations.keySet()){
   String k=Feeds.norm(channel.split(" · ")[0]).replaceFirst("turkey$","");
   int j=0;
   for(String[] src:byChannel.getOrDefault(k,Collections.emptyList()))if(!opts.containsValue(src[1]))opts.put("▶ "+src[0]+" · "+(++j),src[1]);
  }
  int n=0;
  for(Directory.Entry e:directory.find(m).values())if(!opts.containsValue(e.url))opts.put("▶ "+e.label+" · "+e.iso.toUpperCase(Locale.ROOT)+" · "+(++n),e.url);

  LinkedHashMap<String,String> ordered=new LinkedHashMap<>();
  for(String k:opts.keySet())if(k.startsWith("▶ Listem")||m.checked.containsKey(k))ordered.put(k,opts.get(k));
  for(String k:opts.keySet())if(!domestic.contains(opts.get(k))&&!k.startsWith("▶ Lig"))ordered.put(k,opts.get(k));
  for(String k:opts.keySet())if(!k.startsWith("▶ Lig"))ordered.put(k,opts.get(k));
  ordered.putAll(opts);
  cachedStreams.put(m,ordered);return ordered;
 }
 final ArrayDeque<String[]> matchQueue=new ArrayDeque<>();
 Feeds.Match selectedGame;
 void playMatch(Feeds.Match game,String name,Map<String,String> options){
  selectedGame=game;matchQueue.clear();
  Set<String> seen=new HashSet<>();seen.add(options.get(name));
  for(Map.Entry<String,String> e:options.entrySet())if(e.getKey().startsWith("▶")&&!e.getKey().startsWith("▶ Lig adayı")&&seen.add(e.getValue()))matchQueue.add(new String[]{e.getKey(),e.getValue()});
  playSource(name,options.get(name));
 }
 void nextMatchSource(){
  if(stopped)return;
  if(!matchQueue.isEmpty()){
   String[] next=matchQueue.removeFirst();
   Toast.makeText(this,"Diğer yayın deneniyor · "+next[0],0).show();
   playSource(next[0],next[1]);return;
  }
  halt();again.setText("Yayın açılamadı · Tekrar dene");
  Feeds.Match game=selectedGame;
  if(game!=null&&(!game.web.isEmpty()||!game.event.isEmpty())&&!isFinishing()&&!isDestroyed()){
   String web=game.web.isEmpty()?game.event:game.ranked().values().iterator().next();
   new AlertDialog.Builder(this).setTitle(game.name()).setMessage("Uygulamadaki yayın açılamadı. Harici siteyi deneyebilirsiniz.").setPositiveButton(game.web.isEmpty()?"Maç sayfası":"Web oynatıcı",(d,i)->open(web)).setNegativeButton("Kapat",null).show();
  }
 }
 void playSource(String name,String url){
  if(selectedGame!=null)active=-1;label=name;playing=url;start();
 }
 boolean scanning;
 void enrich(List<Feeds.Match> rows,int ticket){
  Map<String,List<Feeds.Match>> groups=new LinkedHashMap<>();
  for(Feeds.Match m:rows)groups.computeIfAbsent(m.url.isEmpty()?m.path:"",k->new ArrayList<>()).add(m);
  List<java.util.concurrent.Future<?>> pending=new ArrayList<>();
  for(Map.Entry<String,List<Feeds.Match>> group:groups.entrySet()){
   if(ticket!=seq||pool.isShutdown())return;
   java.util.concurrent.Future<String> page=group.getKey().isEmpty()?null:read(Feeds.TV+group.getKey());
   for(Feeds.Match item:group.getValue()){
    if(item.url.isEmpty()&&page==null)continue;
    try{pending.add(pool.submit(()->{
     if(ticket!=seq)return;
     try{
      Feeds.Match copy=new Feeds.Match();copy.home=item.home;copy.away=item.away;copy.url=item.url;
      if(page!=null)Feeds.guide(copy,result(page));
      if(copy.url.isEmpty())return;
      try{Feeds.extra(copy,Feeds.get(copy.url));}catch(Exception ignored){}
      runOnUiThread(()->{
       if(ticket!=seq||isDestroyed())return;
       item.url=copy.url;item.stations.putAll(copy.stations);cachedStreams.remove(item);debounce();
      });
     }catch(Exception ignored){}
    }));}catch(java.util.concurrent.RejectedExecutionException closed){return;}
   }
  }
  for(java.util.concurrent.Future<?> f:pending)try{f.get(15,java.util.concurrent.TimeUnit.SECONDS);}catch(Exception ignored){}
  runOnUiThread(()->{if(ticket==seq&&!isDestroyed()){scanning=false;refresh();}});
 }
 final Runnable repaint=()->refresh();
 void debounce(){timer.removeCallbacks(repaint);timer.postDelayed(repaint,200);}
 List<String[]> personal=new ArrayList<>();
 final java.util.concurrent.ExecutorService pool=java.util.concurrent.Executors.newFixedThreadPool(6);
 String result(java.util.concurrent.Future<String> f){
  try{return f.get(12,java.util.concurrent.TimeUnit.SECONDS);}catch(Exception e){return "";}
 }
 java.util.concurrent.Future<String> read(String u){
  try{return pool.submit(()->Feeds.get(u));}catch(java.util.concurrent.RejectedExecutionException ex){return java.util.concurrent.CompletableFuture.completedFuture("");}
 }
 void chooseList(){
  new AlertDialog.Builder(this).setTitle("Kendi yayın listem").setMessage(personal.size()+" HTTPS yayını. İzinli M3U dosyanızdaki kanal ve takım adları maçlarla eşleştirilir. Kanal listesi için channels.json seçebilirsiniz.").setPositiveButton("M3U veya JSON seç",(d,i)->{
   Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
   try{startActivityForResult(pick,73);}catch(Exception ignored){Toast.makeText(this,"Dosya yöneticisi açılamadı",0).show();}
  }).setNeutralButton("Listeyi kaldır",(d,i)->{personal.clear();cachedStreams.clear();refresh();deleteFile("local.m3u");}).setNegativeButton("Vazgeç",null).show();
 }
 void loadPersonal(Uri uri){
  new Thread(()->{
   try(InputStream in=uri==null?openFileInput("local.m3u"):getContentResolver().openInputStream(uri)){
    ByteArrayOutputStream b=new ByteArrayOutputStream();byte[] buf=new byte[8192];int n;
    while((n=in.read(buf))!=-1){if(b.size()+n>5000000)throw new IOException();b.write(buf,0,n);}
    String raw=b.toString("UTF-8");
    if(uri!=null&&raw.trim().startsWith("[")){
     Catalog imported=new Catalog(raw);
     try(FileOutputStream out=openFileOutput("channels.json",MODE_PRIVATE)){out.write(b.toByteArray());}
     applyCatalog(imported,"Yerel JSON");return;
    }
    List<String[]> entries=Feeds.playlist(raw);
    if(entries.isEmpty())throw new IOException();
    if(uri!=null)try(FileOutputStream output=openFileOutput("local.m3u",MODE_PRIVATE)){
     for(String[] row:entries)output.write(("#EXTINF:-1,"+row[0]+"\n"+row[1]+"\n").getBytes("UTF-8"));
    }
    runOnUiThread(()->{personal=entries;cachedStreams.clear();refresh();if(uri!=null)Toast.makeText(this,entries.size()+" yayın eklendi",0).show();});
   }catch(Exception e){if(uri!=null)runOnUiThread(()->Toast.makeText(this,"Geçerli HLS, DASH veya JSON listesi bulunamadı · En çok 5 MB",1).show());}
  }).start();
 }
 protected void onActivityResult(int code,int status,Intent data){
  super.onActivityResult(code,status,data);
  if(code==73&&status==RESULT_OK&&data!=null&&data.getData()!=null&&"content".equals(data.getData().getScheme()))loadPersonal(data.getData());
 }
 protected void onDestroy(){seq++;playId++;timer.removeCallbacksAndMessages(null);stopped=true;engine.release();pool.shutdownNow();super.onDestroy();}
 void schedule(){
  int ticket=++seq;scanning=true;notice.setText("Maç ve yayın kaynakları taranıyor…");
  new Thread(()->{
   java.util.concurrent.Future<String> world=read(Feeds.WORLD),turkish=read(Feeds.TURKISH);
   java.util.concurrent.Future<String> scores=read("https://prod-public-api.livescore.com/v1/api/app/live/soccer/0"),index=read(Feeds.INDEX),tr=read("https://www.sporekrani.com/");
   java.util.concurrent.Future<String> sa=read(Feeds.TV+Feeds.SAUDI),il=read(Feeds.TV+Feeds.ISRAEL),global=read(Feeds.TV+"/schedules/"),ru=read(Feeds.RUSSIAN),ar=read("https://www.yallakora.com/match-center");
   new Thread(()->{loadDirectory();runOnUiThread(()->{if(ticket==seq){cachedStreams.clear();refresh();}});}).start();
   List<Feeds.Match> rows=new ArrayList<>();boolean ok=false;
   try{rows=Feeds.live(result(scores),leagues);ok=true;}catch(Exception ignored){}
   try{Feeds.world(rows,result(world),System.currentTimeMillis());}catch(Exception ignored){}
   if(!rows.isEmpty())preview(rows,ticket);
   try{Feeds.events(rows,result(index));}catch(Exception ignored){}
   try{Feeds.events(rows,result(turkish));}catch(Exception ignored){}
   if(!rows.isEmpty())preview(rows,ticket);
   try{Feeds.detect(rows,result(sa),Feeds.SAUDI);}catch(Exception ignored){}
   try{Feeds.detect(rows,result(il),Feeds.ISRAEL);}catch(Exception ignored){}
   try{Feeds.detect(rows,result(global),"");}catch(Exception ignored){}
   try{Feeds.arabic(rows,result(ar));}catch(Exception ignored){}
   try{Feeds.events(rows,result(ru));}catch(Exception ignored){}
   try{Feeds.tr(rows,result(tr));}catch(Exception ignored){}
   if(ticket!=seq)return;
   rows.sort(Comparator.comparingInt(m->m.turkish()?-1:!m.event.isEmpty()?0:!m.stations.isEmpty()?1:2));
   final boolean available=ok||!rows.isEmpty();final List<Feeds.Match> snapshot=rows;
   runOnUiThread(()->{if(ticket==seq&&sports&&!isDestroyed())showGames(snapshot,available);});
   for(String country:new String[]{"russia","uzbekistan"}){
    ArrayList<Feeds.Match> gamesInCountry=new ArrayList<>();
    for(Feeds.Match game:snapshot)if(country.equals(game.country))gamesInCountry.add(game);
    if(gamesInCountry.isEmpty())continue;
    for(String account:country.equals("russia")?new String[]{"Match_TV","premierliga","TvStart"}:new String[]{"uzpfl","futboltv"}){
     if(ticket!=seq||pool.isShutdown())return;
     try{pool.execute(()->{
      if(ticket!=seq)return;
      try{
       String data=Feeds.get("https://t.me/s/"+account);
       for(Feeds.Match game:gamesInCountry){
        Feeds.Match copy=new Feeds.Match();copy.home=game.home;copy.away=game.away;copy.left.addAll(game.left);copy.right.addAll(game.right);
        Feeds.telegram(copy,data,account,System.currentTimeMillis()/1000);
        if(!copy.web.isEmpty())runOnUiThread(()->{if(ticket==seq){game.web.putAll(copy.web);debounce();}});
       }
      }catch(Exception ignored){}
     });}catch(java.util.concurrent.RejectedExecutionException ex){return;}
    }
   }
   for(Feeds.Match item:snapshot){
    if(ticket!=seq||pool.isShutdown())return;if(item.event.isEmpty())continue;
    Feeds.Match copy=new Feeds.Match();copy.event=item.event;
    try{pool.execute(()->{
     if(ticket!=seq)return;
     try{Feeds.fetchPlayers(copy,Feeds.get(copy.event));}catch(Exception ignored){}
     if(!copy.web.isEmpty())runOnUiThread(()->{
      if(ticket!=seq||isDestroyed()||!sports)return;
      for(String key:copy.web.keySet())if(!item.web.containsValue(copy.web.get(key)))item.web.put(item.web.containsKey(key)?key+" · "+(item.web.size()+1):key,copy.web.get(key));debounce();
     });
    });}catch(java.util.concurrent.RejectedExecutionException closed){return;}
   }
   enrich(snapshot,ticket);
  }).start();
 }
 void preview(List<Feeds.Match> rows,int ticket){
  List<Feeds.Match> copy=new ArrayList<>();
  for(Feeds.Match m:rows)copy.add(m.copy());
  runOnUiThread(()->{if(ticket==seq&&sports&&!isDestroyed()){
   if(fixtures.isEmpty()||shown.isEmpty())showGames(copy,true);
   notice.setText(shown.size()+" yayın eşleşti · Tarama sürüyor…");
  }});
 }
 boolean available;
 void showGames(List<Feeds.Match> ms,boolean ok){
  cachedStreams.clear();available=ok;fixtures=new ArrayList<>(ms);games.clear();int i=0;
  for(Feeds.Match m:fixtures)games.add(new String[]{m.name(),m.time+" "+m.score+" · "+m.league,m.search(),""+i++});refresh();
 }
 void open(String u){
  if(u.startsWith("acestream://")){
   new AlertDialog.Builder(this).setTitle("Ace Stream").setMessage("Harici P2P oynatıcısı gerekir. IP adresiniz diğer katılımcılara görünür ve veri yükleyebilirsiniz.").setNegativeButton("İptal",null).setPositiveButton("Aç",(d,i)->{
    try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(u)));}catch(Exception ex){Toast.makeText(this,"Uyumlu oynatıcı bulunamadı",1).show();}
   }).show();return;
  }
  if(u.startsWith(Feeds.LIVE+"/")&&!prefs.getBoolean("webNote",false)){
   new AlertDialog.Builder(this).setTitle("Harici yayın sitesi").setMessage("LiveTV tarayıcıda açılacak. Yayın ve reklamlar üçüncü taraflara aittir. Ek uygulama kurmayın, bildirim izni vermeyin.").setNegativeButton("Vazgeç",null).setPositiveButton("Tarayıcıda aç",(d,i)->{prefs.edit().putBoolean("webNote",true).apply();open(u);}).show();return;
  }
  try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(u)));}catch(Exception e){Toast.makeText(this,"Tarayıcı bulunamadı",0).show();}
 }
 void sources(Feeds.Match game){
  LinkedHashMap<String,String> options=new LinkedHashMap<>(game.ranked());
  options.putAll(direct(game));
  for(Directory.Entry e:directory.league(game).values())if(!options.containsValue(e.url))options.put("▶ Lig adayı · "+e.label,e.url);
  if(options.isEmpty())return;
  String[] names=options.keySet().toArray(new String[0]);
  new AlertDialog.Builder(this).setTitle(game.name()).setItems(names,(d,i)->{
   if(names[i].startsWith("▶"))playMatch(game,names[i],options);else open(options.get(names[i]));
  }).setNegativeButton("Kapat",null).show();
 }
 Runnable tick=new Runnable(){public void run(){if(sports)schedule();timer.postDelayed(this,90000);}};
 boolean resume;
 protected void onResume(){super.onResume();if(sports)schedule();timer.postDelayed(tick,90000);if(resume&&playing!=null)start();resume=false;}
 protected void onPause(){seq++;timer.removeCallbacks(tick);resume=!stopped&&!paused;if(!stopped)halt();super.onPause();}
}
