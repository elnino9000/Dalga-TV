package app.dalgatv.izle;

import static org.junit.Assert.*;
import android.view.ViewGroup;
import android.widget.TextView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33,qualifiers="w420dp-h900dp-port-mdpi")
public class ChannelSelectionTest {
 private void checkMarker(Main a,int position){
  ScoreTest.layout(a);
  assertTrue(a.list.getChildCount()>=5);
  for(int i=0;i<a.list.getChildCount();i++){
   ViewGroup wrap=(ViewGroup)a.list.getChildAt(i);
   ViewGroup card=(ViewGroup)wrap.getChildAt(0);
   TextView number=(TextView)card.getChildAt(0);
   TextView caption=(TextView)((ViewGroup)card.getChildAt(1)).getChildAt(0);
   boolean marked=a.list.getFirstVisiblePosition()+i==position;
   assertEquals("arrow at "+i,marked,caption.getText().toString().startsWith("▶"));
   assertEquals("color at "+i,marked,number.getCurrentTextColor()==a.mint);
  }
 }
 @Test public void phoneReportOrder()throws Exception{reportOrder();}
 @Test @Config(qualifiers="w960dp-h540dp-land-television-mdpi")
 public void tvReportOrder()throws Exception{reportOrder();}
 void reportOrder()throws Exception{
  try(org.robolectric.android.controller.ActivityController<Main> activity=Robolectric.buildActivity(Main.class)){
   Main a=activity.setup().get();a.tab(false);a.quiet();a.all.clear();a.personal.clear();
   a.health=new BeinHealth("{}");
   long now=System.currentTimeMillis();
   org.json.JSONArray base=new org.json.JSONArray(),report=new org.json.JSONArray();
   for(int i=0;i<5;i++){
    String u="https://item"+i+".example/live.m3u8";
    base.put(new org.json.JSONObject().put("name","beIN Sports 1").put("url",u).put("fixedTV",true)
     .put("height",1080).put("matchOnly",i==1||i==4).put("transport",i==4?"HTTPS · 50 / 25 FPS":"HTTP"));
    report.put(new org.json.JSONObject().put("url",u).put("height",1080).put("fps",i==1?50:25)
     .put("checked",now/1000).put("lastOK",now/1000).put("failures",0));
    a.health.observe(u,true,95-i,now);
    a.health.measured(u,1080,i==0?30:0,0);
   }
   a.tvRules=new org.json.JSONObject().put("sports",base);
   a.reports=new org.json.JSONObject().put("sources",report);
   a.rebuildFixed();a.refreshList();
   assertEquals(5,a.shown.size());
   int[] expected={50,30,25,25,25};
   for(int i=0;i<5;i++){
    String caption=a.shown.get(i)[5];
    assertTrue(caption,caption.contains(expected[i]+" FPS"));
    assertFalse(caption,caption.contains("/"));
   }
   String first=a.shown.get(0)[2];
   assertTrue(first.contains("item1."));
   a.health.measured(first,1080,25,0);
   a.rebuildFixed();a.refreshList();
   assertTrue(a.shown.get(0)[5].contains("30 FPS"));
   a.health.merge(a.tvRules,a.reports,now+7300000);
   assertEquals(0,a.health.fps("https://item4.example/live.m3u8",1080));
  }
 }
 @Test public void frameTimestamps(){
  for(int fps:new int[]{25,30,50,60}){
   TRProbe probe=new TRProbe(null,"",1080);
   for(int n=0;n<45;n++)probe.frame(n*1000000L/fps);
   assertEquals(fps,probe.cadence());
   probe.frame(0);
   assertEquals(0,probe.cadence());
  }
 }
 @Test public void phoneQuality()throws Exception{quality();}
 @Test @Config(qualifiers="w960dp-h540dp-land-television-mdpi")
 public void tvQuality()throws Exception{quality();}
 void quality()throws Exception{
  try(org.robolectric.android.controller.ActivityController<Main> activity=Robolectric.buildActivity(Main.class)){
   Main a=activity.setup().get();a.tab(false);a.quiet();a.all.clear();a.personal.clear();
   a.all.add(new String[]{"Other","General","https://test.example/main.m3u8","0"});
   a.tvRules=new org.json.JSONObject();a.reports=new org.json.JSONObject();
   a.health=new BeinHealth("{}");
   for(int i=0;i<4;i++){
    String u="https://source"+i+".example/live.m3u8";
    a.personal.add(new String[]{"TR | beİN Sporst 01 HD",u});
    if(i==0)continue;
    a.health.observe(u,true,90-i,System.currentTimeMillis());
    a.health.measured(u,i==3?2160:1080,i==2?50:25,6000000);
   }
   a.rebuildFixed();a.refreshList();
   assertEquals(4,a.shown.size());
   assertTrue(a.shown.get(0)[5].contains("2160p"));
   assertTrue(a.shown.get(1)[5].contains("50 FPS"));
   assertEquals("Other",a.shown.get(3)[0]);
  }
 }
 @Test public void pinnedToAtvAndBack(){
  try(org.robolectric.android.controller.ActivityController<Main> activity=Robolectric.buildActivity(Main.class)){
   Main a=activity.setup().get();a.tab(false);a.quiet();a.all.clear();a.fixedGroups.clear();
   a.all.add(new String[]{"ATV","Genel","https://test.example/atv.m3u8","0"});
   for(int i=1;i<=4;i++){
    Catalog.Source source=new Catalog.Source("source"+i,true,"HLS",1080);
    source.urls.add("https://test.example/s"+i+".m3u8");
    a.fixedGroups.add(source);
    a.all.add(new String[]{source.title(),"Spor",source.urls.get(0),""+i,"","1080p",source.key});
   }
   a.refreshList();a.launchRow(3,false);a.refreshList();checkMarker(a,3);
   assertTrue(a.engine.getTrackSelectionParameters().forceHighestSupportedBitrate);
   assertEquals(1080,a.engine.getTrackSelectionParameters().minVideoHeight);
   a.fixedSources();
   android.widget.ListView choices=a.sourceDialog.getWindow().getDecorView().findViewWithTag("sourceList");
   assertEquals(4,choices.getCount());
   choices.performItemClick(null,2,2);
   assertEquals("https://test.example/s3.m3u8",a.playing);
   a.launchRow(4,false);checkMarker(a,4);
   a.playSource("ATV","https://test.example/backup.m3u8");checkMarker(a,4);
   a.launchRow(1,false);checkMarker(a,1);
   a.playSource(a.fixedGroups.get(2).title(),a.fixedGroups.get(2).urls.get(0));checkMarker(a,2);
   a.halt();checkMarker(a,-1);
  }
 }
}
