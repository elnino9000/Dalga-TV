package app.dalgatv.izle;

import android.app.AlertDialog;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;

abstract class LydiaScreen extends androidx.fragment.app.FragmentActivity {
 final int bg=0xff070908,panel=0xff171a1c,mint=0xff54f5d0,gray=0xffa9b5b5;
 int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 LinearLayout line(boolean column){LinearLayout l=new LinearLayout(this);l.setOrientation(column?1:0);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
 TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextColor(color);t.setTextSize(size);if(size>=15)t.setTypeface(Typeface.DEFAULT_BOLD);t.setGravity(Gravity.CENTER_VERTICAL);t.setPadding(dp(10),dp(5),dp(10),dp(5));return t;}
 boolean tv;
 android.graphics.drawable.GradientDrawable surface(int start,int end,int border,int radius){
  GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{start,end});
  d.setCornerRadius(dp(radius));d.setStroke(dp(1),border);return d;
 }
 android.graphics.drawable.StateListDrawable reactive(boolean selected,boolean card){
  android.graphics.drawable.StateListDrawable states=new android.graphics.drawable.StateListDrawable();
  for(int key:new int[]{android.R.attr.state_pressed,android.R.attr.state_focused,android.R.attr.state_selected}){
   GradientDrawable focus=surface(0xff20443e,0xff102522,mint,card?18:12);
   focus.setStroke(dp(2),mint);
   states.addState(new int[]{key},focus);
  }
  states.addState(new int[]{},selected?surface(0xff74ffdf,0xff35dbba,0xff6df5d8,12):
    card?surface(0xff1c2021,0xff111415,0xff2a3031,18):surface(panel,0xff121516,0xff292f30,12));
  return states;
 }
 AlertDialog.Builder dialog(){return new AlertDialog.Builder(this,R.style.LydiaDialog);}
 void style(TextView t,boolean selected){
  t.setBackground(reactive(selected,false));
  t.setTextColor(new android.content.res.ColorStateList(new int[][]{{android.R.attr.state_focused},{android.R.attr.state_pressed},{}},new int[]{Color.WHITE,Color.WHITE,selected?bg:0xffc7d3d1}));
 }
 class LiveDot extends View{
  final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
  LiveDot(){super(LydiaScreen.this);}
  protected void onDraw(Canvas c){
   float pulse=android.animation.ValueAnimator.areAnimatorsEnabled()?
      (float)(.5+.5*Math.cos(SystemClock.uptimeMillis()*Math.PI/900)):1;
   ink.setColor(0xffff5166);
   float x=getWidth()/2f,y=getHeight()/2f;
   ink.setAlpha((int)(50*pulse));c.drawCircle(x,y,dp(6),ink);
   ink.setAlpha(105+(int)(150*pulse));c.drawCircle(x,y,dp(3),ink);
   if(isShown()&&android.animation.ValueAnimator.areAnimatorsEnabled())postInvalidateDelayed(60);
  }
 }
 LinearLayout badge(boolean live){
  LinearLayout tag=line(false);
  tag.setBackground(surface(live?0xff42191f:panel,live?0xff30171c:panel,live?0xff60252f:panel,7));
  tag.setPadding(dp(6),0,dp(8),0);
  if(live)tag.addView(new LiveDot(),dp(15),dp(20));
  TextView label=text(live?"CANLI":"KONTROL",10,live?0xffff9da7:gray);
  label.setLetterSpacing(.07f);label.setTypeface(Typeface.DEFAULT_BOLD);label.setPadding(dp(2),0,0,0);
  tag.addView(label,-2,dp(22));return tag;
 }
 TextView sectionTitle(String name){
  TextView heading=text(name,tv?13:11,gray);heading.setLetterSpacing(.12f);
  heading.setTypeface(Typeface.DEFAULT_BOLD);heading.setPadding(dp(3),0,0,0);
  return heading;
 }
 TextView tile(String value,boolean highlighted){
  TextView v=text(value,tv?16:14,highlighted?bg:mint);
  v.setGravity(Gravity.CENTER);v.setTypeface(Typeface.DEFAULT_BOLD);v.setPadding(0,0,0,0);
  v.setBackground(highlighted?surface(mint,0xff32dabc,mint,14):surface(0xff213632,0xff142825,0xff284a43,14));
  return v;
 }
 TextView button(String s,View.OnClickListener fn){TextView t=text(s,15,Color.WHITE);t.setTypeface(Typeface.DEFAULT_BOLD);t.setGravity(Gravity.CENTER);style(t,false);t.setOnClickListener(fn);t.setFocusable(true);return t;}
 void flex(LinearLayout l,View v,int h){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(h),1);p.setMargins(dp(3),dp(4),dp(3),dp(4));l.addView(v,p);}
}
