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
 LanImportServer lanServer; PlayerView view; ExoPlayer player; LinearLayout menu; ArrayList<String> names=new ArrayList<>(), urls=new ArrayList<>(); int current=0, sourceAttempt=0; ArrayList<ArrayList<String>> backupUrls=new ArrayList<>(); Runnable stallCheck, progressCheck; int playbackGeneration=0; boolean discovering=false, stopped=false, destroyed=false; final HashMap<String,Long> lastDiscoveries=new HashMap<>(); String lastFailure=""; ScrollView scroll; TextView banner; android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper()); Runnable hide=()->{scroll.setVisibility(View.GONE);banner.setVisibility(View.GONE);view.getRootView().requestFocus();};
 final SessionHealth sessionHealth=new SessionHealth(); int sourceGeneration=0; long bufferingSince=0;
 Player.Listener playbackListener; Runnable errorCheck;
 Runnable lockCheck;
 Runnable recoveryCheck; boolean waitingRecovery=false, hasStarted=false;
 final RecoveryPolicy recoveryPolicy=new RecoveryPolicy(); long readySince=0;
 String activeSourceUrl="",lastRecoveryAction="暂无"; boolean networkStateKnown=false,lastNetworkConnected=false;
 String lastWorkingUrl=""; boolean firstFrameRendered=false;
 android.content.BroadcastReceiver networkReceiver;
 final HashSet<String> failedSources=new HashSet<>();
 static final int CHANNEL_START=0; final Button[] toolButtons=new Button[4];
 int dp(int n){return (int)(n*getResources().getDisplayMetrics().density+0.5f);}
 void style(Button b){
  b.setAllCaps(false);b.setTextColor(0xfff1f5ff);b.setTextSize(20);b.setGravity(Gravity.CENTER_VERTICAL|Gravity.LEFT);b.setPadding(dp(16),0,dp(12),0);
  b.setSingleLine(true);b.setEllipsize(android.text.TextUtils.TruncateAt.END);
  android.graphics.drawable.GradientDrawable normal=new android.graphics.drawable.GradientDrawable();normal.setColor(0xff19263b);normal.setCornerRadius(dp(8));
  android.graphics.drawable.GradientDrawable focused=new android.graphics.drawable.GradientDrawable();focused.setColor(0xff2169bc);focused.setCornerRadius(dp(8));focused.setStroke(dp(2),0xffa8d7ff);
  android.graphics.drawable.GradientDrawable selected=new android.graphics.drawable.GradientDrawable();selected.setColor(0xff16483f);selected.setCornerRadius(dp(8));selected.setStroke(dp(2),0xff55c7a7);
  android.graphics.drawable.StateListDrawable bg=new android.graphics.drawable.StateListDrawable();bg.addState(new int[]{android.R.attr.state_focused},focused);bg.addState(new int[]{android.R.attr.state_selected},selected);bg.addState(new int[]{},normal);b.setBackground(bg);
  LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,dp(56));params.setMargins(dp(12),dp(4),dp(12),dp(4));b.setLayoutParams(params);
  b.setOnFocusChangeListener((v,focusedNow)->{if(focusedNow)armMenuTimeout();});
 }
 void armMenuTimeout(){handler.removeCallbacks(hide);if(hasStarted&&scroll.getVisibility()==View.VISIBLE)handler.postDelayed(hide,10000);}
 void refreshChannelButtons(){
  for(int i=0;i<names.size();i++){Button button=(Button)menu.getChildAt(CHANNEL_START+i);if(button==null)continue;boolean selected=hasStarted&&i==current;button.setSelected(selected);button.setText(String.format(java.util.Locale.US,"%02d  %s%s",i+1,selected?"▶  ":"",names.get(i)));}
 }
 void showLanImport(){
 if(lanServer==null){try{lanServer=new LanImportServer(data->runOnUiThread(()->importLanPlaylist(data)));lanServer.start();}catch(Exception e){lanServer=null;new android.app.AlertDialog.Builder(this).setTitle("启动失败").setMessage(e.toString()).setPositiveButton("确定",null).show();return;}}
 String message="手机与电视连接同一 Wi-Fi，浏览器打开：\\n"+lanServer.address(this)+"\\n\\n六位配对码："+lanServer.pin()+"\\n\\n支持上传 M3U、TXT，或粘贴内容；导入时保留原有频道。";
 new android.app.AlertDialog.Builder(this).setTitle("牛BTV 手机导入").setMessage(message).setPositiveButton("关闭",null).show();
 }
 void importLanPlaylist(String data){
 int before=names.size();
 // Accept standard M3U as well as name,url TXT lines.
 StringBuilder m3u=new StringBuilder();
 for(Playlist.Entry entry:Playlist.parse(data)){m3u.append("#EXTINF:-1,").append(entry.name).append((char)10).append(entry.url).append((char)10);}
 String parsed=m3u.toString();if(parsed.isEmpty()){Toast.makeText(this,"未找到有效直播源",Toast.LENGTH_LONG).show();return;}
 // Persist all imported sources separately, so built-in channels remain intact.
 String old=getPreferences(0).getString("lan_playlist","");
 getPreferences(0).edit().putString("lan_playlist",old+"\n"+parsed).apply();
 parse(parsed);
 Toast.makeText(this,"已导入线路，新增 "+(names.size()-before)+" 个频道，同名线路自动备用",Toast.LENGTH_LONG).show();
 }
 String appVersion(){try{return getPackageManager().getPackageInfo(getPackageName(),0).versionName;}catch(Exception e){return "未知";}}
 void showDiagnostics(){String url="";if(current>=0&&current<urls.size()){url=sourceAttempt==0?urls.get(current):sourceAttempt-1<backupUrls.get(current).size()?backupUrls.get(current).get(sourceAttempt-1):"";}String target=url;int activeIndex=current>=0&&current<urls.size()?SourceSelection.indexOf(urls.get(current),backupUrls.get(current),activeSourceUrl):-1;if(activeIndex>=0)url=activeSourceUrl;String host=url.isEmpty()?"未知":String.valueOf(Uri.parse(url).getHost());String channel=current>=0&&current<names.size()?names.get(current):"未选择";com.google.android.exoplayer2.Format video=player.getVideoFormat();String format=video==null?"尚未识别":video.sampleMimeType+" / "+video.codecs+" / "+video.width+"×"+video.height;String info="版本："+appVersion()+"\n频道："+channel+"\n线路："+(activeIndex>=0?activeIndex+1:sourceAttempt+1)+"\n入口路径："+Uri.parse(url).getPath()+"\n上次恢复操作："+lastRecoveryAction+(target.equals(url)?"":"\n等待目标：源"+(sourceAttempt+1))+"\n服务器："+host+"\n上次异常："+(lastFailure.isEmpty()?"暂无":lastFailure)+"\n状态："+(player.getPlaybackState()==Player.STATE_READY?"播放中":waitingRecovery?"等待自动重连":player.getPlaybackState()==Player.STATE_BUFFERING?"缓冲中":discovering?"后台更新候选":"未播放/失败")+"\n视频格式："+format+"\n请记录频道、线路及最后错误";new android.app.AlertDialog.Builder(this).setTitle("牛BTV 播放诊断").setMessage(info).setNegativeButton("选择线路",(dialog,which)->showSourceOptions()).setNeutralButton("画面显示",(dialog,which)->showPictureOptions()).setPositiveButton("关闭",null).show();}
 String currentSourceUrl(){return sourceAttempt==0?urls.get(current):backupUrls.get(current).get(sourceAttempt-1);}
 long renderedFrames(){com.google.android.exoplayer2.decoder.DecoderCounters counters=player.getVideoDecoderCounters();if(counters==null)return -1;counters.ensureUpdated();return counters.renderedOutputBufferCount;}
 boolean keepReadySource(){
  if(!sessionHealth.protectsReadyPlayback(player.getPlaybackState()==Player.STATE_READY))return false;
  int index=SourceSelection.indexOf(urls.get(current),backupUrls.get(current),activeSourceUrl);if(index>=0)sourceAttempt=index;
  if(recoveryCheck!=null)handler.removeCallbacks(recoveryCheck);if(errorCheck!=null)handler.removeCallbacks(errorCheck);
  recoveryCheck=null;errorCheck=null;waitingRecovery=false;android.util.Log.i("NiuBTV","Ignored automatic restart for READY source "+(sourceAttempt+1));return true;
 }
 String sourceKey(){return Playlist.key(names.get(current));}
 int preferredSource(){
  String manual=getPreferences(0).getString("manual_source_"+sourceKey(),""),locked=getPreferences(0).getString("successful_source_"+sourceKey(),"");
  SourceSelection.restore(urls.get(current),backupUrls.get(current),manual);
  SourceSelection.restore(urls.get(current),backupUrls.get(current),locked);
  return SourceSelection.preferred(names.get(current),urls.get(current),backupUrls.get(current),manual,locked);
 }
 void rememberSuccessfulSource(){
  sessionHealth.recovered();lastWorkingUrl=currentSourceUrl();
  if(!lastWorkingUrl.equals(getPreferences(0).getString("successful_source_"+sourceKey(),"")))getPreferences(0).edit().putString("successful_source_"+sourceKey(),lastWorkingUrl).apply();
 }
 void cancelLockCheck(){if(lockCheck!=null)handler.removeCallbacks(lockCheck);lockCheck=null;}
 void scheduleLockCheck(){
  cancelLockCheck();final int generation=playbackGeneration,channel=current,token=sourceGeneration;final String source=currentSourceUrl();final long position=player.getCurrentPosition(),frames=renderedFrames();
  lockCheck=()->{
   if(token!=sourceGeneration||generation!=playbackGeneration||channel!=current||!source.equals(currentSourceUrl()))return;
   if(!stopped&&!destroyed&&player.getPlaybackState()==Player.STATE_READY&&player.isPlaying()&&(SessionHealth.framesAdvanced(frames,renderedFrames())||SourceSelection.canLock(firstFrameRendered,true,true,player.getCurrentPosition()-position)))rememberSuccessfulSource();
  };
  handler.postDelayed(lockCheck,3000);
 }
 void showSourceOptions(){
  if(current<0||current>=urls.size())return;
  final int channel=current;final ArrayList<String> sources=new ArrayList<>();sources.add(urls.get(current));sources.addAll(backupUrls.get(current));
  String[] labels=new String[sources.size()];for(int i=0;i<labels.length;i++)labels[i]="源"+(i+1)+" · "+Uri.parse(sources.get(i)).getHost();
  new android.app.AlertDialog.Builder(this).setTitle(names.get(current)+" · 选择默认线路").setSingleChoiceItems(labels,sourceAttempt,(dialog,which)->{
   if(channel!=current){dialog.dismiss();return;}
   getPreferences(0).edit().putString("manual_source_"+sourceKey(),sources.get(which)).apply();
   cancelRecovery();sessionHealth.clear();playbackGeneration++;discovering=false;failedSources.clear();sourceAttempt=which;lastFailure="";lastWorkingUrl=getPreferences(0).getString("successful_source_"+sourceKey(),"");recoveryPolicy.reset();startCurrentSource();dialog.dismiss();
  }).setNeutralButton("恢复自动",(dialog,which)->{if(channel==current){getPreferences(0).edit().remove("manual_source_"+sourceKey()).apply();play(current);}}).setNegativeButton("取消",null).show();
 }
 void showSettings(){
  handler.removeCallbacks(hide);scroll.setVisibility(View.GONE);
  new android.app.AlertDialog.Builder(this).setTitle("牛BTV 设置").setItems(new String[]{"导入频道列表","添加直播地址","手机导入频道","诊断、线路与画面设置"},(dialog,which)->toolButtons[which].performClick()).setNegativeButton("关闭",null).show();
 }
 void showPictureOptions(){
  final int zoom=com.google.android.exoplayer2.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM,fit=com.google.android.exoplayer2.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT;
  new android.app.AlertDialog.Builder(this).setTitle("画面显示").setSingleChoiceItems(new String[]{"铺满屏幕（等比例，可能裁边）","完整显示（等比例，可能有黑边）"},view.getResizeMode()==zoom?0:1,(dialog,which)->{int mode=which==0?zoom:fit;view.setResizeMode(mode);getPreferences(0).edit().putInt("resize_mode",mode).apply();dialog.dismiss();}).setNegativeButton("取消",null).show();
 }
 void showMenu(){scroll.setVisibility(View.VISIBLE);banner.setVisibility(View.GONE);refreshChannelButtons();handler.removeCallbacks(hide);if(menu.getChildCount()>current+CHANNEL_START)menu.getChildAt(current+CHANNEL_START).requestFocus();else if(menu.getChildCount()>0)menu.getChildAt(0).requestFocus();armMenuTimeout();}
 Player.Listener createPlaybackListener(final int token){return new Player.Listener(){public void onRenderedFirstFrame(){if(token!=sourceGeneration||stopped||destroyed||waitingRecovery)return;sessionHealth.firstFrame();if(hasStarted){firstFrameRendered=true;scheduleLockCheck();}}public void onIsPlayingChanged(boolean isPlaying){if(token==sourceGeneration&&!stopped&&!destroyed&&!waitingRecovery&&isPlaying&&firstFrameRendered)sessionHealth.recovered();}public void onPlayWhenReadyChanged(boolean playWhenReady,int reason){if(token!=sourceGeneration||stopped||destroyed)return;if(!playWhenReady){cancelRecovery();bufferingSince=0;sessionHealth.resetFailures();if(stallCheck!=null)handler.removeCallbacks(stallCheck);if(progressCheck!=null)handler.removeCallbacks(progressCheck);}else if(player.getPlaybackState()==Player.STATE_READY)scheduleProgressCheck();else if(player.getPlaybackState()==Player.STATE_BUFFERING)scheduleStall();}public void onPositionDiscontinuity(Player.PositionInfo oldPosition,Player.PositionInfo newPosition,int reason){if(token!=sourceGeneration||stopped||destroyed)return;if(firstFrameRendered)scheduleLockCheck();if(player.getPlaybackState()==Player.STATE_READY)scheduleProgressCheck();}public void onPlaybackStateChanged(int state){if(token!=sourceGeneration||stopped||destroyed||waitingRecovery||state!=player.getPlaybackState())return;if(state==Player.STATE_READY){bufferingSince=0;if(stopped||destroyed||current>=names.size())return;if(readySince==0)readySince=android.os.SystemClock.elapsedRealtime();cancelRecovery();if(firstFrameRendered)scheduleLockCheck();scheduleProgressCheck();if(stallCheck!=null)handler.removeCallbacks(stallCheck);banner.setText(names.get(current)+" · 源"+(sourceAttempt+1)+" 播放中");handler.removeCallbacks(hide);if(scroll.getVisibility()==View.VISIBLE)armMenuTimeout();else handler.postDelayed(hide,2500);}else if(state==Player.STATE_BUFFERING){readySince=0;scheduleStall();}else if(state==Player.STATE_ENDED){tryNextSource("直播意外结束");}} public void onPlayerError(PlaybackException error){if(token==sourceGeneration&&!stopped&&!destroyed&&!waitingRecovery&&error==player.getPlayerError()){String detail=error.getErrorCodeName();for(Throwable cause=error.getCause();cause!=null;cause=cause.getCause())if(cause instanceof com.google.android.exoplayer2.upstream.HttpDataSource.InvalidResponseCodeException){detail+=" HTTP "+((com.google.android.exoplayer2.upstream.HttpDataSource.InvalidResponseCodeException)cause).responseCode;break;}schedulePlayerError(detail,error,token);}}};}
 void schedulePlayerError(final String reason,final PlaybackException error,final int token){
  if(errorCheck!=null||keepReadySource())return;
  errorCheck=()->{errorCheck=null;if(token==sourceGeneration&&!stopped&&!destroyed&&!waitingRecovery&&error==player.getPlayerError()&&!keepReadySource())tryNextSource(reason);};
  handler.postDelayed(errorCheck,sessionHealth.established()?10000:500);
 }
 public void onCreate(Bundle b){super.onCreate(b);getWindow().addFlags(128);getWindow().getDecorView().setSystemUiVisibility(5894); android.widget.FrameLayout root=new android.widget.FrameLayout(this);root.setBackgroundColor(0xff000000);root.setFocusable(true);root.setFocusableInTouchMode(true);menu=new LinearLayout(this);menu.setOrientation(1);menu.setPadding(0,dp(8),0,dp(12));scroll=new ScrollView(this);scroll.setBackgroundColor(0xee101b29);scroll.addView(menu);view=new PlayerView(this);int resize=getPreferences(0).getInt("resize_mode",com.google.android.exoplayer2.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT);view.setResizeMode(resize);view.setUseController(false);view.setFocusable(false);view.setFocusableInTouchMode(false);player=new ExoPlayer.Builder(this).setRenderersFactory(new com.google.android.exoplayer2.DefaultRenderersFactory(this).setEnableDecoderFallback(true)).setMediaSourceFactory(new com.google.android.exoplayer2.source.DefaultMediaSourceFactory(new com.google.android.exoplayer2.upstream.DefaultDataSource.Factory(this,new com.google.android.exoplayer2.upstream.DefaultHttpDataSource.Factory().setConnectTimeoutMs(5000).setReadTimeoutMs(6000).setDefaultRequestProperties(java.util.Collections.singletonMap("Cache-Control","no-cache"))))).build();view.setPlayer(player);root.addView(view,new FrameLayout.LayoutParams(-1,-1));FrameLayout.LayoutParams menuParams=new FrameLayout.LayoutParams(dp(360),-1,Gravity.RIGHT);menuParams.setMargins(0,dp(24),dp(24),dp(24));root.addView(scroll,menuParams);banner=new TextView(this);banner.setTextColor(-1);banner.setTextSize(24);banner.setPadding(dp(18),dp(10),dp(18),dp(10));banner.setBackgroundColor(0xdd101b29);FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.LEFT);bp.setMargins(dp(32),dp(32),dp(24),0);root.addView(banner,bp);view.setOnClickListener(v->showMenu());setContentView(root);Button add=new Button(this);add.setText("导入频道列表");style(add);toolButtons[0]=add;add.setOnClickListener(v->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,1);});Button manual=new Button(this);manual.setText("添加直播地址");style(manual);toolButtons[1]=manual;manual.setOnClickListener(v->{EditText e=new EditText(this);e.setHint("https://.../live.m3u8");new android.app.AlertDialog.Builder(this).setTitle("直播地址").setView(e).setPositiveButton("播放",(d,w)->{String u=e.getText().toString().trim();if(!u.isEmpty()){addChannel("自定义频道",u);play(urls.size()-1);}}).setNegativeButton("取消",null).show();});Button lan=new Button(this);lan.setText("手机导入频道");style(lan);toolButtons[2]=lan;lan.setOnClickListener(v->showLanImport());Button diag=new Button(this);diag.setText("诊断与画面设置");style(diag);toolButtons[3]=diag;diag.setOnClickListener(v->showDiagnostics());String saved=getPreferences(0).getString("playlist","");if(saved.isEmpty()){addChannel("CCTV-1 综合","http://117.148.179.155/PLTV/88888888/224/3221231468/index.m3u8");addChannel("CCTV-2 财经","http://117.148.179.147/PLTV/88888888/224/3221231678/index.m3u8");addChannel("CCTV-4 中文国际","http://117.148.179.182/PLTV/88888888/224/3221231726/index.m3u8");addChannel("CCTV-5 体育","http://39.136.18.76/cdnrrs.gz.chinamobile.com/PLTV/88888888/224/3221226024/1/index.m3u8?fmt=ts2hls");addChannel("CCTV-3 综艺","http://39.134.115.163:8080/PLTV/88888910/224/3221225647/index.m3u8");addChannel("CCTV-5+ 体育赛事","http://39.134.115.163:8080/PLTV/88888910/224/3221225649/index.m3u8");addChannel("CCTV-6 电影","http://39.134.115.163:8080/PLTV/88888910/224/3221225650/index.m3u8");addChannel("CCTV-7 国防军事","http://39.134.115.163:8080/PLTV/88888910/224/3221225624/index.m3u8");addChannel("CCTV-8 电视剧","http://39.134.115.163:8080/PLTV/88888910/224/3221225635/index.m3u8");addChannel("CCTV-9 纪录","http://39.134.115.163:8080/PLTV/88888910/224/3221225626/index.m3u8");addChannel("CCTV-10 科教","http://39.134.115.163:8080/PLTV/88888910/224/3221225627/index.m3u8");addChannel("CCTV-11 戏曲","http://39.134.115.163:8080/PLTV/88888910/224/3221225628/index.m3u8");addChannel("CCTV-12 社会与法","http://39.134.115.163:8080/PLTV/88888910/224/3221225629/index.m3u8");addChannel("CCTV-13 新闻","http://39.134.115.163:8080/PLTV/88888910/224/3221225638/index.m3u8");addChannel("CCTV-14 少儿","http://39.134.115.163:8080/PLTV/88888910/224/3221225639/index.m3u8");addChannel("CCTV-15 音乐","http://39.134.115.163:8080/PLTV/88888910/224/3221225641/index.m3u8");addChannel("CCTV-16 奥林匹克","http://ottrrs.hl.chinamobile.com/TVOD/88888888/224/3221226100/index.m3u8");addChannel("CCTV-17 农业农村","http://39.134.115.163:8080/PLTV/88888910/224/3221225908/index.m3u8");addChannel("湖南卫视","http://120.196.232.43:8088/rrs03.hw.gmcc.net/PLTV/651/224/3221226698/1.m3u8");addChannel("江西卫视","https://live.yormb.cn/?id=jxws");addChannel("浙江卫视","https://live.yormb.cn/?id=zjws");addChannel("江苏卫视","https://live.yormb.cn/?id=jsws");addChannel("东方卫视","https://live.yormb.cn/?id=dfws");addChannel("广东卫视","https://live.yormb.cn/?id=gdws");addChannel("北京卫视","https://live.yormb.cn/?id=bjws");addChannel("山东卫视","https://live.yormb.cn/?id=sdws");addChannel("安徽卫视","https://live.yormb.cn/?id=ahws");addChannel("四川卫视","https://live.yormb.cn/?id=scws");addChannel("湖北卫视","https://live.yormb.cn/?id=hubeiws");addChannel("河南卫视","https://live.yormb.cn/?id=henanws");addChannel("CGTN","https://english-livebkali.cgtn.com/live/encgtn.m3u8");addChannel("NHK World","https://masterpl.hls.nhkworld.jp/hls/w/live/smarttv.m3u8");addChannel("France 24","https://live.france24.com/hls/live/2037218-b/F24_EN_HI_HLS/master_5000.m3u8");addChannel("TRT World","https://tv-trtworld.medya.trt.com.tr/master.m3u8");addChannel("TV BRICS 中文","https://chibrics.mediacdn.ru/cdn/brics/chinese/tracks-v1a1/mono.m3u8");}else{parse(saved);}loadRecommendedSources();addDefaultBackups();if(saved.isEmpty())prioritizeVerifiedCctvSources();parse(getPreferences(0).getString("lan_playlist",""));if(names.size()>0)menu.getChildAt(CHANNEL_START).requestFocus();scroll.setVisibility(View.VISIBLE);banner.setText("请选择频道开始播放");banner.setVisibility(View.VISIBLE);
 networkReceiver=new android.content.BroadcastReceiver(){public void onReceive(android.content.Context context,Intent intent){
  android.net.ConnectivityManager manager=(android.net.ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);
  android.net.NetworkInfo network=manager.getActiveNetworkInfo();
  boolean connected=network!=null&&network.isConnected();boolean regained=networkStateKnown&&!lastNetworkConnected&&connected;networkStateKnown=true;lastNetworkConnected=connected;
  if(regained&&!stopped&&!destroyed&&waitingRecovery&&hasStarted&&!sessionHealth.established()){cancelRecovery();startCurrentSource();}
 }};
 registerReceiver(networkReceiver,new android.content.IntentFilter(android.net.ConnectivityManager.CONNECTIVITY_ACTION));
 if(!urls.isEmpty()){int initial=0;for(int i=0;i<names.size();i++)if(Playlist.key(names.get(i)).equals("CCTV1")){initial=i;break;}play(initial);}
}
 void addChannel(String n,String u){names.add(n);urls.add(u);backupUrls.add(new ArrayList<String>());int index=urls.size()-1;Button b=new Button(this);b.setText(String.format(java.util.Locale.US,"%02d  %s",index+1,n));style(b);menu.addView(b);b.setOnClickListener(v->play(index));b.setOnLongClickListener(v->{showSettings();return true;});}
 void loadRecommendedSources(){
  for(String asset:new String[]{"recommended.m3u","cctv-extra.m3u"})try(BufferedReader reader=new BufferedReader(new InputStreamReader(getAssets().open(asset),"UTF-8"))){
   StringBuilder data=new StringBuilder();String line;
   while((line=reader.readLine())!=null)data.append(line).append((char)10);
   parse(data.toString());
  }catch(IOException e){android.util.Log.w("NiuBTV","Recommended playlist unavailable",e);}
 }
 void prioritizeVerifiedCctvSources(){
  try(BufferedReader reader=new BufferedReader(new InputStreamReader(getAssets().open("cctv-priority.m3u"),"UTF-8"))){
   StringBuilder data=new StringBuilder();String line;
   while((line=reader.readLine())!=null)data.append(line).append((char)10);
   for(Playlist.Entry entry:Playlist.parse(data.toString())){
    if(Playlist.key(entry.name).equals("CCTV1"))continue;
    for(int i=0;i<names.size();i++){
     if(!Playlist.sameChannel(names.get(i),entry.name)||urls.get(i).equals(entry.url))continue;
     ArrayList<String> backups=backupUrls.get(i);
     if(!backups.remove(entry.url))continue; // Promote an existing source only.
     String old=urls.set(i,entry.url);
     if(!backups.contains(old))backups.add(0,old);
     break;
    }
   }
  }catch(IOException e){android.util.Log.w("NiuBTV","CCTV priority playlist unavailable",e);}
 }
 void parse(String data){for(Playlist.Entry entry:Playlist.parse(data)){int existing=-1;for(int i=0;i<names.size();i++){if(!entry.name.equals("频道")&&Playlist.sameChannel(names.get(i),entry.name)){existing=i;break;}}if(existing<0)addChannel(entry.name,entry.url);else if(!urls.get(existing).equals(entry.url)&&!backupUrls.get(existing).contains(entry.url))backupUrls.get(existing).add(entry.url);}}

 void addBackup(String channel,String url){for(int i=0;i<names.size();i++){if(Playlist.sameChannel(names.get(i),channel)&&!urls.get(i).equals(url)&&!backupUrls.get(i).contains(url)){backupUrls.get(i).add(url);return;}}}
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
 void scheduleStall(){
  if(stallCheck!=null)handler.removeCallbacks(stallCheck);
  final int channel=current,attempt=sourceAttempt,generation=playbackGeneration,token=sourceGeneration;
  long now=android.os.SystemClock.elapsedRealtime();if(bufferingSince==0)bufferingSince=now;
  long timeout=sessionHealth.established()?45000:12000;
  stallCheck=()->{if(token==sourceGeneration&&!stopped&&!waitingRecovery&&current==channel&&sourceAttempt==attempt&&generation==playbackGeneration&&player.getPlayWhenReady()&&player.getPlaybackSuppressionReason()==Player.PLAYBACK_SUPPRESSION_REASON_NONE&&player.getPlaybackState()==Player.STATE_BUFFERING)tryNextSource("持续缓冲超时");};
  handler.postDelayed(stallCheck,Math.max(1,timeout-(now-bufferingSince)));
 }
 void scheduleProgressCheck(){
  if(progressCheck!=null)handler.removeCallbacks(progressCheck);
  final int channel=current,attempt=sourceAttempt,generation=playbackGeneration,token=sourceGeneration;final long initial=player.getCurrentPosition(),frames=renderedFrames();
  progressCheck=()->{
   if(token!=sourceGeneration||stopped||waitingRecovery||channel!=current||attempt!=sourceAttempt||generation!=playbackGeneration)return;
   if(player.getPlaybackState()==Player.STATE_READY){
    long advanced=player.getCurrentPosition()-initial;
    boolean framesMoving=SessionHealth.framesAdvanced(frames,renderedFrames());
    if(framesMoving&&!firstFrameRendered){firstFrameRendered=true;sessionHealth.firstFrame();}
    sessionHealth.observeProgress(advanced,player.isPlaying()&&firstFrameRendered,framesMoving);
    if(!sessionHealth.established()&&!firstFrameRendered&&player.isPlaying()&&player.getVideoFormat()!=null&&readySince>0&&android.os.SystemClock.elapsedRealtime()-readySince>=30000){tryNextSource("持续未渲染视频画面");return;}
    if(player.isPlaying()&&(framesMoving||SourceSelection.canLock(firstFrameRendered,!stopped&&!destroyed,true,advanced)))rememberSuccessfulSource();
    if(advanced>=1500&&advanced<=60000&&readySince>0&&android.os.SystemClock.elapsedRealtime()-readySince>=60000){recoveryPolicy.reset();}
   }else if(player.getPlaybackState()==Player.STATE_BUFFERING){scheduleStall();return;}
   scheduleProgressCheck();
  };
  handler.postDelayed(progressCheck,10000);
 }
 void cancelRecovery(){cancelLockCheck();if(errorCheck!=null)handler.removeCallbacks(errorCheck);errorCheck=null;if(recoveryCheck!=null)handler.removeCallbacks(recoveryCheck);recoveryCheck=null;waitingRecovery=false;}
 void scheduleRecovery(String reason){scheduleRecovery(reason,-1);}
 void scheduleRecovery(String reason,long quickDelay){
  if(keepReadySource())return;
  cancelRecovery();waitingRecovery=true;
  if(stallCheck!=null)handler.removeCallbacks(stallCheck);
  if(progressCheck!=null)handler.removeCallbacks(progressCheck);
  handler.removeCallbacks(hide);player.stop();
  final int generation=playbackGeneration,channel=current,attempt=sourceAttempt,token=sourceGeneration;
  long delay=quickDelay>=0?quickDelay:recoveryPolicy.nextDelayMs();
  boolean same=currentSourceUrl().equals(activeSourceUrl);lastRecoveryAction=same?"原址重试":"切换线路";banner.setText(names.get(current)+" · 源"+(sourceAttempt+1)+" · "+lastRecoveryAction+"，"+(delay/1000)+"秒后尝试");banner.setVisibility(View.VISIBLE);
  recoveryCheck=()->{if(token!=sourceGeneration||destroyed||stopped||!waitingRecovery||generation!=playbackGeneration||channel!=current||attempt!=sourceAttempt)return;startCurrentSource();};
  handler.postDelayed(recoveryCheck,delay);
 }
 void tryNextSource(String reason){
  if(stopped||destroyed||waitingRecovery||!hasStarted||current<0||current>=names.size())return;
  if(keepReadySource())return;
  int active=SourceSelection.indexOf(urls.get(current),backupUrls.get(current),activeSourceUrl);if(active>=0)sourceAttempt=active;
  lastFailure=reason;readySince=0;
  android.util.Log.w("NiuBTV","Channel="+names.get(current)+" source="+sourceAttempt+" failed: "+reason);
  ArrayList<String> backups=backupUrls.get(current);
  String failed=currentSourceUrl();
  if(sessionHealth.retrySameSource(android.os.SystemClock.elapsedRealtime())){scheduleRecovery(reason,sessionHealth.retryDelayMs());return;}
  failedSources.add(failed);
  int next=SourceSelection.next(urls.get(current),backups,failedSources);
  if(next>=0){sourceAttempt=next;scheduleRecovery("切换备用线路",500);return;}
  discoverSources(current,playbackGeneration,reason);
  failedSources.clear();sourceAttempt=preferredSource();
  scheduleRecovery("所有线路暂时失败");
 }

 // Parse public M3U playlists off the UI thread; obsolete requests cannot change playback.
 void discoverSources(final int channel,final int generation,final String reason){
  // A channel change invalidates older results; each request has a generation token.
  String locked=getPreferences(0).getString("successful_source_"+Playlist.key(names.get(channel)),"");
  if(!SourceSelection.canDiscover(urls.get(channel),backupUrls.get(channel),locked,failedSources,player.getPlaybackState()==Player.STATE_READY&&player.isPlaying()&&!failedSources.contains(currentSourceUrl())))return;
  String discoveryKey=Playlist.key(names.get(channel)); Long lastDiscovery=lastDiscoveries.get(discoveryKey);
  if(lastDiscovery!=null&&android.os.SystemClock.elapsedRealtime()-lastDiscovery<60000){banner.setText(names.get(channel)+" 全部线路失败："+reason+"（60秒后可重新搜索）");return;}
  discovering=true;lastDiscoveries.put(discoveryKey,android.os.SystemClock.elapsedRealtime());
  final String wanted=names.get(channel);
  new Thread(()->{
   final ArrayList<String> found=new ArrayList<String>();final ArrayList<String> errors=new ArrayList<String>();
   String[] catalogs={"https://iptv-org.github.io/iptv/countries/cn.m3u","https://raw.githubusercontent.com/iptv-org/iptv/master/streams/cn.m3u"};

   for(String catalog:catalogs){
    if(found.size()>=8)break;
    java.net.HttpURLConnection conn=null;
    try{
     conn=(java.net.HttpURLConnection)new java.net.URL(catalog).openConnection();
     conn.setConnectTimeout(4500);conn.setReadTimeout(4500);conn.setInstanceFollowRedirects(true);
     if(conn.getResponseCode()!=200){errors.add("HTTP "+conn.getResponseCode());continue;}
     try(BufferedReader reader=new BufferedReader(new InputStreamReader(conn.getInputStream(),"UTF-8"))){
      String line;StringBuilder body=new StringBuilder();int count=0;
      while((line=reader.readLine())!=null&&count++<18000&&body.length()<2*1024*1024){body.append(line).append((char)10);}
      for(Playlist.Entry entry:Playlist.parse(body.toString())){
       if(Playlist.sameChannel(wanted,entry.name)&&!entry.url.contains("127.0.0.1")&&!entry.url.contains("localhost")&&!entry.url.contains("[::1]")&&!found.contains(entry.url)&&found.size()<8)found.add(entry.url);
      }
     }
    }catch(Exception ex){errors.add(ex.getClass().getSimpleName());android.util.Log.w("NiuBTV","Catalog unreachable: "+catalog,ex);}finally{if(conn!=null)conn.disconnect();}
   }
   handler.post(()->{
    if(destroyed||stopped||channel!=current||generation!=playbackGeneration)return;
    discovering=false;
    // Catalog results are cached as candidates only; they never interrupt an active attempt.
    int added=0;
    for(String candidate:found){
     if(!candidate.equals(urls.get(channel))&&!backupUrls.get(channel).contains(candidate)){
      backupUrls.get(channel).add(candidate);added++;
     }
    }
    if(added>0){android.util.Log.i("NiuBTV","Cached "+added+" catalog candidates for "+names.get(channel));}
    else{android.util.Log.i("NiuBTV","No new catalog candidates for "+names.get(channel));}
   });
  }).start();
 }
 void startCurrentSource(){if(stopped||destroyed||current<0||current>=urls.size())return;if(keepReadySource())return;cancelRecovery();sourceGeneration++;bufferingSince=0;readySince=0;firstFrameRendered=false;hasStarted=true;if(stallCheck!=null)handler.removeCallbacks(stallCheck);if(progressCheck!=null)handler.removeCallbacks(progressCheck);String url=sourceAttempt==0?urls.get(current):backupUrls.get(current).get(sourceAttempt-1);activeSourceUrl=url;sessionHealth.beginAttempt(url,url.equals(lastWorkingUrl));if(playbackListener!=null)player.removeListener(playbackListener);player.stop();player.clearMediaItems();playbackListener=createPlaybackListener(sourceGeneration);player.addListener(playbackListener);android.util.Log.i("NiuBTV","Try "+names.get(current)+" source "+sourceAttempt+" host="+Uri.parse(url).getHost());MediaItem.Builder item=new MediaItem.Builder().setUri(url);String path=Uri.parse(url).getPath();if("live.yormb.cn".equalsIgnoreCase(Uri.parse(url).getHost())||(path!=null&&path.toLowerCase(java.util.Locale.US).endsWith(".m3u8")))item.setMimeType(com.google.android.exoplayer2.util.MimeTypes.APPLICATION_M3U8);player.setMediaItem(item.build());player.prepare();player.play();scheduleStall();}
 void play(int i){if(i<0||i>=urls.size())return;cancelRecovery();sessionHealth.clear();recoveryPolicy.reset();lastWorkingUrl="";lastFailure="";discovering=false;failedSources.clear();current=i;playbackGeneration++;sourceAttempt=preferredSource();String locked=getPreferences(0).getString("successful_source_"+sourceKey(),"");if(currentSourceUrl().equals(locked))lastWorkingUrl=locked;banner.setText(String.format(java.util.Locale.US,"%02d  %s   ·   直播",i+1,names.get(i)));banner.setVisibility(View.VISIBLE);handler.removeCallbacks(hide);scroll.setVisibility(View.GONE);startCurrentSource();refreshChannelButtons();}

 protected void onActivityResult(int r,int c,Intent d){super.onActivityResult(r,c,d);if(r==1&&c==RESULT_OK&&d!=null){try(InputStream in=getContentResolver().openInputStream(d.getData());ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){out.write(buf,0,n);}String s=out.toString("UTF-8");if(Playlist.parse(s).isEmpty()){Toast.makeText(this,"未找到有效频道，已保留原有列表",Toast.LENGTH_LONG).show();return;}getPreferences(0).edit().putString("playlist",s).apply();while(menu.getChildCount()>CHANNEL_START)menu.removeViewAt(CHANNEL_START);names.clear();urls.clear();backupUrls.clear();playbackGeneration++;discovering=false;cancelRecovery();player.stop();parse(s);loadRecommendedSources();addDefaultBackups();parse(getPreferences(0).getString("lan_playlist",""));if(!urls.isEmpty())play(0);else Toast.makeText(this,"没有可用频道",0).show();}catch(Exception e){Toast.makeText(this,"导入失败",0).show();}}}
 public boolean dispatchKeyEvent(KeyEvent e){if(e.getAction()!=KeyEvent.ACTION_DOWN)return super.dispatchKeyEvent(e);int k=e.getKeyCode();if(k==KeyEvent.KEYCODE_MENU||(k==KeyEvent.KEYCODE_DPAD_CENTER&&e.isLongPress())){showSettings();return true;}if(scroll.getVisibility()==View.VISIBLE){armMenuTimeout();if((k==KeyEvent.KEYCODE_DPAD_RIGHT||k==KeyEvent.KEYCODE_DPAD_LEFT)&&hasStarted){hide.run();return true;}}if(k==KeyEvent.KEYCODE_BACK&&scroll.getVisibility()==View.VISIBLE){hide.run();return true;}if(k==KeyEvent.KEYCODE_DPAD_LEFT||k==KeyEvent.KEYCODE_DPAD_RIGHT||(scroll.getVisibility()!=View.VISIBLE&&(k==KeyEvent.KEYCODE_DPAD_CENTER||k==KeyEvent.KEYCODE_ENTER))){showMenu();return true;}if(scroll.getVisibility()!=View.VISIBLE&&!urls.isEmpty()&&(k==KeyEvent.KEYCODE_DPAD_UP||k==KeyEvent.KEYCODE_DPAD_DOWN||k==KeyEvent.KEYCODE_CHANNEL_UP||k==KeyEvent.KEYCODE_CHANNEL_DOWN)){boolean up=k==KeyEvent.KEYCODE_DPAD_UP||k==KeyEvent.KEYCODE_CHANNEL_UP;play((current+(up?1:urls.size()-1))%urls.size());return true;}return super.dispatchKeyEvent(e);}
 public boolean onKeyDown(int k,KeyEvent e){if(k==KeyEvent.KEYCODE_MENU){showSettings();return true;}if((scroll.getVisibility()!=View.VISIBLE&&(k==KeyEvent.KEYCODE_DPAD_CENTER||k==KeyEvent.KEYCODE_ENTER||k==KeyEvent.KEYCODE_DPAD_LEFT))){showMenu();return true;}if(k==KeyEvent.KEYCODE_BACK&&scroll.getVisibility()==View.VISIBLE){hide.run();return true;}if(scroll.getVisibility()!=View.VISIBLE&&!urls.isEmpty()&&(k==KeyEvent.KEYCODE_DPAD_UP||k==KeyEvent.KEYCODE_DPAD_DOWN)){play((current+(k==KeyEvent.KEYCODE_DPAD_UP?1:urls.size()-1))%urls.size());return true;}if(!urls.isEmpty()&&(k==KeyEvent.KEYCODE_CHANNEL_UP||k==KeyEvent.KEYCODE_CHANNEL_DOWN)){play((current+(k==KeyEvent.KEYCODE_CHANNEL_UP?1:urls.size()-1))%urls.size());return true;}return super.onKeyDown(k,e);}
 protected void onStart(){super.onStart();stopped=false;if(player!=null&&hasStarted&&player.getMediaItemCount()>0){if(player.getPlaybackState()==Player.STATE_IDLE||player.getPlaybackState()==Player.STATE_ENDED){startCurrentSource();return;}player.play();if(player.getPlaybackState()==Player.STATE_READY){readySince=android.os.SystemClock.elapsedRealtime();scheduleProgressCheck();}else if(player.getPlaybackState()==Player.STATE_BUFFERING)scheduleStall();}}
 protected void onStop(){super.onStop();stopped=true;bufferingSince=0;sessionHealth.resetFailures();playbackGeneration++;discovering=false;cancelRecovery();readySince=0;handler.removeCallbacks(hide);if(stallCheck!=null)handler.removeCallbacks(stallCheck);if(progressCheck!=null)handler.removeCallbacks(progressCheck);if(player!=null)player.pause();}protected void onDestroy(){destroyed=true;cancelRecovery();if(networkReceiver!=null)unregisterReceiver(networkReceiver);playbackGeneration++;if(lanServer!=null)lanServer.stop();handler.removeCallbacks(hide);if(stallCheck!=null)handler.removeCallbacks(stallCheck);if(progressCheck!=null)handler.removeCallbacks(progressCheck);if(player!=null)player.release();super.onDestroy();}
}
