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
