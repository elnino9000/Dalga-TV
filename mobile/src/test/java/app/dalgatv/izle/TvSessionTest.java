package app.dalgatv.izle;

import static org.junit.Assert.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33)
public class TvSessionTest {
 @Test public void phone()throws Exception{session();}
 @Test @Config(qualifiers="w960dp-h540dp-land-television-mdpi")
 public void television()throws Exception{session();}
 void session()throws Exception{
  try(org.robolectric.android.controller.ActivityController<Main> controller=Robolectric.buildActivity(Main.class)){
   Main a=controller.get();
   AtomicInteger requests=new AtomicInteger();
   a.trReader=url->{requests.incrementAndGet();return url.equals(Feeds.RULES)?"{\"sports\":[]}":"{\"sources\":[]}";};
   a.scoreReader=url->"";a.reportReader=url->"";
   controller.setup();
   assertNotNull(a.trRequest);
   a.trRequest.get(5,TimeUnit.SECONDS);
   Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
   a.tab(false);
   String fast="https://one.example/hd.m3u8",slow="https://two.example/hd.m3u8";
   a.personal.clear();
   for(String url:new String[]{slow,fast}){
    a.personal.add(new String[]{"TR beIN Sports 1",url});
    a.health.observe(url,true,90,System.currentTimeMillis());
    a.health.measured(url,1080,url.equals(fast)?50:25,0);
   }
   a.rebuildFixed();
   assertEquals(fast,a.nextTR());
   a.completedTR(fast,false);a.rebuildFixed();
   assertEquals(1,a.fixedGroups.size());
   assertEquals(slow,a.nextTR());
   a.completedTR(slow,true);
   a.tab(true);a.tab(false);a.loadFixed();a.rebuildFixed();
   assertNull(a.nextTR());
   controller.pause().resume();
   assertNull(a.nextTR());
   assertEquals(2,requests.get());
   controller.pause().stop().start().resume();
   a.trRequest.get(5,TimeUnit.SECONDS);
   assertEquals(4,requests.get());
   assertEquals(fast,a.nextTR());
   a.quiet();
  }
 }
}
