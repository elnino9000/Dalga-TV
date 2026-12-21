package app.dalgatv.izle;
import java.util.*;
import org.json.*;

final class NamesCheck {
 static int checks;
 static void expect(boolean value,String what){
  if(!value)throw new AssertionError(what);
  checks++;
 }
 static Feeds.Match game(String home,String away){
  Feeds.Match m=new Feeds.Match();m.home=home;m.away=away;m.country="Turkey";
  m.league="Super Lig";m.start=1800000000000L;m.evidence.add("LiveScore");return m;
 }
 static void run()throws Exception{
  {
  Feeds.Match timed=game("Silver Lakes City","Red Harbour United");
  String feed="#EXTINF:-1 tvg-name=\"Silver Lakes vs Red Harbour\",LIVE\nhttps://media.example/check.m3u8";
  List<FixtureFeeds.Item> input=FixtureFeeds.parse(feed,Set.of("media.example"),timed.start);
  expect(input.size()==1&&input.get(0).home.equals("Silver Lakes"),"alternative title");
  FixtureFeeds.Item item=new FixtureFeeds.Item("Silver Lakes","Red Harbour",input.get(0).url,new long[]{timed.start});
  expect(item.matches(timed),"timed two shortened names");
  expect(!new FixtureFeeds.Item(item.home,item.away,item.url,new long[]{timed.start+300000}).matches(timed),"late double prefix");
  expect(FixtureFeeds.parse(feed+"?exp=1000000000",Set.of("media.example"),timed.start).isEmpty(),"expired source");
  expect(FixtureFeeds.clean("⏳ 19:00 [S1] North vs East").equals("North vs East"),"clock and label");
  Map<String,String> picks=new HashMap<>();
  FixtureFeeds.append(timed,List.of(FixtureFeeds.index(List.of(item))),picks,timed.start,Map.of(FixtureFeeds.signature(item.url),2160));
  expect(picks.size()==1&&Scout.hint(picks.keySet().iterator().next())==2160,"private measurement scheduling");
  }
  Feeds.Match tickerShort=game("Sporting","North Harbour NH");
  List<FixtureFeeds.Item> extraRows=List.of(
   new FixtureFeeds.Item("Spo. Ponte","North Harbour","https://media.example/a.m3u8",Kickoff.UNKNOWN),
   new FixtureFeeds.Item("Sporting de Ponte","North Harbour","https://media.example/b.m3u8",Kickoff.UNKNOWN),
   new FixtureFeeds.Item("RC Sporting","North Harbour","https://media.example/c.m3u8",Kickoff.UNKNOWN));
  Map<String,String> enriched=new LinkedHashMap<>();
  FixtureFeeds.append(tickerShort,List.of(FixtureFeeds.index(extraRows)),enriched,tickerShort.start);
  expect(enriched.size()==3,"confirmed abbreviation across lists");
  MatchNames shortForm=new MatchNames("Sporting","North Harbour NH");
  expect(shortForm.broadcast(new MatchNames("Sporting de Ponte","North Harbour")),"truncated club and repeated initials");
  expect(shortForm.broadcast(new MatchNames("North Harbour","Sporting de Ponte")),"reversed broadcast");
  expect(!shortForm.broadcast(new MatchNames("Sporting de Ponte","South Harbour")),"different opponent");
  expect(!shortForm.broadcast(new MatchNames("Sporting de Ponte U19","North Harbour")),"youth");
  expect(!shortForm.broadcast(new MatchNames("Sporting de Ponte","North Harbour AB")),"different initials");
  {
   long now=java.time.Instant.parse("2026-01-02T01:00:00Z").toEpochMilli();
   String active="{sportId:1,statusGroup:3,statusText:'2nd Half',startTime:'2026-01-02T02:45:00+03:00',"
     +"homeCompetitor:{name:'Harbour',score:1},awayCompetitor:{name:'Lake Valley',score:0}}";
   String raw="{games:["+active+","+active.replace("Group:3","Group:4")+","+active.replace("01-02","01-01")+","+active.replace("sportId:1","sportId:2")+"]}";
   List<Feeds.Match> accepted=new LiveResults(0,now).parse(raw);
   expect(accepted.size()==1&&accepted.get(0).start==now-4500000,"tz, stale and finished");
   expect(!Arrays.asList(LiveScan.INDEXES).contains(Feeds.WORLD),"no remote fixture file");
   ScoreBoard.Index index=new ScoreBoard.Index();
   index.add(accepted.get(0));
   Feeds.Match second=game("Harbour","Valley");second.start=0;second.country="";
   index.add(second);
   expect(index.rows.size()==1,"unique opponent with shortened club");
   String ticker="<div data-live-value='playing1' class=matchFull><span class=matchTeam__name>Harbour</span><span class=matchTeam__name>Lake Valley</span></div>";
   List<Feeds.Match> observations=new LiveResults(9,now).parse(ticker+ticker.replace("playing","fixture"));
   expect(observations.size()==1,"fixture versus live");
   index.confirm(observations);
   expect(index.rows.get(0).evidence.contains("Foot Mercato"),"ticker confirmation");
   index.confirm(List.of(game("Other Vale","Other Lake")));
   expect(index.rows.size()==1,"confirmation cannot create a fixture");
   expect(new LiveResults(6,now).parse("<a class='score-item past'></a>").isEmpty(),"past scores");
  }
  {
   Feeds.Match live=game("Willow Harbour","Amber Ridge");
   JSONObject row=new JSONObject().put("home","Colline Ambre").put("away","Port Saule")
    .put("homeNames",new JSONArray().put("Amber Ridge")).put("awayNames",new JSONArray().put("Willow Harbour"))
    .put("country","Turkey").put("stations",new JSONArray().put("Example HD")).put("players",new JSONObject());
   String raw=new JSONObject().put("updated",live.start).put("matches",new JSONArray().put(row)).toString();
   expect(Feeds.attach(List.of(live),raw,live.start)==1&&live.stations.containsKey("Example HD"),"translated catalog");
   expect(live.left.contains("portsaule")&&!live.left.contains("collineambre"),"alias orientation");
   Feeds.Match typo=game("Harbuor Willow","Amber Ridge");typo.start=0;
   expect(Feeds.catalogMatch(List.of(live),typo)==live,"reordered typo without time");
   expect(Feeds.catalogMatch(List.of(live,live.copy()),typo)==null,"no ambiguous join");
   for(int i=1;i<=5;i++)for(int j=1;j<=6;j++){
    if(i+j<5)continue;
    String prefix="Willow".substring(0,i)+". "+"Harbour".substring(0,j)+".";
    expect(Feeds.catalogMatch(List.of(live),game(prefix,"Amber Ridge"))==live,prefix);
   }
   typo.country="France";
   expect(Feeds.catalogMatch(List.of(live),typo)==null,"country conflict");
   expect(Feeds.catalogMatch(List.of(live),game("Harbuor","Amber Ridge"))==live,"single misspelt word");
   expect(Feeds.catalogMatch(List.of(live),game("Harbuor","Amber Ridge U21"))==null,"age groups");
   expect(Feeds.catalogMatch(List.of(live),game("Harbuor","Amber Rigde"))==null,"weak opponent");
  }
  Feeds.Match m=game("Şimşek Vadisi Spor Kulübü","Aurora Heights");
  Feeds.Match extra=game("Northern Lights","Harbour Side");
  extra.country="Iceland";extra.league="Island Cup";extra.path="/competitions/iceland/island-cup/";
  Feeds.Match major=game("West End","Eastern Town");major.country="England";major.league="Premier League";
  Feeds.Match europe=game("Sky Blue","River");europe.country="Europe";europe.league="UEFA Champions League";
  Feeds.Match other=extra.copy();other.sport="Basketbol";
  List<Feeds.Match> rows=new ArrayList<>(List.of(extra,other,major,europe,m));
  Competitions.filter(rows);
  rows.sort(Comparator.comparingInt(Competitions::priority));
  expect(rows.equals(List.of(m,europe,major,extra)),"global football after priority leagues");
  expect(!Competitions.preferred(extra)&&Competitions.includes(extra),"unlisted country");
  expect(Scout.competitionPaths(rows,List.of("/competitions/england/premier-league/","/competitions/iceland/../")).equals(
   new LinkedHashSet<>(List.of("/competitions/england/premier-league/",extra.path))),"worldwide guides");
  expect(Scout.hint("720p / UHD / 1080p50")==2160,"highest hint");
  String qualityUrl="https://media.example/high.m3u8";
  Directory tagged=Directory.build(List.of("#EXTINF:-1 tvg-id=\"Example.de\" scan-height=\"2160\",Example\n"+qualityUrl));
  expect(tagged.heights.getOrDefault(qualityUrl,0)==2160,"regional hint");
  expect(Scout.hint("Full HD / 8K")==4320,"8K hint");
  expect(Scout.scanRank(900)>Scout.scanRank(0),"unknown before low");
  Feeds.Match names=game("Northern Harbour","Emerald Fields");
  ScoreBoard.Index variantsIndex=new ScoreBoard.Index();variantsIndex.register(names);
  for(String h:List.of("NortHarb","NorHar","NHarbour","Northern H.","Harbour Northern","F.C. Northern Harbour"))
   for(String a:List.of("EmeFie","Emerald F.","Fields Emerald","Emerald Fields S.K.")){
    expect(variantsIndex.guide(game(h,a))==names,h+" / "+a);
   }
  Feeds.Match typos=game("Marina","Tulipa");
  ScoreBoard.Index errors=new ScoreBoard.Index();errors.register(typos);
  Feeds.Match messy=game("Marina","Tulipa");messy.home="Marnia";messy.away="Tulpia";
  messy.country="";messy.start=0;messy.league="";
  expect(errors.guide(messy)==typos,"double adjacent swaps without shared start");
  expect(variantsIndex.guide(game("Northern Harbour U21","Emerald Fields"))==null,"mixed squad");
  ScoreBoard.Index years=new ScoreBoard.Index();
  Feeds.Match dated=game("Northern 1923","Emerald B");
  years.register(dated);
  Feeds.Match compressed=game("Nor192","EmeB");
  expect(years.guide(compressed)==dated,"both contextual signatures");
  compressed.start+=60000;expect(years.guide(compressed)==null,"clock mismatch");
  compressed.start=dated.start;
  years.register(game("Northern 1924","Emerald B"));
  expect(years.guide(compressed)==null,"shared decade ambiguous");
  expect(years.guide(game("Northern 1925","Emerald B"))==null,"full year conflict");
  String[] left={"SIM","Ş.V.","SIV","S. Vadisi","Simsek V.","Şimsek-Vadisi","Simsek","Şımşek Vadisi","Simesk Vadisi","Şimşek Vadsi","Vadisi"};
  String[] right={"Aurora Heights","Aurora H.","Aur. Heights","AH","AUH","AHE","AUR","Aurora","Aurroa Heights"};
  ScoreBoard.Index index=new ScoreBoard.Index();index.register(m);
  for(String a:left)for(String b:right){
   if(Feeds.norm(a).length()==2&&!b.equals(right[0])||Feeds.norm(b).length()==2&&!a.equals("Şımşek Vadisi"))continue;
   Feeds.Match item=game(a,b);
   expect(index.guide(item)==m&&!index.reverse,a+" / "+b);
   expect(index.guide(game(b,a))==m&&index.reverse,"reverse "+a+" / "+b);
  }
  for(String sep:List.of(" V.S. "," @ "," vs. "," : ","—","-vs-"," / "," gegen "," contre "," مقابل "," frente a "," ضد "," против "," contra "))
   expect(Directory.matches(m,"S.I.M."+sep+"A.U.R."),sep);
  expect(Directory.matches(m,"TR | S.I.M. – A.U.R. 1080p"),"initials");
  expect(!Directory.matches(m,"Simsek Vadisi U21 vs Aurora Heights U21"),"age");
  expect(!Directory.matches(m,"Simsek Vadisi W vs Aurora Heights W"),"gender");
  expect(!Directory.matches(m,"Simsek Vadisi vs Aurora Heights II"),"reserves");
  expect(!Directory.matches(m,"Simsek Vadisi vs Highland FC"),"wrong visitor");
  expect(index.guide(game("Şimşek Vadisi","Other Team"))==null,"one team");
  expect(Directory.matches(game("Sever","Al Nur"),"Север vs النور"),"scripts");
  expect(Directory.matches(game("Delta","Orion"),"Δέλτα – Орион"),"Greek/Cyrillic");
  expect(!Directory.matches(game("Club 91","Riverport"),"Club 95 vs Riverport"),"digits");
  Feeds.Match timed=game("SIM","AUR");timed.start+=660000;
  expect(index.guide(timed)==null,"time");
  index.register(game("Simona Fields","Aurora Park"));
  expect(index.guide(game("SIM","AUR"))==null,"abbreviation collision");
  String url="https://media.example/simsek-vadsi-vs-aurora-heights/quality.m3u8";
  String entry="#EXTINF:-1,Live HD\n"+url;
  Map<String,String> options=new HashMap<>();
  FixtureFeeds.append(m,List.of(FixtureFeeds.index(FixtureFeeds.parse(entry,Set.of("media.example"),m.start))),options,m.start);
  expect(options.containsValue(url),"slug");
  expect(MatchNames.slug("https://media.example/stream.m3u8?token=aaa-vs-bbb")==null,"query");
  expect(Directory.build(List.of(entry)).find(m).containsKey(url),"directory slug");
  Feeds.Match original=game("Emerald Meadows","South Bay");
  Feeds.Match translated=game("Zümrüt Çayırı","Güney Körfezi");
  Feeds.Match bridge=original.copy();bridge.alias(translated.home,translated.away);
  ScoreBoard.Index joined=new ScoreBoard.Index();joined.register(original);
  expect(joined.guide(translated)==null,"unknown before bridge");
  joined.learn(List.of(translated,bridge));
  expect(joined.guide(translated)==original,"late bridge");
  Feeds.Match unrelated=game("Emerald Meadows","South Bay");
  expect(!unrelated.pair(translated.home,translated.away),"no alias leakage");
  Set<String> variants=new HashSet<>();
  TeamIndex.alternates(new JSONObject().put("Nm","Emerald Meadows").put("Abr","ZMR"),variants);
  expect(variants.contains("zmr"),"feed abbreviation");
  Feeds.Match reserve=game("Emerald B","Riverport");
  reserve.homeCode="emr";reserve.awayCode="rpt";
  ScoreBoard.Index codes=new ScoreBoard.Index();codes.register(reserve);
  Feeds.Match coded=game("EMR","RPT");
  expect(codes.guide(coded)==reserve,"official codes and kickoff");
  coded.league="Other League";expect(codes.guide(coded)==null,"different reserve league");
  coded.league=reserve.league;coded.start+=60000;expect(codes.guide(coded)==null,"different reserve time");
  coded.start=reserve.start;codes.register(reserve.copy());expect(codes.guide(coded)==null,"duplicate codes");
  long instant=java.time.Instant.parse("2026-12-31T21:15:00Z").toEpochMilli();
  String[][] readings={
   {"2026-12-31T21:15:00Z","","America/New_York"},
   {"2027-01-01T00:15:00+03:00","12:00","Europe/London"},
   {"2027-01-01 02:45:00 +0530","","UTC"},
   {"2026-12-31","4:15 PM","America/New_York"},
   {"2026-12-31","18.15","America/Sao_Paulo"},
   {"2027-01-01","00:15","Europe/Istanbul"},
   {"2027-01-01","03:00 UTC+05:45","UTC"},
   {"20261231211500","","UTC"},
   {String.valueOf(instant/1000),"","UTC"},
   {String.valueOf(instant),"","UTC"}
  };
  for(String[] reading:readings)
   expect(Arrays.equals(Kickoff.parse(reading[0],reading[1],reading[2]),new long[]{instant}),Arrays.toString(reading));
  expect(Kickoff.parse("2026-03-29","02:30","Europe/Berlin").length==0,"spring gap");
  long[] overlap=Kickoff.parse("2026-10-25","02:30","Europe/Berlin");
  expect(overlap.length==2&&overlap[1]-overlap[0]==3600000L,"autumn overlap");
  expect(Kickoff.parse("2026-07-01","15:30","Europe/Berlin")[0]==java.time.Instant.parse("2026-07-01T13:30:00Z").toEpochMilli(),"summer");
  expect(Kickoff.parse("2026-01-01","15:30","Europe/Berlin")[0]==java.time.Instant.parse("2026-01-01T14:30:00Z").toEpochMilli(),"winter");
  expect(Kickoff.parse("2026-01-01","15:30","CST").length==0,"ambiguous zone");
  m.start=instant;
  for(String time:List.of("01/01 00:15 TRT","01/01 02:45 UTC+05:30","31/12 16:15 America/New_York","01/01 04:15 WIB")){
   String test="#EXTINF:-1,["+time+"] S.I.M. vs A.U.R.\nhttps://media.example/event.m3u8";
   List<FixtureFeeds.Item> records=FixtureFeeds.parse(test,Set.of("media.example"),instant+300000);
   expect(records.size()==1&&records.get(0).matches(m),time);
  }
  String html="<table><tr><td class=local>S.I.M.</td><td class=visitante>A.U.R.</td><td><meta itemprop=startDate content='2027-01-01T02:45:00+05:30'><ul class=listaCanales><li title='Match TV'></li></ul></td></tr></table>";
  expect(Scout.guide(List.of(m),new String[]{"es","Spain"},html)==1,"offset with two codes");
  System.out.println("Fixture names: "+checks+" checks passed");
 }
}
