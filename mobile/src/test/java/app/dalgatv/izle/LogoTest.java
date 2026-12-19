package app.dalgatv.izle;
import android.graphics.*;
import android.graphics.drawable.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk=33)
public class LogoTest {
 @Test public void centered()throws Exception{
  android.content.Context context=RuntimeEnvironment.getApplication();
  for(int size:new int[]{180,512}){
   int w=size<512?size*16/9:size;
   Bitmap b=Bitmap.createBitmap(w,size,Bitmap.Config.ARGB_8888);
   Canvas canvas=new Canvas(b);
   if(w!=size)canvas.drawColor(0xff302e35);
   Drawable logo=context.getDrawable(size==512?R.mipmap.lydia_launcher:R.drawable.tv_banner);
   int height=w==size?size:size*9/10;
   logo.setBounds(0,0,w,size);logo.draw(canvas);
   int left=w,right=0,top=size,bottom=0;
   for(int j=0;j<size;j++)for(int i=0;i<w;i++)if(Color.red(b.getPixel(i,j))>150){
    left=Math.min(left,i);right=Math.max(right,i);top=Math.min(top,j);bottom=Math.max(bottom,j);
   }
   assertTrue(right-left>height*.58&&right-left<height*.67);
   assertEquals(w-1,left+right,2);assertEquals(size-1,top+bottom,2);
  }
 }
}
