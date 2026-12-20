package app.dalgatv.izle;
import static org.junit.Assert.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.json.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33)
public class SharedTest {
 @Test @Config(qualifiers="w960dp-h540dp-land-television-mdpi") public void television()throws Exception{check(6);}
 @Test @Config(qualifiers="w420dp-h900dp-port-mdpi") public void mobile()throws Exception{check(11);}
 void check(int local)throws Exception{
  try(org.robolectric.android.controller.ActivityController<Main> activity=Robolectric.buildActivity(Main.class)){
   Main a=activity.setup().get();a.stopScores();a.quiet();
   ScoreBoard b=ScoreTest.sample(0,10,20);
   long now=System.currentTimeMillis();
   JSONArray rows=new JSONArray();
   for(int i=0;i<11;i++){
    Feeds.Match m=b.rows.get(i);m.home="Northern"+(char)('a'+i)+"ville";m.away="Southern"+(char)('a'+i)+"burg";
    String url="https://test.example/"+i+".m3u8";
    JSONObject entry=new JSONObject().put("name","Test").put("url",url).put("height",1080);
    rows.put(new JSONObject().put("home",m.home).put("away",m.away).put("id",""+(100+i))
     .put("stations",new JSONArray()).put("players",new JSONObject()).put("checked",new JSONArray().put(entry)));
   }
   a.applyScores(b);
   ScoreBoard.Index index=new ScoreBoard.Index();
   for(Feeds.Match m:a.fixtures)index.register(m);
   for(int i=0;i<local;i++){
    String url="https://test.example/"+i+".m3u8";
    a.candidates(a.fixtures.get(i)).put("HD",url);
    a.gate.finish(url,url,true,true);a.heights.put(url,1080);
   }
   a.refreshList();assertEquals(local,a.shown.size());
   JSONObject data=new JSONObject().put("updated",now).put("matches",rows);
   a.currentCatalog=data.toString();a.browsing=true;a.joinStreams();
   a.linksPool.submit(()->{}).get(6,java.util.concurrent.TimeUnit.SECONDS);
   org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
   a.browsing=false;
   a.refreshList();assertEquals(11,a.shown.size());
   for(int i=0;i<11;i++){
    Feeds.Match m=a.fixtures.get(i);
    assertEquals(1,a.watchOptions(m).size());
    assertTrue(a.watchOptions(m).containsValue("https://test.example/"+i+".m3u8"));
    assertTrue(a.shared.options(m,now+1500001).isEmpty());
   }
   assertEquals(local,a.gate.passed.size());
   rows.getJSONObject(1).put("checked",rows.getJSONObject(0).getJSONArray("checked"));
   a.shared=LiveGate.Shared.read(data.toString(),now,index);
   assertTrue(a.sharedOptions(a.fixtures.get(0)).isEmpty());
   assertTrue(a.sharedOptions(a.fixtures.get(1)).isEmpty());
   assertNull(LiveGate.Shared.read(data.toString(),now+1500001,index));
  }
 }
}
