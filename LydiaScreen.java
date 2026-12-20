package app.dalgatv.izle;

import android.app.AlertDialog;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;

abstract class LydiaScreen extends androidx.fragment.app.FragmentActivity {
 final int bg=0xff0e0c0b,panel=0xff191615,mint=0xffff493d,gray=0xffb9b1aa;
 final int paper=0xfffaf6ef,rule=0xff332f2c,red=0xffff5a4c;
 final java.util.Locale tr=new java.util.Locale("tr");
 Typeface displayFace;
 TextView print(String value,int size,int color){
  if(displayFace==null)displayFace=Typeface.createFromAsset(getAssets(),"anton.ttf");
  TextView v=text(value,size,color);
  v.setTypeface(displayFace);v.setIncludeFontPadding(false);v.setPadding(0,0,0,0);
  v.setLetterSpacing(.006f);
  return v;
 }
 TextView detail(String value,int color){
  TextView v=text(value,tv?13:11,color);v.setPadding(0,0,0,0);
  v.setTypeface(Typeface.DEFAULT_BOLD);v.setLetterSpacing(.075f);
  v.setSingleLine();v.setEllipsize(android.text.TextUtils.TruncateAt.END);
  return v;
 }
 View rule(int color){View v=new View(this);v.setBackgroundColor(color);return v;}
 TextView serial(String value,boolean playing){
  TextView v=print(value,tv?42:37,playing?mint:0xff554d48);
  v.setSingleLine();v.setAutoSizeTextTypeUniformWithConfiguration(17,tv?42:37,1,android.util.TypedValue.COMPLEX_UNIT_SP);
  v.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);return v;
 }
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
   GradientDrawable focus=surface(0xff44211e,0xff231515,mint,4);
   focus.setStroke(dp(2),mint);
   states.addState(new int[]{key},focus);
  }
  states.addState(new int[]{},selected?surface(mint,mint,mint,4):
    card?new android.graphics.drawable.ColorDrawable(bg):surface(panel,panel,rule,4));
  return states;
 }
 AlertDialog.Builder dialog(){return new AlertDialog.Builder(this,R.style.LydiaDialog);}
 void style(TextView t,boolean selected){
  t.setBackground(reactive(selected,false));
  t.setTextColor(new android.content.res.ColorStateList(new int[][]{{android.R.attr.state_focused},{android.R.attr.state_pressed},{}},new int[]{Color.WHITE,Color.WHITE,selected?bg:paper}));
 }
 class LiveDot extends View{
  final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
  LiveDot(){super(LydiaScreen.this);}
  protected void onDraw(Canvas c){
   float pulse=android.animation.ValueAnimator.areAnimatorsEnabled()?
      (float)(.5+.5*Math.cos(SystemClock.uptimeMillis()*Math.PI/900)):1;
   ink.setColor(mint);
   float x=getWidth()/2f,y=getHeight()/2f;
   ink.setAlpha((int)(50*pulse));c.drawCircle(x,y,dp(6),ink);
   ink.setAlpha(105+(int)(150*pulse));c.drawCircle(x,y,dp(3),ink);
   if(isShown()&&android.animation.ValueAnimator.areAnimatorsEnabled())postInvalidateDelayed(60);
  }
 }
 TextView button(String s,View.OnClickListener fn){TextView t=text(s,15,Color.WHITE);t.setTypeface(Typeface.DEFAULT_BOLD);t.setGravity(Gravity.CENTER);style(t,false);t.setOnClickListener(fn);t.setFocusable(true);return t;}
 void flex(LinearLayout l,View v,int h){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(h),1);p.setMargins(dp(3),dp(4),dp(3),dp(4));l.addView(v,p);}
 final int amber=0xffffa345;
 final class SandTimer extends View {
  final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
  final Path outline=new Path(),sand=new Path();
  SandTimer(int color){
   super(LydiaScreen.this);
   setContentDescription("Taranıyor");
   ink.setColor(color);ink.setStrokeCap(Paint.Cap.ROUND);ink.setStrokeJoin(Paint.Join.ROUND);
   outline.moveTo(-7,-9);outline.lineTo(7,-9);
   outline.moveTo(-7,9);outline.lineTo(7,9);
   outline.moveTo(-5,-9);outline.lineTo(-5,-5);outline.lineTo(5,5);outline.lineTo(5,9);
   outline.moveTo(5,-9);outline.lineTo(5,-5);outline.lineTo(-5,5);outline.lineTo(-5,9);
  }
  @Override protected void onDraw(Canvas c){
   boolean animate=android.animation.ValueAnimator.areAnimatorsEnabled();
   float phase=animate?(SystemClock.uptimeMillis()%1800)/1800f:.4f;
   float fill=Math.min(phase/.78f,1),turn=Math.max(0,(phase-.78f)/.22f);
   c.save();c.translate(getWidth()/2f,getHeight()/2f);
   float scale=Math.min(getWidth(),getHeight())/24f;c.scale(scale,scale);
   c.rotate(180*turn*turn*(3-2*turn));
   ink.setStyle(Paint.Style.STROKE);ink.setStrokeWidth(1.8f);c.drawPath(outline,ink);
   ink.setStyle(Paint.Style.FILL);
   float width=3.5f*(1-fill);
   sand.reset();sand.moveTo(-width,-2-width);sand.lineTo(width,-2-width);sand.lineTo(0,-2);sand.close();
   sand.moveTo(-4,8);sand.lineTo(4,8);sand.lineTo(0,8-5*fill);sand.close();
   c.drawPath(sand,ink);
   if(fill<1)c.drawCircle(0,1+(phase*18%1)*4,.85f,ink);
   c.restore();
   if(animate&&isShown()&&getWindowVisibility()==VISIBLE)postInvalidateDelayed(50);
  }
 }
 LinearLayout scanTitle(String name,int color,String tag){
  LinearLayout row=line(false);
  TextView label=detail(name,color);label.setTag(tag+"Name");
  row.addView(label,-2,-2);
  SandTimer timer=new SandTimer(color);timer.setTag(tag);timer.setVisibility(View.GONE);
  row.addView(timer,dp(26),dp(22));return row;
 }
 TextView vlcButton(){
  TextView button=text("▶   VLC",tv?16:14,0xff241304);
  button.setTag("vlc");button.setGravity(Gravity.CENTER);button.setFocusable(true);
  button.setTypeface(Typeface.DEFAULT_BOLD);button.setSingleLine();
  android.graphics.drawable.StateListDrawable skin=new android.graphics.drawable.StateListDrawable();
  skin.addState(new int[]{android.R.attr.state_pressed},surface(0xffffce86,amber,paper,14));
  skin.addState(new int[]{android.R.attr.state_focused},surface(paper,0xffffdfb5,paper,14));
  skin.addState(new int[]{},surface(0xffffb55e,0xffff922b,amber,14));
  button.setBackground(skin);return button;
 }
}
