package com.skylivetv.app;

import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.TextUtils;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import android.util.LruCache;
import com.google.android.exoplayer2.*;
import com.google.android.exoplayer2.ui.*;
import com.google.android.exoplayer2.upstream.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

/** Independent TV VOD UI. Never reads or changes MainActivity's live preferences/player. */
public final class VodActivity extends Activity {
 static final int BROWSE=0,DETAIL=1,PLAYER=2;
 final Handler handler=new Handler(Looper.getMainLooper());
 final ExecutorService jobs=Executors.newFixedThreadPool(2);
 final ThreadPoolExecutor images=new ThreadPoolExecutor(2,2,10,TimeUnit.SECONDS,new ArrayBlockingQueue<>(48),new ThreadPoolExecutor.DiscardPolicy());
 final LruCache<String,Bitmap> covers=new LruCache<String,Bitmap>(4*1024*1024){protected int sizeOf(String k,Bitmap b){return b.getByteCount();}};
 RemoteEntryGuard entryConfirm;
 boolean siteSource;final HashMap<Integer,String> sitePages=new HashMap<>();final LinkedHashMap<String,VodCatalog.Item> siteIndex=new LinkedHashMap<>();
 volatile boolean closed;Future<?> request;int generation,screen=BROWSE,category=0,offset=0,next=-1,playGeneration;
 String words="",renderedKey="",gridFocusId="",detailFocusId="";boolean autoFocus=true,firstResume=true,resumePlayback;
 final ArrayList<VodCatalog.Item> items=new ArrayList<>();ArrayList<VodCatalog.Episode> episodes=new ArrayList<>();VodCatalog.Item selected;
 GridView grid;TextView status;EditText search;GridAdapter adapter;ListView episodeList;
 ExoPlayer player;PlayerView playerView;FrameLayout playerRoot;LinearLayout playerBar;int episodeIndex,streamIndex;
 final Runnable poll=()->{if(!closed&&(screen==BROWSE||screen==DETAIL)){if(screen==BROWSE&&(category<2||category>=5&&category<=7)&&(search==null||!search.hasFocus()))loadBrowse(true);else if(screen==DETAIL&&selected!=null&&selected.provider.equals("qiyou"))loadDetails(selected,true);}schedulePoll();};
 final Runnable hideBar=()->{if(screen==PLAYER&&playerBar!=null)playerBar.setVisibility(View.GONE);};

