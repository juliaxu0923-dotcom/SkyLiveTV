package com.skylivetv.app;
import android.app.Activity;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import android.content.Intent;
import android.net.Uri;
import java.util.*;
import java.io.*;
import com.google.android.exoplayer2.ExoPlayer;
import com.google.android.exoplayer2.MediaItem;
import com.google.android.exoplayer2.Player;
import com.google.android.exoplayer2.PlaybackException;
import com.google.android.exoplayer2.ui.PlayerView;
public class MainActivity extends Activity {
 LanImportServer lanServer; PlayerView view; ExoPlayer player; LinearLayout menu; ArrayList<String> names=new ArrayList<>(), urls=new ArrayList<>(); int current=0, sourceAttempt=0; ArrayList<ArrayList<String>> backupUrls=new ArrayList<>(); Runnable stallCheck, progressCheck; int playbackGeneration=0; boolean discovering=false; long lastDiscovery=0; String lastFailure=""; ScrollView scroll; TextView banner; android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper()); Runnable hide=()->{scroll.setVisibility(View.GONE);banner.setVisibility(View.GONE);scroll.requestFocus();};
 int dp(int n){return (int)(n*getResources().getDisplayMetrics().density+0.5f);}
 void style(Button b){b.setAllCaps(false);b.setTextColor(-1);b.setTextSize(16);b.setGravity(Gravity.CENTER_VERTICAL|Gravity.LEFT);b.setPadding(dp(14),0,dp(8),0);android.graphics.drawable.GradientDrawable normal=new android.graphics.drawable.GradientDrawable();normal.setColor(0xff182536);normal.setCornerRadius(dp(8));android.graphics.drawable.GradientDrawable focused=new android.graphics.drawable.GradientDrawable();focused.setColor(0xff1769aa);focused.setCornerRadius(dp(8));android.graphics.drawable.StateListDrawable bg=new android.graphics.drawable.StateListDrawable();bg.addState(new int[]{android.R.attr.state_focused},focused);bg.addState(new int[]{},normal);b.setBackground(bg);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(48));p.setMargins(dp(8),dp(3),dp(8),dp(3));b.setLayoutParams(p);}
 void showLanImport(){
 if(lanServer==null){try{lanServer=new LanImportServer(data->runOnUiThread(()->importLanPlaylist(data)));lanServer.start();}catch(Exception e){lanServer=null;new android.app.AlertDialog.Builder(this).setTitle("启动失败").setMessage(e.toString()).setPositiveButton("确定",null).show();return;}}
 String message="手机与电视连接同一 Wi-Fi，浏览器打开：\\n"+lanServer.address(this)+"\\n\\n六位配对码："+lanServer.pin()+"\\n\\n支持上传 M3U、TXT，或粘贴内容；导入时保留原有频道。";
 new android.app.AlertDialog.Builder(this).setTitle("牛BTV 手机导入").setMessage(message).setPositiveButton("关闭",null).show();
 }
 void importLanPlaylist(String data){
 int before=names.size();
 // Accept standard M3U as well as name,url TXT lines.
 StringBuilder m3u=new StringBuilder();String name="频道";
 for(String raw:data.split("\\r?\\n")){
  String line=raw.trim();if(line.isEmpty())continue;
  if(line.startsWith("#EXTINF:")){int comma=line.indexOf(',');if(comma>=0)name=line.substring(comma+1).trim();continue;}
  if(line.startsWith("http://")||line.startsWith("https://")){m3u.append("#EXTINF:-1,").append(name).append((char)10).append(line).append((char)10);name="频道";continue;}
  int comma=line.indexOf(',');if(comma>0){String u=line.substring(comma+1).trim();if(u.startsWith("http://")||u.startsWith("https://")){m3u.append("#EXTINF:-1,").append(line.substring(0,comma).trim()).append((char)10).append(u).append((char)10);}}
 }
 String parsed=m3u.toString();if(parsed.isEmpty()){Toast.makeText(this,"未找到有效直播源",Toast.LENGTH_LONG).show();return;}
 // Persist all imported sources separately, so built-in channels remain intact.
 String old=getPreferences(0).getString("lan_playlist","");
 getPreferences(0).edit().putString("lan_playlist",old+"\n"+parsed).apply();
 parse(parsed);
 Toast.makeText(this,"已追加 "+(names.size()-before)+" 个频道",Toast.LENGTH_LONG).show();
 }
 void showDiagnostics(){String url="";if(current>=0&&current<urls.size()){url=sourceAttempt==0?urls.get(current):sourceAttempt-1<backupUrls.get(current).size()?backupUrls.get(current).get(sourceAttempt-1):"";}String host=url.isEmpty()?"未知":String.valueOf(Uri.parse(url).getHost());String channel=current>=0&&current<names.size()?names.get(current):"未选择";String info="频道："+channel+"\n线路："+(sourceAttempt+1)+"\n服务器："+host+"\n最后错误："+(lastFailure.isEmpty()?"暂无":lastFailure)+"\n状态："+(discovering?"正在联网寻源":player.getPlaybackState()==Player.STATE_READY?"播放中":player.getPlaybackState()==Player.STATE_BUFFERING?"缓冲中":"未播放/失败")+"\n网络测试：请关闭 VPN 后截图此页";new android.app.AlertDialog.Builder(this).setTitle("牛BTV 播放诊断").setMessage(info).setPositiveButton("关闭",null).show();}
 void showMenu(){scroll.setVisibility(View.VISIBLE);handler.removeCallbacks(hide);if(menu.getChildCount()>current+4)menu.getChildAt(current+4).requestFocus();else menu.getChildAt(0).requestFocus();}
 public void onCreate(Bundle b){super.onCreate(b);getWindow().addFlags(128);getWindow().getDecorView().setSystemUiVisibility(5894); android.widget.FrameLayout root=new android.widget.FrameLayout(this);root.setBackgroundColor(0xff000000);menu=new LinearLayout(this);menu.setOrientation(1);scroll=new ScrollView(this);scroll.setBackgroundColor(0xee101b29);scroll.addView(menu);view=new PlayerView(this);view.setUseController(false);view.setFocusable(false);view.setFocusableInTouchMode(false);player=new ExoPlayer.Builder(this).build();view.setPlayer(player);root.addView(view,new FrameLayout.LayoutParams(-1,-1));root.addView(scroll,new FrameLayout.LayoutParams(dp(250),-1,Gravity.LEFT));banner=new TextView(this);banner.setTextColor(-1);banner.setTextSize(22);banner.setPadding(dp(18),dp(10),dp(18),dp(10));banner.setBackgroundColor(0xdd101b29);FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.RIGHT);bp.setMargins(0,dp(24),dp(24),0);root.addView(banner,bp);view.setOnClickListener(v->showMenu());setContentView(root);player.addListener(new Player.Listener(){public void onPlaybackStateChanged(int state){if(state==Player.STATE_READY){scheduleProgressCheck();lastFailure="";if(stallCheck!=null)handler.removeCallbacks(stallCheck);banner.setText(names.get(current)+" · 源"+(sourceAttempt+1)+" 播放中");handler.removeCallbacks(hide);handler.postDelayed(hide,2500);}else if(state==Player.STATE_BUFFERING){scheduleStall();}} public void onPlayerError(PlaybackException error){tryNextSource(error.getErrorCodeName());}});Button add=new Button(this);add.setText("牛BTV  ·  导入频道");style(add);menu.addView(add);add.setOnClickListener(v->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,1);});Button manual=new Button(this);manual.setText("＋ 添加直播地址");style(manual);menu.addView(manual);manual.setOnClickListener(v->{EditText e=new EditText(this);e.setHint("https://.../live.m3u8");new android.app.AlertDialog.Builder(this).setTitle("直播地址").setView(e).setPositiveButton("播放",(d,w)->{String u=e.getText().toString().trim();if(!u.isEmpty()){addChannel("自定义频道",u);play(urls.size()-1);}}).setNegativeButton("取消",null).show();});Button lan=new Button(this);lan.setText("手机局域网导入直播源");style(lan);menu.addView(lan);lan.setOnClickListener(v->showLanImport());Button diag=new Button(this);diag.setText("查看播放诊断（失败原因）");style(diag);menu.addView(diag);diag.setOnClickListener(v->showDiagnostics());String saved=getPreferences(0).getString("playlist","");if(saved.isEmpty()){addChannel("CCTV-1 综合","http://117.148.179.155/PLTV/88888888/224/3221231468/index.m3u8");addChannel("CCTV-2 财经","http://117.148.179.147/PLTV/88888888/224/3221231678/index.m3u8");addChannel("CCTV-4 中文国际","http://117.148.179.182/PLTV/88888888/224/3221231726/index.m3u8");addChannel("CCTV-5 体育","http://39.136.18.76/cdnrrs.gz.chinamobile.com/PLTV/88888888/224/3221226024/1/index.m3u8?fmt=ts2hls");addChannel("CCTV-3 综艺","http://39.134.115.163:8080/PLTV/88888910/224/3221225647/index.m3u8");addChannel("CCTV-5+ 体育赛事","http://39.134.115.163:8080/PLTV/88888910/224/3221225649/index.m3u8");addChannel("CCTV-6 电影","http://39.134.115.163:8080/PLTV/88888910/224/3221225650/index.m3u8");addChannel("CCTV-7 国防军事","http://39.134.115.163:8080/PLTV/88888910/224/3221225624/index.m3u8");addChannel("CCTV-8 电视剧","http://39.134.115.163:8080/PLTV/88888910/224/3221225635/index.m3u8");addChannel("CCTV-9 纪录","http://39.134.115.163:8080/PLTV/88888910/224/3221225626/index.m3u8");addChannel("CCTV-10 科教","http://39.134.115.163:8080/PLTV/88888910/224/3221225627/index.m3u8");addChannel("CCTV-11 戏曲","http://39.134.115.163:8080/PLTV/88888910/224/3221225628/index.m3u8");addChannel("CCTV-12 社会与法","http://39.134.115.163:8080/PLTV/88888910/224/3221225629/index.m3u8");addChannel("CCTV-13 新闻","http://39.134.115.163:8080/PLTV/88888910/224/3221225638/index.m3u8");addChannel("CCTV-14 少儿","http://39.134.115.163:8080/PLTV/88888910/224/3221225639/index.m3u8");addChannel("CCTV-15 音乐","http://39.134.115.163:8080/PLTV/88888910/224/3221225641/index.m3u8");addChannel("CCTV-16 奥林匹克","http://ottrrs.hl.chinamobile.com/TVOD/88888888/224/3221226100/index.m3u8");addChannel("CCTV-17 农业农村","http://39.134.115.163:8080/PLTV/88888910/224/3221225908/index.m3u8");addChannel("湖南卫视","http://120.196.232.43:8088/rrs03.hw.gmcc.net/PLTV/651/224/3221226698/1.m3u8");addChannel("江西卫视","https://live.yormb.cn/?id=jxws");addChannel("浙江卫视","https://live.yormb.cn/?id=zjws");addChannel("江苏卫视","https://live.yormb.cn/?id=jsws");addChannel("东方卫视","https://live.yormb.cn/?id=dfws");addChannel("广东卫视","https://live.yormb.cn/?id=gdws");addChannel("北京卫视","https://live.yormb.cn/?id=bjws");addChannel("山东卫视","https://live.yormb.cn/?id=sdws");addChannel("安徽卫视","https://live.yormb.cn/?id=ahws");addChannel("四川卫视","https://live.yormb.cn/?id=scws");addChannel("湖北卫视","https://live.yormb.cn/?id=hubeiws");addChannel("河南卫视","https://live.yormb.cn/?id=henanws");addChannel("CGTN","https://english-livebkali.cgtn.com/live/encgtn.m3u8");addChannel("NHK World","https://masterpl.hls.nhkworld.jp/hls/w/live/smarttv.m3u8");addChannel("France 24","https://live.france24.com/hls/live/2037218-b/F24_EN_HI_HLS/master_5000.m3u8");addChannel("TRT World","https://tv-trtworld.medya.trt.com.tr/master.m3u8");addChannel("TV BRICS 中文","https://chibrics.mediacdn.ru/cdn/brics/chinese/tracks-v1a1/mono.m3u8");}else{parse(saved);}addDefaultBackups();parse(getPreferences(0).getString("lan_playlist",""));add.requestFocus();scroll.setVisibility(View.VISIBLE);banner.setText("请选择频道开始播放");banner.setVisibility(View.VISIBLE);}
 void addChannel(String n,String u){names.add(n);urls.add(u);backupUrls.add(new ArrayList<String>());int index=urls.size()-1;Button b=new Button(this);b.setText(String.format(java.util.Locale.US,"%02d  %s",index+1,n));style(b);menu.addView(b);b.setOnClickListener(v->play(index));}
 void parse(String data){String name="频道";for(String line:data.split("\\r?\\n")){line=line.trim();if(line.startsWith("#EXTINF:")){int p=line.indexOf(',');if(p>=0)name=line.substring(p+1);}else if(line.startsWith("http://")||line.startsWith("https://")){addChannel(name,line);name="频道";}}}

 void addBackup(String channel,String url){for(int i=0;i<names.size();i++){if(names.get(i).startsWith(channel)&&!urls.get(i).equals(url)&&!backupUrls.get(i).contains(url)){backupUrls.get(i).add(url);return;}}}
 void addDefaultBackups(){
 addBackup("江西卫视","http://122.230.62.228:9901/tsfile/live/0138_1.m3u8?key=txiptv&playlive=1&authid=0");
 addBackup("江西卫视","http://101.66.198.176:9901/tsfile/live/0138_1.m3u8?key=txiptv&playlive=0&authid=0");
 addBackup("浙江卫视","http://hw-m-l.cztv.com/channels/lantian/channel01/1080p.m3u8");
 addBackup("浙江卫视","http://39.134.115.163:8080/PLTV/88888910/224/3221225703/index.m3u8");
 addBackup("江苏卫视","http://101.66.198.176:9901/tsfile/live/0017_1.m3u8?key=txiptv&playlive=0&authid=0");
 addBackup("江苏卫视","http://122.230.62.228:9901/tsfile/live/0127_1.m3u8?key=txiptv&playlive=1&authid=0");
 addBackup("广东卫视","http://shangyan-livod-cdn.cmsrict.com/gitv_live/G_GUANGDONG-HQ/G_GUANGDONG-HQ.m3u8");
 addBackup("湖北卫视","http://221.2.36.34:8888/newlive/live/hls/34/live.m3u8");
 addBackup("湖南卫视","http://120.196.232.43:8088/rrs03.hw.gmcc.net/PLTV/651/224/3221226698/1.m3u8");
 addBackup("河南卫视","https://stream1.freetv.fun/7331faf4032e9de329e2c041cd9fa6f95fad0683ef1937a7bbbb76322856b9eb.m3u8");

 addBackup("CCTV-3","http://74.91.26.218:82/live/cctv3hd.m3u8");
 addBackup("CCTV-6","http://74.91.26.218:82/live/cctv6hd.m3u8");
 addBackup("CCTV-7","http://74.91.26.218:82/live/cctv7hd.m3u8");
 addBackup("CCTV-8","http://74.91.26.218:82/live/cctv8hd.m3u8");
 addBackup("CCTV-9","http://74.91.26.218:82/live/cctv9hd.m3u8");
 addBackup("CCTV-10","http://74.91.26.218:82/live/cctv10hd.m3u8");
 addBackup("CCTV-11","http://74.91.26.218:82/live/cctv11hd.m3u8");
 addBackup("CCTV-12","http://74.91.26.218:82/live/cctv12hd.m3u8");
 addBackup("CCTV-13","http://74.91.26.218:82/live/cctv13hd.m3u8");
 addBackup("CCTV-14","http://74.91.26.218:82/live/cctv14hd.m3u8");
 addBackup("CCTV-15","http://74.91.26.218:82/live/cctv15hd.m3u8");
 addBackup("CCTV-16","http://74.91.26.218:82/live/cctv16hd.m3u8");
 addBackup("CCTV-17","http://74.91.26.218:82/live/cctv17hd.m3u8");
 addBackup("CCTV-3","https://smt.goiptv.us.ci/cctv3hd/playlist.m3u8");
 addBackup("CCTV-5+","https://smt.goiptv.us.ci/cctv5phd/playlist.m3u8");
 addBackup("CCTV-6","https://smt.goiptv.us.ci/cctv6hd/playlist.m3u8");
 addBackup("CCTV-7","https://smt.goiptv.us.ci/cctv7hd/playlist.m3u8");
 addBackup("CCTV-8","https://smt.goiptv.us.ci/cctv8hd/playlist.m3u8");
 addBackup("CCTV-9","https://smt.goiptv.us.ci/cctv9hd/playlist.m3u8");
 addBackup("CCTV-10","https://smt.goiptv.us.ci/cctv10hd/playlist.m3u8");
 addBackup("CCTV-11","https://smt.goiptv.us.ci/cctv11hd/playlist.m3u8");
 addBackup("CCTV-12","https://smt.goiptv.us.ci/cctv12hd/playlist.m3u8");
 addBackup("CCTV-13","https://smt.goiptv.us.ci/cctv13hd/playlist.m3u8");
 addBackup("CCTV-14","https://smt.goiptv.us.ci/cctv14hd/playlist.m3u8");
 addBackup("CCTV-15","https://smt.goiptv.us.ci/cctv15hd/playlist.m3u8");
 addBackup("CCTV-16","https://smt.goiptv.us.ci/cctv16hd/playlist.m3u8");
 addBackup("CCTV-17","https://smt.goiptv.us.ci/cctv17hd/playlist.m3u8");
 addBackup("CCTV-1","http://shangyan-livod-cdn.cmsrict.com/gitv_live/G_CCTV-1-HQ/G_CCTV-1-HQ.m3u8");
 addBackup("CCTV-1","https://liveplay-srs.voc.com.cn/hls/tv/134_180adf.m3u8");
 addBackup("CCTV-2","http://74.91.26.218:82/live/cctv2hd.m3u8");
 addBackup("CCTV-4","http://74.91.26.218:82/live/cctv4hd.m3u8");
 addBackup("江西卫视","http://112.25.48.68/live/program/live/jxwshd/4000000/mnf.m3u8");
 addBackup("江苏卫视","http://112.25.48.68/live/program/live/jswshd/4000000/mnf.m3u8");
 addBackup("浙江卫视","http://112.25.48.68/live/program/live/zjwshd/4000000/mnf.m3u8");
 }
 void scheduleStall(){if(stallCheck!=null)handler.removeCallbacks(stallCheck);final int channel=current,attempt=sourceAttempt;stallCheck=()->{if(current==channel&&sourceAttempt==attempt&&player.getPlaybackState()==Player.STATE_BUFFERING)tryNextSource("缓冲超时");};handler.postDelayed(stallCheck,12000);}
 void scheduleProgressCheck(){if(progressCheck!=null)handler.removeCallbacks(progressCheck);final int channel=current,attempt=sourceAttempt,generation=playbackGeneration;final long initial=player.getCurrentPosition();progressCheck=()->{if(channel!=current||attempt!=sourceAttempt||generation!=playbackGeneration)return;if(player.getPlaybackState()==Player.STATE_READY&&player.isPlaying()){long advanced=player.getCurrentPosition()-initial;if(advanced<1500){tryNextSource("画面播放进度停滞");return;}}else if(player.getPlaybackState()==Player.STATE_BUFFERING){scheduleStall();return;} };handler.postDelayed(progressCheck,20000);}
 void tryNextSource(String reason){lastFailure=reason;android.util.Log.w("NiuBTV","Channel="+names.get(current)+" source="+sourceAttempt+" failed: "+reason);if(stallCheck!=null)handler.removeCallbacks(stallCheck);if(current<0||current>=backupUrls.size())return;ArrayList<String> backups=backupUrls.get(current);if(sourceAttempt<backups.size()){sourceAttempt++;banner.setText(names.get(current)+" · 切换备用源 "+sourceAttempt+"/"+backups.size());banner.setVisibility(View.VISIBLE);startCurrentSource();}else{handler.removeCallbacks(hide);scroll.setVisibility(View.VISIBLE);banner.setText(names.get(current)+" 正在联网寻找直播源…");banner.setVisibility(View.VISIBLE);discoverSources(current,playbackGeneration,reason);}}

 // Only one lightweight network lookup at a time. Parse public M3U playlists off the UI thread.
 void discoverSources(final int channel,final int generation,final String reason){
  if(discovering){banner.setText(names.get(channel)+" 正在搜索，请稍候 · "+reason);return;}
  if(System.currentTimeMillis()-lastDiscovery<60000){banner.setText(names.get(channel)+" 全部线路失败："+reason+"（60秒后可重新搜索）");return;}
  discovering=true;lastDiscovery=System.currentTimeMillis();
  new Thread(()->{
   final ArrayList<String> found=new ArrayList<String>();final ArrayList<String> errors=new ArrayList<String>();
   String[] catalogs={"https://iptv-org.github.io/iptv/countries/cn.m3u","https://raw.githubusercontent.com/iptv-org/iptv/master/streams/cn.m3u"};
   String wanted=names.get(channel).split(" ")[0].trim();
   for(String catalog:catalogs){
    if(found.size()>=8)break;
    java.net.HttpURLConnection conn=null;
    try{
     conn=(java.net.HttpURLConnection)new java.net.URL(catalog).openConnection();
     conn.setConnectTimeout(4500);conn.setReadTimeout(4500);conn.setInstanceFollowRedirects(true);
     if(conn.getResponseCode()!=200){errors.add("HTTP "+conn.getResponseCode());continue;}
     BufferedReader reader=new BufferedReader(new InputStreamReader(conn.getInputStream(),"UTF-8"));
     String line,tag="";int count=0;
     while((line=reader.readLine())!=null&&count++<18000&&found.size()<8){
      line=line.trim();
      if(line.startsWith("#EXTINF")){tag=line;}
      else if(line.startsWith("http://")||line.startsWith("https://")){
       String normalized=tag.toUpperCase(java.util.Locale.US).replace(" ","").replace("_","").replace("-","");
       String key=wanted.toUpperCase(java.util.Locale.US).replace(" ","").replace("-","");
       // Match channel numbers exactly: CCTV-1 must not accidentally match CCTV-10/11/13.
       boolean matches=false;
       if(key.startsWith("CCTV") && key.length()>4){
        String number=key.substring(4);
        matches=normalized.matches(".*CCTV"+java.util.regex.Pattern.quote(number)+"(?![0-9+]).*");
       }else{matches=normalized.contains(key);}
       if(matches&&!line.contains("127.0.0.1")&&!line.contains("localhost")&&!found.contains(line))found.add(line);
       tag="";
      }
     }
     reader.close();
    }catch(Exception ex){errors.add(ex.getClass().getSimpleName());android.util.Log.w("NiuBTV","Catalog unreachable: "+catalog,ex);}finally{if(conn!=null)conn.disconnect();}
   }
   handler.post(()->{
    discovering=false;
    if(channel!=current||generation!=playbackGeneration)return;
    int added=0;
    for(String candidate:found){
     if(!candidate.equals(urls.get(channel))&&!backupUrls.get(channel).contains(candidate)){
      backupUrls.get(channel).add(candidate);added++;
     }
    }
    if(added>0){banner.setText(names.get(channel)+" 找到"+added+"条候选线路，正在尝试");startCurrentSourceFromDiscovery();}
    else{banner.setText(names.get(channel)+" 无可用新线路："+reason+(errors.isEmpty()?"（列表未匹配）":"（获取列表失败："+errors.get(0)+"）"));banner.setVisibility(View.VISIBLE);}
   });
  }).start();
 }
 void startCurrentSourceFromDiscovery(){
  if(sourceAttempt<backupUrls.get(current).size()){sourceAttempt++;startCurrentSource();}
 }
 void startCurrentSource(){if(stallCheck!=null)handler.removeCallbacks(stallCheck);if(progressCheck!=null)handler.removeCallbacks(progressCheck);String url=sourceAttempt==0?urls.get(current):backupUrls.get(current).get(sourceAttempt-1);player.stop();player.clearMediaItems();android.util.Log.i("NiuBTV","Try "+names.get(current)+" source "+sourceAttempt+" host="+Uri.parse(url).getHost());player.setMediaItem(MediaItem.fromUri(url));player.prepare();player.play();scheduleStall();}
 void play(int i){if(i<0||i>=urls.size())return;lastFailure="";current=i;playbackGeneration++;sourceAttempt=0;banner.setText(String.format(java.util.Locale.US,"%02d  %s   ·   直播",i+1,names.get(i)));banner.setVisibility(View.VISIBLE);handler.removeCallbacks(hide);scroll.setVisibility(View.GONE);startCurrentSource();}

 protected void onActivityResult(int r,int c,Intent d){super.onActivityResult(r,c,d);if(r==1&&c==RESULT_OK&&d!=null){try(InputStream in=getContentResolver().openInputStream(d.getData());ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){out.write(buf,0,n);}String s=out.toString("UTF-8");getPreferences(0).edit().putString("playlist",s).apply();while(menu.getChildCount()>4)menu.removeViewAt(4);names.clear();urls.clear();backupUrls.clear();parse(s);addDefaultBackups();parse(getPreferences(0).getString("lan_playlist",""));if(!urls.isEmpty())play(0);else Toast.makeText(this,"没有可用频道",0).show();}catch(Exception e){Toast.makeText(this,"导入失败",0).show();}}}
 public boolean dispatchKeyEvent(KeyEvent e){if(e.getAction()!=KeyEvent.ACTION_DOWN)return super.dispatchKeyEvent(e);int k=e.getKeyCode();if(k==KeyEvent.KEYCODE_BACK&&scroll.getVisibility()==View.VISIBLE){hide.run();return true;}if(k==KeyEvent.KEYCODE_MENU||k==KeyEvent.KEYCODE_DPAD_LEFT||(scroll.getVisibility()!=View.VISIBLE&&(k==KeyEvent.KEYCODE_DPAD_CENTER||k==KeyEvent.KEYCODE_ENTER))){showMenu();return true;}if(scroll.getVisibility()!=View.VISIBLE&&!urls.isEmpty()&&(k==KeyEvent.KEYCODE_DPAD_UP||k==KeyEvent.KEYCODE_DPAD_DOWN||k==KeyEvent.KEYCODE_CHANNEL_UP||k==KeyEvent.KEYCODE_CHANNEL_DOWN)){boolean up=k==KeyEvent.KEYCODE_DPAD_UP||k==KeyEvent.KEYCODE_CHANNEL_UP;play((current+(up?1:urls.size()-1))%urls.size());return true;}return super.dispatchKeyEvent(e);}
 public boolean onKeyDown(int k,KeyEvent e){if(k==KeyEvent.KEYCODE_MENU||(scroll.getVisibility()!=View.VISIBLE&&(k==KeyEvent.KEYCODE_DPAD_CENTER||k==KeyEvent.KEYCODE_ENTER||k==KeyEvent.KEYCODE_DPAD_LEFT))){showMenu();return true;}if(k==KeyEvent.KEYCODE_BACK&&scroll.getVisibility()==View.VISIBLE){hide.run();return true;}if(scroll.getVisibility()!=View.VISIBLE&&!urls.isEmpty()&&(k==KeyEvent.KEYCODE_DPAD_UP||k==KeyEvent.KEYCODE_DPAD_DOWN)){play((current+(k==KeyEvent.KEYCODE_DPAD_UP?1:urls.size()-1))%urls.size());return true;}if(!urls.isEmpty()&&(k==KeyEvent.KEYCODE_CHANNEL_UP||k==KeyEvent.KEYCODE_CHANNEL_DOWN)){play((current+(k==KeyEvent.KEYCODE_CHANNEL_UP?1:urls.size()-1))%urls.size());return true;}return super.onKeyDown(k,e);}
 protected void onStop(){super.onStop();if(player!=null)player.pause();}protected void onDestroy(){if(lanServer!=null)lanServer.stop();handler.removeCallbacks(hide);if(stallCheck!=null)handler.removeCallbacks(stallCheck);if(progressCheck!=null)handler.removeCallbacks(progressCheck);if(player!=null)player.release();super.onDestroy();}
}