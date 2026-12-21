package app.dalgatv.izle;
import static org.junit.Assert.*;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.json.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33)
public class AssociationTest {
 @Test public void mobile()throws Exception{check();}
 @Test @Config(qualifiers="w960dp-h540dp-land-television-mdpi") public void tv()throws Exception{check();}
 void check()throws Exception{
  try(org.robolectric.android.controller.ActivityController<Main> ctrl=Robolectric.buildActivity(Main.class)){
   Main a=ctrl.setup().get();a.stopScores();a.quiet();
   ScoreBoard board=ScoreTest.sample(0,0,30);
   board.rows.get(0).home="Northernville";board.rows.get(0).away="Southernburg";a.applyScores(board);
   Feeds.Match m=a.fixtures.get(0);m.stations.put("Example Sport · Turkey","");
   JSONArray streams=new JSONArray();
   String last="";
   for(int i=0;i<5;i++){
    String url="https://test.example/"+i+".m3u8";last=url;
    int h=i==4?1080:2160;
    a.index("Example Sport",url);a.heights.put(url,h);a.gate.finish(url,url,true,true);
    streams.put(new JSONObject().put("name","Example Sport").put("url",url).put("height",h).put("association","station"));
   }
   a.cachedStreams.put(m,a.new Inputs().build(m));
   assertTrue(a.watchOptions(m).isEmpty());assertEquals(5,a.optionsFor(m,true).size());
   ScoreBoard.Index index=new ScoreBoard.Index();index.register(m);
   JSONObject row=new JSONObject().put("home",m.home).put("away",m.away).put("id","100")
    .put("stations",new JSONArray(m.stations.keySet())).put("players",new JSONObject()).put("checked",streams)
    .put("picture",new JSONObject().put(last,"teams").put(streams.getJSONObject(0).getString("url"),"pitch"));
   long now=System.currentTimeMillis();
   a.shared=LiveGate.Shared.read(new JSONObject().put("updated",now).put("matches",new JSONArray().put(row)).toString(),now,index);
   assertEquals(Collections.singletonList(last),new ArrayList<>(a.watchOptions(m).values()));
   assertEquals(4,a.optionsFor(m,true).size());
   a.selectedGame=m;
   assertNull(a.betterSource(m,1080));assertFalse(a.canSwitch("https://test.example/0.m3u8","▶ 2160p"));
   List<String> labels=new ArrayList<>(),urls=new ArrayList<>();
   a.populateSources(m,labels,urls,new HashSet<>());
   assertEquals(Arrays.asList(last,""),urls);assertTrue(a.captionFor(urls).contains("1 BAĞLANTI"));
   a.shared=new LiveGate.Shared(0);assertTrue(a.watchOptions(m).isEmpty());
  }
 }
}
