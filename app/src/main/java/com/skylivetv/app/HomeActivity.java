package com.skylivetv.app;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.Gravity;
import android.widget.*;

/** Launcher only. Live TV remains in its original activity and preference file. */
public final class HomeActivity extends Activity {
 boolean opening;long confirmDownTime=-1;
 void openFeature(Class<? extends Activity> target){
  if(opening)return;opening=true;
  try{startActivity(new Intent(this,target).putExtra(RemoteEntryGuard.EXTRA_DOWN_TIME,confirmDownTime));}
  catch(RuntimeException error){opening=false;new android.app.AlertDialog.Builder(this).setTitle("暂时无法打开").setMessage(error.getMessage()).setPositiveButton("关闭",null).show();}
 }
 @Override protected void onResume(){super.onResume();opening=false;}
 @Override public boolean dispatchKeyEvent(KeyEvent event){if(RemoteEntryGuard.confirm(event.getKeyCode())&&event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0)confirmDownTime=event.getDownTime();return super.dispatchKeyEvent(event);}
 @Override public void onCreate(Bundle state){
  super.onCreate(state);getWindow().getDecorView().setSystemUiVisibility(5894);
  LinearLayout root=TvUi.column(this);root.setGravity(Gravity.CENTER_VERTICAL);root.setBackgroundColor(0xff0b1422);root.setPadding(TvUi.dp(this,48),TvUi.dp(this,32),TvUi.dp(this,48),TvUi.dp(this,32));
  TextView brand=TvUi.text(this,"牛BTV",38);root.addView(brand);TextView hint=TvUi.text(this,"选择想看的内容",22);hint.setPadding(0,TvUi.dp(this,8),0,TvUi.dp(this,32));root.addView(hint);
  LinearLayout choices=TvUi.row(this);
  Button live=TvUi.button(this,"电视直播\n实时频道 · 熟悉的选台与锁源");
  Button vod=TvUi.button(this,"影视资源\n国产新剧 · 动态更新 · 官方选集");
  for(Button button:new Button[]{live,vod}){button.setTextSize(26);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,TvUi.dp(this,190),1);p.setMargins(0,0,TvUi.dp(this,20),0);choices.addView(button,p);}
  live.setOnClickListener(v->openFeature(MainActivity.class));vod.setOnClickListener(v->openFeature(VodActivity.class));root.addView(choices);
  TextView keys=TvUi.text(this,"← → 选择    确定进入    返回退出",18);keys.setPadding(0,TvUi.dp(this,28),0,0);root.addView(keys);setContentView(root);live.requestFocus();
 }
}