 boolean initialSite(){return true;}
 @Override public void onCreate(Bundle state){super.onCreate(state);entryConfirm=new RemoteEntryGuard(SystemClock.uptimeMillis(),getIntent()==null?-1:getIntent().getLongExtra(RemoteEntryGuard.EXTRA_DOWN_TIME,-1));getWindow().addFlags(128);getWindow().getDecorView().setSystemUiVisibility(5894);siteSource=initialSite();loadBrowse(true);schedulePoll();}
 int dp(int n){return TvUi.dp(this,n);}
 void schedulePoll(){handler.removeCallbacks(poll);if(!closed)handler.postDelayed(poll,300000);}
 void stopRequest(){generation++;if(request!=null)request.cancel(true);}
 boolean current(int token,int target){return !closed&&!isFinishing()&&generation==token&&screen==target;}
 void ui(int token,int target,Runnable action){handler.post(()->{if(current(token,target))action.run();});}
 String error(Exception e){Throwable t=e instanceof ExecutionException&&e.getCause()!=null?e.getCause():e;String secure=VodTls.userError(t);if(!secure.isEmpty())return secure;String m=t.getMessage();return m==null?t.getClass().getSimpleName():m;}
 LinearLayout base(String title){LinearLayout root=TvUi.column(this);root.setBackgroundColor(0xff0b1422);root.setPadding(dp(28),dp(18),dp(28),dp(18));LinearLayout top=TvUi.row(this);Button back=TvUi.button(this,"‹ 返回");back.setOnClickListener(v->navigateBack());TvUi.gap(top,back,dp(110));TextView name=TvUi.text(this,title,26);name.setMaxLines(2);name.setEllipsize(TextUtils.TruncateAt.END);top.addView(name,new LinearLayout.LayoutParams(0,-2,1));Button home=TvUi.button(this,"首页");home.setOnClickListener(v->finish());top.addView(home);root.addView(top);return root;}
 String categoryName(){return "奇优影院 · "+(category==5?"电影":category==6?"动漫":category==7?"搜索":category==8?"观看记录":category==1?"最近更新":"电视剧");}
 void selectCategory(int value){category=value;sitePages.clear();next=-1;offset=0;words="";items.clear();autoFocus=true;loadBrowse(true);}
 void showBrowse(){
  boolean restoreFocus=grid!=null&&grid.hasFocus();screen=BROWSE;LinearLayout root=base("影视资源");LinearLayout tabs=TvUi.row(this);tabs.setPadding(0,dp(10),0,dp(8));
  int[] categories={0,5,6,1,8,7};String[] labels={"电视剧","电影","动漫","最近更新","继续观看","搜索"};
  for(int i=0;i<categories.length;i++){final int target=categories[i];Button tab=TvUi.button(this,(category==target?"● ":"")+labels[i]);tab.setOnClickListener(v->{selectCategory(target);if(target==7)search.requestFocus();});TvUi.gap(tabs,tab,-2);}
  Button refresh=TvUi.button(this,"刷新");refresh.setOnClickListener(v->loadBrowse(true));TvUi.gap(tabs,refresh,-2);
  HorizontalScrollView navigation=new HorizontalScrollView(this);navigation.setHorizontalScrollBarEnabled(false);navigation.setFillViewport(true);navigation.addView(tabs);root.addView(navigation);
  LinearLayout find=TvUi.row(this);search=new EditText(this);search.setSingleLine(true);search.setTextColor(0xffedf4ff);search.setHintTextColor(0xffa0b3cc);search.setTextSize(20);search.setHint("搜索奇优影院电影、电视剧、动漫片名");search.setText(words);find.addView(search,new LinearLayout.LayoutParams(0,dp(46),1));Button go=TvUi.button(this,"搜索");find.addView(go);go.setOnClickListener(v->runSearch());search.setOnEditorActionListener((v,id,event)->{if(id==android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH){runSearch();return true;}return false;});search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);root.addView(find);
  status=TvUi.text(this,"正在同步 "+categoryName()+"…",16);status.setMaxLines(2);status.setPadding(0,dp(6),0,dp(6));root.addView(status);
  grid=new GridView(this);grid.setNumColumns(3);grid.setHorizontalSpacing(dp(12));grid.setVerticalSpacing(dp(12));grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);grid.setPadding(dp(4),dp(4),dp(4),dp(4));GradientDrawable selector=new GradientDrawable();selector.setColor(0x002169bc);selector.setStroke(dp(3),0xffa7d7ff);selector.setCornerRadius(dp(10));grid.setSelector(selector);grid.setDrawSelectorOnTop(true);adapter=new GridAdapter();grid.setAdapter(adapter);grid.setOnItemClickListener((a,v,index,id)->{if(index>=0&&index<items.size())loadDetails(items.get(index),false);});grid.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> a){}public void onItemSelected(AdapterView<?> a,View v,int p,long id){if(p>=0&&p<items.size())gridFocusId=items.get(p).provider+items.get(p).id;}});root.addView(grid,new LinearLayout.LayoutParams(-1,0,1));
  LinearLayout pages=TvUi.row(this);Button previous=TvUi.button(this,"上一页"),following=TvUi.button(this,"下一页");previous.setOnClickListener(v->{if(offset>0){offset=Math.max(0,offset-24);autoFocus=true;loadBrowse(false);}});following.setOnClickListener(v->{if(next>=0){offset=next;autoFocus=true;loadBrowse(false);}else Toast.makeText(this,"当前没有下一页",Toast.LENGTH_SHORT).show();});TvUi.gap(pages,previous,dp(130));TvUi.gap(pages,following,dp(130));pages.addView(TvUi.text(this,"方向键选片 · 确定看详情与选集 · 返回上一层",16));root.addView(pages);setContentView(root);int saved=0;for(int i=0;i<items.size();i++)if((items.get(i).provider+items.get(i).id).equals(gridFocusId)){saved=i;break;}grid.setSelection(saved);if(!items.isEmpty())grid.requestFocus();else{root.setFocusableInTouchMode(true);root.requestFocus();}
 }
 void runSearch(){words=search.getText().toString().trim();if(category<2||category>=5)category=7;offset=0;autoFocus=true;((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(search.getWindowToken(),0);loadBrowse(true);}
 File cache(String key){return new File(getCacheDir(),"vod_"+key+".json");}
 boolean siteIndexLoaded;
 synchronized ArrayList<VodCatalog.Item> siteTitles(){if(!siteIndexLoaded){siteIndexLoaded=true;try{org.json.JSONArray pages=new org.json.JSONObject(read(getAssets().open("vod_qiyou_seed.json"))).getJSONArray("pages");for(int n=0;n<pages.length();n++){org.json.JSONObject o=pages.getJSONObject(n);for(VodCatalog.Item i:SiteCatalog.decode(o.toString(),o.getString("url")).page.items)siteIndex.put(i.id,i);}}catch(Exception ignored){}try{File f=cache("qiyou_index");if(f.exists())for(VodCatalog.Item i:SiteCatalog.decode(read(new FileInputStream(f)),SiteCatalog.ORIGIN+"/").page.items)siteIndex.put(i.id,i);}catch(Exception ignored){}}return new ArrayList<>(siteIndex.values());}
 synchronized void mergeSite(SiteCatalog.Page page){siteTitles();for(VodCatalog.Item i:page.page.items){VodCatalog.Item old=siteIndex.remove(i.id);if(old!=null){if(i.poster.isEmpty())i.poster=old.poster;if(i.access.isEmpty())i.access=old.access;}siteIndex.put(i.id,i);}while(siteIndex.size()>1500)siteIndex.remove(siteIndex.keySet().iterator().next());SiteCatalog.Page index=new SiteCatalog.Page();index.page.items.addAll(siteIndex.values());try{write(cache("qiyou_index"),SiteCatalog.encode(index,SiteCatalog.ORIGIN+"/"));}catch(Exception ignored){}}
 synchronized boolean beginSearchIndexRefresh(){long now=System.currentTimeMillis(),elapsed=now-getPreferences(0).getLong("site_search_attempt",0);if(elapsed>=0&&elapsed<21600000)return false;getPreferences(0).edit().putLong("site_search_attempt",now).apply();return true;}
 SiteCatalog.Page savedSite(String url){try{File f=cache("qiyou_"+url.hashCode());if(f.exists())return SiteCatalog.decode(read(new FileInputStream(f)),url);}catch(Exception ignored){}try{org.json.JSONArray pages=new org.json.JSONObject(read(getAssets().open("vod_qiyou_seed.json"))).getJSONArray("pages");for(int n=0;n<pages.length();n++){org.json.JSONObject o=pages.getJSONObject(n);if(o.optString("url").equals(url))return SiteCatalog.decode(o.toString(),url);}}catch(Exception ignored){}return null;}
 void renderSite(SiteCatalog.Page data,int start,String note,String key){data.page.next=data.next.isEmpty()?-1:start+24;if(!data.next.isEmpty())sitePages.put(start+24,data.next);render(data.page,note+" · 原站第 "+(start/24+1)+" 页",key);}
 void loadSitePage(int token,int cat,int start,String query,String key){
  if(cat==7){ArrayList<VodCatalog.Item> titles=siteTitles();ui(token,BROWSE,()->render(listPage(titles,query,start),"原生标题搜索 · 索引 "+titles.size()+" 部 · 非全站检索",key));if(!beginSearchIndexRefresh())return;int failed=0;for(String path:new String[]{"/label/all-top.html","/label/all-new.html"}){if(Thread.currentThread().isInterrupted()||closed)return;try{Thread.sleep(2000);mergeSite(SiteCatalog.parsePage(VodCatalog.get(SiteCatalog.ORIGIN+path),SiteCatalog.ORIGIN+path));}catch(InterruptedException interrupted){Thread.currentThread().interrupt();return;}catch(Exception e){failed++;}}ArrayList<VodCatalog.Item> updated=siteTitles();final int failures=failed;ui(token,BROWSE,()->render(listPage(updated,query,start),"原生标题搜索 · 索引 "+updated.size()+" 部 · "+(failures>0?"部分更新失败，保留缓存":"榜单/更新目录已同步")+" · 非全站检索",key));return;}
  final String url=start==0?(cat==1?SiteCatalog.ORIGIN+"/label/all-new.html":SiteCatalog.type(cat)):sitePages.get(start);if(url==null){ui(token,BROWSE,()->status.setText("分页记录已失效，请返回第一页或刷新"));return;}
  SiteCatalog.Page saved=savedSite(url);if(saved!=null){SiteCatalog.Page old=saved;mergeSite(old);ui(token,BROWSE,()->renderSite(old,start,"缓存片目 · 正在更新",key));}
  try{SiteCatalog.Page data=SiteCatalog.parsePage(VodCatalog.get(url),url);mergeSite(data);try{write(cache("qiyou_"+url.hashCode()),SiteCatalog.encode(data,url));}catch(Exception ignored){}ui(token,BROWSE,()->renderSite(data,start,"奇优影院 · 按原站顺序 · 同步 "+VodCatalog.stamp(System.currentTimeMillis()),key));}
  catch(Exception e){if(Thread.currentThread().isInterrupted())return;String message=error(e);if(saved!=null){SiteCatalog.Page old=saved;ui(token,BROWSE,()->renderSite(old,start,"联网失败，使用缓存（非实时） · "+message,key));}else ui(token,BROWSE,()->status.setText("原站目录加载失败："+message+" · 可刷新重试"));}
 }
 String read(InputStream in)throws Exception{try(InputStream source=in;ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[8192];int n;while((n=source.read(b))!=-1){out.write(b,0,n);if(out.size()>6*1024*1024)throw new IOException("缓存过大");}return out.toString("UTF-8");}}
 synchronized void write(File file,String data)throws Exception{File tmp=new File(file.getPath()+".tmp");try(OutputStream out=new FileOutputStream(tmp)){out.write(data.getBytes("UTF-8"));}if(!tmp.renameTo(file)){try(OutputStream out=new FileOutputStream(file)){out.write(data.getBytes("UTF-8"));}tmp.delete();}}
 void render(VodCatalog.Page page,String note,String key){
  int old=grid.getSelectedItemPosition();String selectedId=gridFocusId.isEmpty()?(old>=0&&old<items.size()?items.get(old).provider+items.get(old).id:""):gridFocusId;
  items.clear();items.addAll(page.items);next=page.next;renderedKey=key;adapter.notifyDataSetChanged();status.setText(note+(items.isEmpty()?" · 未找到匹配条目，可换个关键词":""));
  int restore=0;for(int i=0;i<items.size();i++)if((items.get(i).provider+items.get(i).id).equals(selectedId)){restore=i;break;}grid.setSelection(restore);if(autoFocus&&!items.isEmpty()&&!search.hasFocus()){grid.requestFocus();autoFocus=false;}
 }
 VodCatalog.Page listPage(List<VodCatalog.Item> list,String query,int start){ArrayList<VodCatalog.Item> matches=VodCatalog.filter(list,query);VodCatalog.Page page=new VodCatalog.Page();page.total=matches.size();for(int i=start;i<Math.min(matches.size(),start+24);i++)page.items.add(matches.get(i));if(start+24<matches.size())page.next=start+24;return page;}
 ArrayList<VodCatalog.Item> history(){ArrayList<VodCatalog.Item> result=new ArrayList<>();try{JSONArray list=new JSONArray(getPreferences(0).getString("watch_history","[]"));for(int n=0;n<list.length();n++){JSONObject o=list.getJSONObject(n);VodCatalog.Item i=new VodCatalog.Item(o.getString("provider"),o.getString("id"),o.getString("title"));i.albumId=o.optString("album");i.poster=o.optString("poster");i.page=o.optString("page");i.mediaType=o.optString("kind");i.author=o.optString("author");i.license=o.optString("license");i.declaredCount=o.optInt("count");i.access="已观看 · 打开选集继续";result.add(i);}}catch(Exception ignored){}return result;}
 void rememberTitle(){if(selected==null)return;try{ArrayList<VodCatalog.Item> list=history();for(int n=list.size()-1;n>=0;n--)if(list.get(n).provider.equals(selected.provider)&&list.get(n).id.equals(selected.id))list.remove(n);list.add(0,selected);JSONArray out=new JSONArray();for(int n=0;n<Math.min(20,list.size());n++){VodCatalog.Item i=list.get(n);out.put(new JSONObject().put("provider",i.provider).put("id",i.id).put("title",i.title).put("album",i.albumId).put("poster",i.poster).put("page",i.page).put("kind",i.mediaType).put("author",i.author).put("license",i.license).put("count",i.declaredCount));}getPreferences(0).edit().putString("watch_history",out.toString()).apply();}catch(Exception ignored){}}
 void loadBrowse(boolean fresh){
  stopRequest();final int token=generation,cat=category,start=offset;final String query=words,key=(siteSource?"site|":"official|")+cat+"|"+start+"|"+query;if(!key.equals(renderedKey)){items.clear();gridFocusId="";}showBrowse();
  request=jobs.submit(()->{try{
   if(cat==8){ArrayList<VodCatalog.Item> recent=history();ui(token,BROWSE,()->render(listPage(recent,query,start),"观看记录 · 旧片库记录仅保留，可按片名搜索奇优影院",key));return;}
   loadSitePage(token,cat,start,query,key);
  }catch(Exception e){if(Thread.currentThread().isInterrupted())return;String message=error(e);ui(token,BROWSE,()->status.setText("奇优影院目录加载失败："+message+" · 可刷新重试"));}});
 }

 void showDetails(String note){
  screen=DETAIL;LinearLayout root=base(selected.title);LinearLayout actions=TvUi.row(this);actions.setPadding(0,dp(10),0,dp(8));Button refresh=TvUi.button(this,"刷新选集"),latest=TvUi.button(this,"播放最新 / 末集"),source=TvUi.button(this,"来源与权限");refresh.setOnClickListener(v->loadDetails(selected,true));latest.setOnClickListener(v->{if(!episodes.isEmpty())playEpisode(episodes.size()-1);});source.setOnClickListener(v->sourceInfo(selected));for(Button b:new Button[]{refresh,latest,source})TvUi.gap(actions,b,-2);root.addView(actions);
  TextView summary=TvUi.text(this,selected.description,18);summary.setMaxLines(3);summary.setEllipsize(TextUtils.TruncateAt.END);root.addView(summary);status=TvUi.text(this,note,17);status.setPadding(0,dp(10),0,dp(8));root.addView(status);
  episodeList=new ListView(this);GradientDrawable episodeFocus=new GradientDrawable();episodeFocus.setColor(0x222169bc);episodeFocus.setStroke(dp(3),0xffa7d7ff);episodeFocus.setCornerRadius(dp(8));episodeList.setSelector(episodeFocus);episodeList.setDrawSelectorOnTop(true);episodeList.setDividerHeight(dp(5));episodeList.setAdapter(new BaseAdapter(){public int getCount(){return episodes.size();}public Object getItem(int p){return episodes.get(p);}public long getItemId(int p){return p;}public View getView(int p,View convert,android.view.ViewGroup parent){TextView t=TvUi.text(VodActivity.this,episodes.get(p).title+"\n"+(episodes.get(p).item.access),20);t.setPadding(dp(18),dp(12),dp(18),dp(12));t.setMinHeight(dp(72));t.setMaxLines(3);t.setBackgroundColor(0xff19263b);return t;}});
  episodeList.setOnItemClickListener((a,v,p,id)->{if(p>=0&&p<episodes.size())playEpisode(p);});episodeList.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> a){}public void onItemSelected(AdapterView<?> a,View v,int p,long id){if(screen==DETAIL&&p>=0&&p<episodes.size())detailFocusId=episodes.get(p).item.id;}});root.addView(episodeList,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);if(!episodes.isEmpty()){int position=0;String remembered=detailFocusId.isEmpty()?getPreferences(0).getString("episode_"+selected.id,""):detailFocusId;for(int i=0;i<episodes.size();i++)if(episodes.get(i).item.id.equals(selected.id)||episodes.get(i).item.id.equals(remembered)){position=i;break;}episodeList.setSelection(position);episodeList.requestFocus();}else{root.setFocusableInTouchMode(true);root.requestFocus();}
 }
 void loadDetails(VodCatalog.Item item,boolean refreshing){
  stopRequest();selected=item;final int token=generation;if(!refreshing){episodes=new ArrayList<>();detailFocusId="";}
  if(!item.provider.equals("qiyou")){new AlertDialog.Builder(this).setTitle("已保留旧观看记录").setMessage("旧片库已移除，可使用此片名搜索奇优影院。").setPositiveButton("搜索片名",(d,w)->{words=item.title;category=7;offset=0;loadBrowse(true);}).setNegativeButton("返回",null).show();return;}
  showDetails("正在同步原站选集…");request=jobs.submit(()->{try{ArrayList<VodCatalog.Episode> list=SiteCatalog.parseEpisodes(VodCatalog.get(item.page),item);ui(token,DETAIL,()->{episodes=list;showDetails("奇优影院原生选集 · "+list.size()+" 个选集条目");});}catch(Exception e){if(Thread.currentThread().isInterrupted())return;String message=error(e);ui(token,DETAIL,()->showDetails("选集更新失败："+message));}});
 }

 void sourceInfo(VodCatalog.Item item){new AlertDialog.Builder(this).setTitle("奇优影院片目").setMessage(item.author+"\n"+item.access+"\n奇优影院 · 原生播放").setPositiveButton("关闭",null).show();}

 void playEpisode(int index){
  if(index<0||index>=episodes.size())return;stopRequest();releasePlayer();episodeIndex=index;streamIndex=0;VodCatalog.Episode ep=episodes.get(index);getPreferences(0).edit().putString("episode_"+selected.id,ep.item.id).apply();showDetails("正在加载原生播放线路…");final int token=generation;
  request=jobs.submit(()->{try{int chosen=index;ArrayList<VodCatalog.Stream> streams;try{streams=SiteCatalog.resolve(ep.item);}catch(Exception first){if(Thread.currentThread().isInterrupted())return;chosen=alternativeEpisode(index);if(chosen<0)throw first;ui(token,DETAIL,()->showDetails("所选线路暂不可用，尝试同集备用线路…"));streams=SiteCatalog.resolve(episodes.get(chosen).item);}final int actual=chosen;final ArrayList<VodCatalog.Stream> resolved=streams;ui(token,DETAIL,()->{episodeIndex=actual;VodCatalog.Episode playing=episodes.get(actual);playing.streams.clear();playing.streams.addAll(resolved);getPreferences(0).edit().putString("episode_"+selected.id,playing.item.id).apply();playStream(0,resumePosition(playing));});}catch(Exception e){if(Thread.currentThread().isInterrupted())return;String message=error(e);ui(token,DETAIL,()->showDetails("此线路暂不可播："+message+(alternativeEpisode(index)<0?" · 暂无同集备用线路，可稍后重试":" · 可重新选择线路")));}});
 }

 String progressKey(VodCatalog.Episode ep){return "resume_"+ep.item.provider+"_"+ep.item.id+"_"+ep.title.hashCode();}
 long resumePosition(VodCatalog.Episode ep){return getPreferences(0).getLong(progressKey(ep),0);}
 void releasePlayer(){handler.removeCallbacks(hideBar);playGeneration++;if(player!=null){if(episodeIndex>=0&&episodeIndex<episodes.size()){long position=player.getCurrentPosition(),duration=player.getDuration();getPreferences(0).edit().putLong(progressKey(episodes.get(episodeIndex)),position>30000&&(duration<=0||position<duration-15000)?position:0).apply();}player.release();player=null;}playerView=null;}
 void showPlayerBar(){if(playerBar!=null){playerBar.setVisibility(View.VISIBLE);handler.removeCallbacks(hideBar);handler.postDelayed(hideBar,7000);}}
 void playStream(int index,long position){
  rememberTitle();VodCatalog.Episode ep=episodes.get(episodeIndex);if(index<0||index>=ep.streams.size())return;releasePlayer();streamIndex=index;screen=PLAYER;final int token=++playGeneration;VodCatalog.Stream stream=ep.streams.get(index);
  playerRoot=new FrameLayout(this);playerRoot.setBackgroundColor(0xff000000);playerView=new PlayerView(this);playerView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FIT);playerView.setControllerShowTimeoutMs(5000);playerView.setUseController(true);playerRoot.addView(playerView,new FrameLayout.LayoutParams(-1,-1));
  playerBar=TvUi.row(this);playerBar.setPadding(dp(24),dp(18),dp(24),dp(8));playerBar.setBackgroundColor(0xcc0b1422);Button back=TvUi.button(this,"‹ 选集"),previous=TvUi.button(this,"上一集"),choose=TvUi.button(this,"选集"),nextButton=TvUi.button(this,"下一集"),quality=TvUi.button(this,"格式 / 画质");
  back.setOnClickListener(v->leavePlayer());previous.setOnClickListener(v->{int target=siteSibling(-1);if(target>=0)playEpisode(target);});nextButton.setOnClickListener(v->{int target=siteSibling(1);if(target>=0)playEpisode(target);});choose.setOnClickListener(v->chooseEpisode());quality.setOnClickListener(v->{String[] labels=new String[ep.streams.size()];for(int i=0;i<labels.length;i++)labels[i]=ep.streams.get(i).label;new AlertDialog.Builder(this).setTitle("兼容格式 / 画质").setSingleChoiceItems(labels,streamIndex,(d,w)->{long pos=player==null?0:player.getCurrentPosition();d.dismiss();playStream(w,pos);}).setNegativeButton("关闭",null).show();});for(Button button:new Button[]{back,previous,choose,nextButton,quality})TvUi.gap(playerBar,button,-2);playerRoot.addView(playerBar,new FrameLayout.LayoutParams(-1,-2,Gravity.TOP));setContentView(playerRoot);
  DataSource.Factory http=()->new VodHttpDataSource(VodCatalog.UA,8000,15000);
  player=new ExoPlayer.Builder(this).setRenderersFactory(new DefaultRenderersFactory(this).setEnableDecoderFallback(true)).setMediaSourceFactory(new com.google.android.exoplayer2.source.DefaultMediaSourceFactory(new DefaultDataSource.Factory(this,http))).build();playerView.setPlayer(player);
  player.addListener(new Player.Listener(){public void onPlayerError(PlaybackException failure){if(token!=playGeneration||screen!=PLAYER)return;if(streamIndex+1<Math.min(ep.streams.size(),4)){long pos=player.getCurrentPosition();handler.post(()->{if(token==playGeneration&&screen==PLAYER)playStream(streamIndex+1,pos);});}else playerError(ep,error(failure),token);}public void onPlaybackStateChanged(int state){if(token!=playGeneration)return;if(state==Player.STATE_ENDED){showPlayerBar();Toast.makeText(VodActivity.this,"本集结束，可选择下一集",Toast.LENGTH_LONG).show();}}});
  player.setMediaItem(new MediaItem.Builder().setUri(stream.url).setMimeType(stream.mime).setMediaMetadata(new MediaMetadata.Builder().setTitle(ep.title).build()).build());if(position>0)player.seekTo(position);player.prepare();player.play();playerView.requestFocus();showPlayerBar();
 }
 void playerError(VodCatalog.Episode ep,String message,int token){new AlertDialog.Builder(this).setTitle("暂时无法播放").setMessage(message+"\n可重新加载当前线路，或返回选集更换线路。").setPositiveButton("重新加载",(d,w)->{if(token==playGeneration){leavePlayer();playEpisode(episodeIndex);}}).setNeutralButton("更换线路",(d,w)->leavePlayer()).setNegativeButton("返回选集",(d,w)->leavePlayer()).show();}

 void chooseEpisode(){String[] labels=new String[episodes.size()];for(int i=0;i<labels.length;i++)labels[i]=episodes.get(i).title;new AlertDialog.Builder(this).setTitle("选择分集").setSingleChoiceItems(labels,episodeIndex,(d,w)->{d.dismiss();playEpisode(w);}).setNegativeButton("关闭",null).show();}
 void leavePlayer(){releasePlayer();showDetails("选集保留 · 重新打开剧目或点刷新获取最新集数");}
 int siteSibling(int delta){if(episodeIndex<0||episodeIndex>=episodes.size())return -1;String[] p=episodes.get(episodeIndex).item.id.split("-");if(p.length!=3)return -1;try{String id=p[0]+"-"+p[1]+"-"+(Integer.parseInt(p[2])+delta);for(int n=0;n<episodes.size();n++)if(episodes.get(n).item.id.equals(id))return n;}catch(Exception ignored){}return -1;}
 int alternativeEpisode(int index){if(index<0||index>=episodes.size())return -1;String[] p=episodes.get(index).item.id.split("-");if(p.length!=3)return -1;for(int n=0;n<episodes.size();n++){String[] q=episodes.get(n).item.id.split("-");if(q.length==3&&q[0].equals(p[0])&&q[2].equals(p[2])&&!q[1].equals(p[1]))return n;}return -1;}
 void navigateBack(){if(screen==PLAYER){leavePlayer();return;}if(screen==DETAIL){stopRequest();autoFocus=false;loadBrowse(false);return;}finish();}
 @Override public void onBackPressed(){navigateBack();}
 @Override public boolean dispatchKeyEvent(KeyEvent event){if(entryConfirm!=null&&RemoteEntryGuard.confirm(event.getKeyCode())&&entryConfirm.consume(event.getAction(),event.getRepeatCount(),event.getDownTime(),SystemClock.uptimeMillis()))return true;if(screen==PLAYER&&event.getAction()==KeyEvent.ACTION_DOWN){if(event.getKeyCode()==KeyEvent.KEYCODE_MENU){showPlayerBar();playerBar.getChildAt(0).requestFocus();return true;}showPlayerBar();}return super.dispatchKeyEvent(event);}
 @Override protected void onPause(){super.onPause();handler.removeCallbacks(poll);if(player!=null){resumePlayback=player.getPlayWhenReady();player.pause();}}
 @Override protected void onResume(){super.onResume();if(firstResume)firstResume=false;else if(screen==BROWSE&&(category<2||category>=5&&category<=7))loadBrowse(true);if(player!=null&&resumePlayback)player.play();schedulePoll();}
 @Override protected void onDestroy(){closed=true;stopRequest();handler.removeCallbacksAndMessages(null);releasePlayer();jobs.shutdownNow();images.shutdownNow();covers.evictAll();super.onDestroy();}
 final class Holder {ImageView image;TextView title,meta;}
 final class GridAdapter extends BaseAdapter {
  public int getCount(){return items.size();}public Object getItem(int p){return items.get(p);}public long getItemId(int p){return p;}
  public View getView(int p,View recycled,android.view.ViewGroup parent){Holder h;LinearLayout card;if(recycled instanceof LinearLayout){card=(LinearLayout)recycled;h=(Holder)card.getTag();}else{card=TvUi.column(VodActivity.this);card.setPadding(dp(9),dp(9),dp(9),dp(9));GradientDrawable bg=new GradientDrawable();bg.setColor(0xff19263b);bg.setCornerRadius(dp(10));card.setBackground(bg);h=new Holder();h.image=new ImageView(VodActivity.this);h.image.setScaleType(ImageView.ScaleType.CENTER_CROP);h.image.setBackgroundColor(0xff101c2c);card.addView(h.image,new LinearLayout.LayoutParams(-1,dp(108)));h.title=TvUi.text(VodActivity.this,"",20);h.title.setMaxLines(2);h.title.setEllipsize(TextUtils.TruncateAt.END);h.title.setMinHeight(dp(52));card.addView(h.title);h.meta=TvUi.text(VodActivity.this,"",15);h.meta.setMaxLines(2);h.meta.setEllipsize(TextUtils.TruncateAt.END);h.meta.setMinHeight(dp(38));card.addView(h.meta);card.setTag(h);}
   VodCatalog.Item item=items.get(p);h.title.setText(item.title);h.meta.setText(item.provider.equals("qiyou")?item.author+" · "+item.access:"旧观看记录 · 可按片名搜索奇优影院");h.image.setImageDrawable(null);h.image.setTag(item.poster);if(item.provider.equals("qiyou"))loadCover(item.poster,h.image);return card;
  }
 }
 void loadCover(String url,ImageView image){if(!url.startsWith("https://"))return;Bitmap old=covers.get(url);if(old!=null){image.setImageBitmap(old);return;}images.execute(()->{HttpURLConnection conn=null;try{if(closed)return;conn=VodTls.open(new URL(url));conn.setConnectTimeout(6000);conn.setReadTimeout(6000);conn.setRequestProperty("User-Agent",VodCatalog.UA);try(InputStream in=conn.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1){out.write(b,0,n);if(out.size()>2*1024*1024)return;}Bitmap bitmap=PosterDecoder.decode(out.toByteArray());if(bitmap==null)return;covers.put(url,bitmap);handler.post(()->{if(!closed&&url.equals(image.getTag()))image.setImageBitmap(bitmap);});}}catch(OutOfMemoryError lowMemory){covers.evictAll();}catch(Exception ignored){}finally{if(conn!=null)conn.disconnect();}});}
}
