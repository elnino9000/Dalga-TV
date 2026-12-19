package app.dalgatv.izle;

import android.app.PictureInPictureParams;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.os.Build;
import android.util.Rational;
import android.widget.Toast;

final class MiniPlayer {
 private final Main host;
 final boolean supported;
 boolean active;
 private boolean wasFull;
 MiniPlayer(Main activity){
  host=activity;
  supported=!host.tv&&host.getPackageManager().hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE);
 }
 boolean enabled(){return host.prefs.getBoolean("autoPip",true);}
 private boolean playable(){
  return !host.stopped&&host.ready&&host.engine!=null&&host.engine.getPlayWhenReady()&&!host.isFinishing();
 }
 private PictureInPictureParams params(){
  PictureInPictureParams.Builder b=new PictureInPictureParams.Builder().setAspectRatio(new Rational(16,9));
  if(Build.VERSION.SDK_INT>=31)b.setAutoEnterEnabled(enabled()&&playable());
  return b.build();
 }
 void refresh(){
  if(supported&&Build.VERSION.SDK_INT>=31)try{host.setPictureInPictureParams(params());}catch(RuntimeException ignored){}
 }
 void enter(boolean manual){
  if(!supported||active||!playable()||(!manual&&!enabled()))return;
  try{if(host.enterPictureInPictureMode(params()))return;}catch(RuntimeException unavailable){}
  if(manual)Toast.makeText(host,"Android ayarlarından küçük pencere iznini kontrol edin.",1).show();
 }
 void changed(boolean value){
  if(active==value)return;
  active=value;
  if(value)wasFull=host.full;
  host.full=value||(!host.stopped&&(wasFull||host.getResources().getConfiguration().orientation==Configuration.ORIENTATION_LANDSCAPE));
  host.resize();
 }
}
