package com.skylivetv.app;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.graphics.Bitmap;
import android.os.*;
import android.view.*;
import android.widget.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.shadows.ShadowSystemClock;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import org.robolectric.util.ReflectionHelpers;
import java.io.ByteArrayOutputStream;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={28,34},qualifiers="w960dp-h540dp-land-television-xhdpi")
@LooperMode(LooperMode.Mode.PAUSED)
public class FeatureNavigationTest {
 ActivityController<HomeActivity> homeController;ActivityController<VodActivity> vodController;
 static final class QueuedExecutor extends AbstractExecutorService {
  final ArrayList<Runnable> tasks=new ArrayList<>();boolean stopped;
  public void execute(Runnable r){tasks.add(r);}public void shutdown(){stopped=true;}public List<Runnable> shutdownNow(){stopped=true;tasks.clear();return Collections.emptyList();}public boolean isShutdown(){return stopped;}public boolean isTerminated(){return stopped;}public boolean awaitTermination(long n,TimeUnit unit){return stopped;}
 }
 void layout(Activity activity){View root=activity.getWindow().getDecorView();root.measure(View.MeasureSpec.makeMeasureSpec(1920,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY));root.layout(0,0,1920,1080);}
 Button button(View view,String prefix){if(view instanceof Button&&((Button)view).getText().toString().replace("● ","").startsWith(prefix))return (Button)view;if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++){Button found=button(((ViewGroup)view).getChildAt(i),prefix);if(found!=null)return found;}return null;}
 HomeActivity home(){homeController=Robolectric.buildActivity(HomeActivity.class).setup().visible().windowFocusChanged(true);HomeActivity home=homeController.get();layout(home);return home;}
 VodActivity vod(Intent intent){
  vodController=Robolectric.buildActivity(VodActivity.class,intent);VodActivity vod=vodController.get();vod.jobs.shutdownNow();vod.images.shutdownNow();
  ReflectionHelpers.setField(vod,"jobs",new QueuedExecutor());
  ThreadPoolExecutor noImages=new ThreadPoolExecutor(1,1,0,TimeUnit.MILLISECONDS,new LinkedBlockingQueue<>()){@Override public void execute(Runnable command){}};
  ReflectionHelpers.setField(vod,"images",noImages);
  vodController.setup().visible().windowFocusChanged(true);layout(vod);return vod;
 }
 @After public void cleanup(){if(vodController!=null)vodController.pause().stop().destroy();if(homeController!=null)homeController.pause().stop().destroy();shadowOf(Looper.getMainLooper()).idle();}
 @Test public void freshInstallStartsWithQiyou(){VodActivity vod=vod(new Intent());assertTrue(vod.siteSource);assertNull(button(vod.getWindow().getDecorView(),"片库："));assertNull(button(vod.getWindow().getDecorView(),"更多片库"));}
 @Test public void nativeMediaConnectionUsesScopedTlsFactory()throws Exception{com.google.android.exoplayer2.upstream.VodHttpDataSource source=new com.google.android.exoplayer2.upstream.VodHttpDataSource(VodCatalog.UA,8000,15000);java.lang.reflect.Method open=source.getClass().getDeclaredMethod("openConnection",java.net.URL.class);open.setAccessible(true);javax.net.ssl.HttpsURLConnection connection=(javax.net.ssl.HttpsURLConnection)open.invoke(source,new java.net.URL("https://localhost/"));assertSame(VodTls.factory(),connection.getSSLSocketFactory());connection.disconnect();}
 @Test public void upgradeOverridesOldDefaultOnceAndPreservesViewingData(){
  android.content.SharedPreferences prefs=RuntimeEnvironment.getApplication().getSharedPreferences("VodActivity",0);prefs.edit().putBoolean("site_catalog",false).putString("watch_history","[]").putString("episode_210","210-1-172").putLong("resume_sample",123456).commit();VodActivity vod=vod(new Intent());assertTrue(vod.siteSource);assertEquals("[]",prefs.getString("watch_history","missing"));assertEquals("210-1-172",prefs.getString("episode_210",""));assertEquals(123456,prefs.getLong("resume_sample",0));
 }
 @Test public void removedSourceChoiceCannotOverrideQiyouOnlyStartup(){
  android.content.SharedPreferences prefs=RuntimeEnvironment.getApplication().getSharedPreferences("VodActivity",0);prefs.edit().putBoolean("qiyou_default_migrated",true).putBoolean("site_catalog",false).commit();VodActivity vod=vod(new Intent());assertTrue(vod.siteSource);assertNull(button(vod.getWindow().getDecorView(),"片库：央视"));assertTrue(vod.initialSite());
 }

 @Test public void homeConfirmOpensVodExactlyOnceAndTheActivityStaysVisible(){
  HomeActivity home=home();Button open=button(home.getWindow().getDecorView(),"影视资源");assertNotNull(open);open.requestFocus();long down=SystemClock.uptimeMillis();
  home.dispatchKeyEvent(new KeyEvent(down,down,KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_CENTER,0));home.dispatchKeyEvent(new KeyEvent(down,down+20,KeyEvent.ACTION_UP,KeyEvent.KEYCODE_DPAD_CENTER,0));shadowOf(Looper.getMainLooper()).idle();
  Intent intent=shadowOf(home).getNextStartedActivity();assertNotNull(intent);assertEquals(VodActivity.class.getName(),intent.getComponent().getClassName());
  open.performClick();assertNull(shadowOf(home).getNextStartedActivity());VodActivity vod=vod(intent);assertEquals(VodActivity.BROWSE,vod.screen);assertFalse(vod.isFinishing());assertNotNull(vod.grid);
  shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2));assertFalse(vod.isFinishing());assertNotEquals(button(vod.getWindow().getDecorView(),"‹ 返回"),vod.getCurrentFocus());
 }
 @Test public void lateConfirmCannotPressBackAndFreshConfirmCanOpenARealTitle()throws Exception{
  ShadowSystemClock.advanceBy(Duration.ofSeconds(2));long held=SystemClock.uptimeMillis()-100;
  VodActivity vod=vod(new Intent().putExtra(RemoteEntryGuard.EXTRA_DOWN_TIME,held));
  vod.dispatchKeyEvent(new KeyEvent(held,SystemClock.uptimeMillis(),KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_CENTER,2));vod.dispatchKeyEvent(new KeyEvent(held,SystemClock.uptimeMillis(),KeyEvent.ACTION_UP,KeyEvent.KEYCODE_DPAD_CENTER,0));assertFalse(vod.isFinishing());
  shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2));SiteCatalog.Page data=vod.savedSite(SiteCatalogTest.MOVIES);vod.render(data.page,"本机测试片目","test");layout(vod);vod.grid.requestFocus();
  assertTrue(vod.items.size()>0);long fresh=SystemClock.uptimeMillis();vod.dispatchKeyEvent(new KeyEvent(fresh,fresh,KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_CENTER,0));vod.dispatchKeyEvent(new KeyEvent(fresh,fresh+20,KeyEvent.ACTION_UP,KeyEvent.KEYCODE_DPAD_CENTER,0));shadowOf(Looper.getMainLooper()).idle();
  assertFalse(vod.isFinishing());assertEquals(VodActivity.DETAIL,vod.screen);
  vod.onBackPressed();assertEquals(VodActivity.BROWSE,vod.screen);assertFalse(vod.isFinishing());vod.onBackPressed();assertTrue(vod.isFinishing());
 }
 @Test public void emptySearchAndInitializationDoNotFinishVodAndLiveTargetRemainsOriginal()throws Exception{
  HomeActivity home=home();button(home.getWindow().getDecorView(),"电视直播").performClick();assertEquals(MainActivity.class.getName(),shadowOf(home).getNextStartedActivity().getComponent().getClassName());
  VodActivity vod=vod(new Intent());vod.render(new VodCatalog.Page(),"没有匹配结果","empty");shadowOf(Looper.getMainLooper()).idle();assertFalse(vod.isFinishing());assertEquals(VodActivity.BROWSE,vod.screen);
  int mode=home.getPackageManager().getActivityInfo(home.getComponentName(),0).launchMode;assertNotEquals(ActivityInfo.LAUNCH_SINGLE_TASK,mode);
 }
 @Test public void oversizedPostersAreDecodedToTvThumbnailBounds(){
  Bitmap original=Bitmap.createBitmap(4096,2048,Bitmap.Config.RGB_565);ByteArrayOutputStream out=new ByteArrayOutputStream();assertTrue(original.compress(Bitmap.CompressFormat.PNG,100,out));original.recycle();Bitmap thumb=PosterDecoder.decode(out.toByteArray());assertNotNull(thumb);assertTrue(thumb.getWidth()<=640);assertTrue(thumb.getHeight()<=360);thumb.recycle();
 }
 @Test public void tvCategoriesSearchAndHistoryStayInsideVod()throws Exception{
  VodActivity vod=vod(new Intent());View root=vod.getWindow().getDecorView();assertNotNull(button(root,"电视剧"));assertNotNull(button(root,"电影"));assertNotNull(button(root,"动漫"));assertNotNull(button(root,"搜索"));
  button(root,"电影").performClick();assertEquals(5,vod.category);assertFalse(vod.isFinishing());button(vod.getWindow().getDecorView(),"动漫").performClick();assertEquals(6,vod.category);
  vod.search.setText("海底");vod.runSearch();assertEquals(7,vod.category);assertEquals("海底",vod.words);assertFalse(vod.isFinishing());
  ArrayList<VodCatalog.Item> animation=vod.siteTitles();assertTrue(VodCatalog.filter(animation,"仙逆").size()>0);
  vod.selected=animation.get(0);vod.rememberTitle();vod.rememberTitle();assertEquals(1,vod.history().size());assertEquals(vod.selected.id,vod.history().get(0).id);
  vod.selectCategory(8);assertEquals(VodActivity.BROWSE,vod.screen);assertFalse(vod.isFinishing());
 }
 @Test @Config(sdk=34) @GraphicsMode(GraphicsMode.Mode.NATIVE)
 public void populatedTvLayoutHasVisiblePosterAreaAndCanBeRendered()throws Exception{
  VodActivity vod=vod(new Intent());SiteCatalog.Page data=vod.savedSite(SiteCatalogTest.MOVIES);assertNotNull(data);vod.render(data.page,"奇优影院 · 电影 · 真实目录快照","screenshot");layout(vod);
  assertTrue("Poster grid must remain usable at 960x540dp",vod.grid.getHeight()>=vod.dp(180));assertTrue(vod.grid.getChildCount()>0);
  Bitmap screenshot=Bitmap.createBitmap(1920,1080,Bitmap.Config.ARGB_8888);vod.getWindow().getDecorView().draw(new android.graphics.Canvas(screenshot));java.io.File output=new java.io.File("build/reports/tests/vod-television.png");output.getParentFile().mkdirs();try(java.io.FileOutputStream out=new java.io.FileOutputStream(output)){assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG,100,out));}screenshot.recycle();
 }
 @Test public void onlySiteCatalogSearchesUnvisitedTitlesAndOpensNativePlayer()throws Exception{
  VodActivity vod=vod(new Intent());assertTrue(vod.siteSource);assertNull(button(vod.getWindow().getDecorView(),"原站搜索"));assertNull(button(vod.getWindow().getDecorView(),"更多片库"));assertNull(button(vod.getWindow().getDecorView(),"片库："));
  vod.getPreferences(0).edit().putLong("site_search_attempt",System.currentTimeMillis()).commit();
  for(String title:new String[]{"仙逆","第三人称"}){vod.search.setText(title);vod.runSearch();assertEquals(7,vod.category);assertEquals(title,vod.words);vod.loadSitePage(vod.generation,7,0,title,"search-test");shadowOf(Looper.getMainLooper()).idle();assertTrue(vod.items.size()>0);assertTrue(vod.items.get(0).title.contains(title));}
  vod.loadDetails(SiteCatalogTest.album(),false);vod.episodes=SiteCatalog.parseEpisodes(SiteCatalogTest.EPISODES,vod.selected);vod.showDetails("原生选集测试");vod.episodeIndex=1;assertEquals(0,vod.siteSibling(-1));assertEquals(-1,vod.siteSibling(1));assertEquals(2,vod.alternativeEpisode(0));assertEquals(-1,vod.alternativeEpisode(1));vod.playEpisode(0);assertEquals(VodActivity.DETAIL,vod.screen);assertNull(vod.player);
  String emptyHls="data:application/x-mpegURL;base64,"+android.util.Base64.encodeToString("#EXTM3U\n#EXT-X-TARGETDURATION:5\n#EXT-X-ENDLIST\n".getBytes(java.nio.charset.StandardCharsets.UTF_8),android.util.Base64.NO_WRAP);vod.episodes.get(0).streams.add(new VodCatalog.Stream(emptyHls,"本地空清单测试","application/x-mpegURL",1));vod.playStream(0,0);assertEquals(VodActivity.PLAYER,vod.screen);assertNotNull(vod.player);assertNotNull(vod.playerView);assertEquals("data",vod.player.getCurrentMediaItem().localConfiguration.uri.getScheme());assertEquals(1,vod.history().size());vod.onBackPressed();assertEquals(VodActivity.DETAIL,vod.screen);vod.onBackPressed();assertEquals(VodActivity.BROWSE,vod.screen);assertFalse(vod.isFinishing());
  vod.getPreferences(0).edit().remove("site_search_attempt").commit();assertTrue(vod.beginSearchIndexRefresh());assertFalse(vod.beginSearchIndexRefresh());
 }

}
