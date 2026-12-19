package app.dalgatv.izle;

import static org.junit.Assert.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import android.view.View;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33)
public class LaunchTest {
 @Test public void menusAndPlayerSurviveResize(){
  try(org.robolectric.android.controller.ActivityController<Main> activity=Robolectric.buildActivity(Main.class)){
   Main app=activity.setup().get();
   assertTrue(app.sports);
   assertNotNull(app.engine);
   assertFalse(app.leagues.isEmpty());
   app.tab(false);
   assertFalse(app.sports);
   app.mini.changed(true);
   assertEquals(View.GONE,app.controls.getVisibility());
   assertEquals(View.GONE,app.outputs.getVisibility());
   app.mini.changed(false);
   assertEquals(View.VISIBLE,app.controls.getVisibility());
   app.tab(true);
   assertTrue(app.sports);
  }
 }
}
