package com.skylivetv.app;
import android.app.Activity;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import android.content.Intent;
import android.net.Uri;
import androidx.media3.common.MediaItem;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;
import java.util.*;
import java.io.*;
public class MainActivity extends Activity {
 ExoPlayer player; PlayerView view; LinearLayout menu; ArrayList<String> names=new ArrayList<>(), urls=new ArrayList<>(); int current=0;
 public void onCreate(Bundle b){super.onCreate(b);getWindow().addFlags(128);getWindow().getDecorView().setSystemUiVisibility(5894); LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.HORIZONTAL);menu=new LinearLayout(this);menu.setOrientation(1);ScrollView scroll=new ScrollView(this);scroll.addView(menu);root.addView(scroll,new LinearLayout.LayoutParams(300,-1));view=new PlayerView(this);root.addView(view,new LinearLayout.LayoutParams(0,-1,1));setContentView(root);player=new ExoPlayer.Builder(this).build();view.setPlayer(player);view.setUseController(false);Button add=new Button(this);add.setText("导入 M3U 直播列表");menu.addView(add);add.setOnClickListener(v->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,1);});Button manual=new Button(this);manual.setText("添加直播地址");menu.addView(manual);manual.setOnClickListener(v->{EditText e=new EditText(this);e.setHint("https://.../live.m3u8");new android.app.AlertDialog.Builder(this).setTitle("直播地址").setView(e).setPositiveButton("播放",(d,w)->{String u=e.getText().toString().trim();if(!u.isEmpty()){addChannel("自定义频道",u);play(urls.size()-1);}}).setNegativeButton("取消",null).show();});String saved=getPreferences(0).getString("playlist","");if(saved.isEmpty()){addChannel("CGTN","https://english-livebkali.cgtn.com/live/encgtn.m3u8");addChannel("NHK World","https://masterpl.hls.nhkworld.jp/hls/w/live/smarttv.m3u8");addChannel("France 24","https://live.france24.com/hls/live/2037218-b/F24_EN_HI_HLS/master_5000.m3u8");addChannel("TRT World","https://tv-trtworld.medya.trt.com.tr/master.m3u8");addChannel("TV BRICS 中文","https://chibrics.mediacdn.ru/cdn/brics/chinese/tracks-v1a1/mono.m3u8");}else{parse(saved);}add.requestFocus();if(!urls.isEmpty())play(0);}
 void addChannel(String n,String u){names.add(n);urls.add(u);int index=urls.size()-1;Button b=new Button(this);b.setText(n);menu.addView(b);b.setOnClickListener(v->play(index));}
 void parse(String data){String name="频道";for(String line:data.split("\\r?\\n")){line=line.trim();if(line.startsWith("#EXTINF:")){int p=line.indexOf(',');if(p>=0)name=line.substring(p+1);}else if(line.startsWith("http://")||line.startsWith("https://")){addChannel(name,line);name="频道";}}}
 void play(int i){if(i<0||i>=urls.size())return;current=i;player.setMediaItem(MediaItem.fromUri(urls.get(i)));player.prepare();player.play();}
 protected void onActivityResult(int r,int c,Intent d){super.onActivityResult(r,c,d);if(r==1&&c==RESULT_OK&&d!=null){try(InputStream in=getContentResolver().openInputStream(d.getData());ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){out.write(buf,0,n);}String s=out.toString("UTF-8");getPreferences(0).edit().putString("playlist",s).apply();while(menu.getChildCount()>2)menu.removeViewAt(2);names.clear();urls.clear();parse(s);if(!urls.isEmpty())play(0);else Toast.makeText(this,"没有可用频道",0).show();}catch(Exception e){Toast.makeText(this,"导入失败",0).show();}}}
 public boolean onKeyDown(int k,KeyEvent e){if(!urls.isEmpty()&&(k==KeyEvent.KEYCODE_CHANNEL_UP||k==KeyEvent.KEYCODE_CHANNEL_DOWN)){play((current+(k==KeyEvent.KEYCODE_CHANNEL_UP?1:urls.size()-1))%urls.size());return true;}return super.onKeyDown(k,e);}
 protected void onStop(){super.onStop();if(player!=null)player.pause();}protected void onDestroy(){if(player!=null)player.release();super.onDestroy();}
}