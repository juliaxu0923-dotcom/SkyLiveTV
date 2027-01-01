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
import android.webkit.*;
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
 static final int BROWSE=0,DETAIL=1,PLAYER=2,WEB=3;
 final Handler handler=new Handler(Looper.getMainLooper());
 final ExecutorService jobs=Executors.newFixedThreadPool(2);
 final ThreadPoolExecutor images=new ThreadPoolExecutor(2,2,10,TimeUnit.SECONDS,new ArrayBlockingQueue<>(48),new ThreadPoolExecutor.DiscardPolicy());
 final LruCache<String,Bitmap> covers=new LruCache<String,Bitmap>(4*1024*1024){protected int sizeOf(String k,Bitmap b){return b.getByteCount();}};
 RemoteEntryGuard entryConfirm;
 volatile boolean closed;volatile CctvCatalog.Snapshot snapshot,movies,animation;Future<?> request;int generation,screen=BROWSE,category=0,offset=0,next=-1,playGeneration;
 String words="",renderedKey="",gridFocusId="",detailFocusId="";boolean autoFocus=true,firstResume=true,resumePlayback;
 final ArrayList<VodCatalog.Item> items=new ArrayList<>();ArrayList<VodCatalog.Episode> episodes=new ArrayList<>();VodCatalog.Item selected;
 GridView grid;TextView status;EditText search;GridAdapter adapter;ListView episodeList;
 ExoPlayer player;PlayerView playerView;FrameLayout playerRoot;LinearLayout playerBar;int episodeIndex,streamIndex;WebView web;View fullWeb;WebChromeClient.CustomViewCallback fullCallback;
 final Runnable poll=()->{if(!closed&&(screen==BROWSE||screen==DETAIL)){if(screen==BROWSE&&(category<2||category>=5&&category<=7)&&(search==null||!search.hasFocus()))loadBrowse(true);else if(screen==DETAIL&&selected!=null&&selected.provider.startsWith("cctv"))loadDetails(selected,true);}schedulePoll();};
 final Runnable hideBar=()->{if(screen==PLAYER&&playerBar!=null)playerBar.setVisibility(View.GONE);};

 @Override public void onCreate(Bundle state){super.onCreate(state);entryConfirm=new RemoteEntryGuard(SystemClock.uptimeMillis(),getIntent()==null?-1:getIntent().getLongExtra(RemoteEntryGuard.EXTRA_DOWN_TIME,-1));getWindow().addFlags(128);getWindow().getDecorView().setSystemUiVisibility(5894);loadBrowse(true);schedulePoll();}
 int dp(int n){return TvUi.dp(this,n);}
 void schedulePoll(){handler.removeCallbacks(poll);if(!closed)handler.postDelayed(poll,300000);}
 void stopRequest(){generation++;if(request!=null)request.cancel(true);}
 boolean current(int token,int target){return !closed&&!isFinishing()&&generation==token&&screen==target;}
 void ui(int token,int target,Runnable action){handler.post(()->{if(current(token,target))action.run();});}
 String error(Exception e){Throwable t=e instanceof ExecutionException&&e.getCause()!=null?e.getCause():e;String m=t.getMessage();return m==null?t.getClass().getSimpleName():m;}
 LinearLayout base(String title){LinearLayout root=TvUi.column(this);root.setBackgroundColor(0xff0b1422);root.setPadding(dp(28),dp(18),dp(28),dp(18));LinearLayout top=TvUi.row(this);Button back=TvUi.button(this,"‹ 返回");back.setOnClickListener(v->navigateBack());TvUi.gap(top,back,dp(110));TextView name=TvUi.text(this,title,26);name.setMaxLines(2);name.setEllipsize(TextUtils.TruncateAt.END);top.addView(name,new LinearLayout.LayoutParams(0,-2,1));Button home=TvUi.button(this,"首页");home.setOnClickListener(v->finish());top.addView(home);root.addView(top);return root;}
 String categoryName(){return new String[]{"电视剧 · 国产新剧与热播剧","最近更新 · 近期上架剧","中文老电影 · 开放片库","经典电影 · 公共领域","经典剧集 / 连载","电影 · 央视官方","动漫 · 央视动画","搜索 · 电影 / 电视剧 / 动漫","继续观看"}[category];}
 void selectCategory(int value){category=value;offset=0;words="";items.clear();autoFocus=true;loadBrowse(true);}
 void showBrowse(){
  boolean restoreFocus=grid!=null&&grid.hasFocus();screen=BROWSE;LinearLayout root=base("影视资源");LinearLayout tabs=TvUi.row(this);tabs.setPadding(0,dp(10),0,dp(8));
  int[] categories={0,5,6,1,8,7};String[] labels={"电视剧","电影","动漫","最近更新","继续观看","搜索"};
  for(int i=0;i<categories.length;i++){final int target=categories[i];Button tab=TvUi.button(this,(category==target?"● ":"")+labels[i]);tab.setOnClickListener(v->{selectCategory(target);if(target==7)search.requestFocus();});TvUi.gap(tabs,tab,-2);}
  Button open=TvUi.button(this,"更多片库"),refresh=TvUi.button(this,"刷新");open.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("开放片库 · 经典与公共领域作品").setItems(new String[]{"中文老电影","经典电影（公共领域）","经典剧集 / 连载"},(d,w)->selectCategory(w+2)).show());refresh.setOnClickListener(v->loadBrowse(true));for(Button b:new Button[]{open,refresh})TvUi.gap(tabs,b,-2);
  HorizontalScrollView navigation=new HorizontalScrollView(this);navigation.setHorizontalScrollBarEnabled(false);navigation.setFillViewport(true);navigation.addView(tabs);root.addView(navigation);
  LinearLayout find=TvUi.row(this);search=new EditText(this);search.setSingleLine(true);search.setTextColor(0xffedf4ff);search.setHintTextColor(0xffa0b3cc);search.setTextSize(20);search.setHint(category>=2&&category<=4?"搜索当前开放片库":"搜索电影、电视剧、动漫片名");search.setText(words);find.addView(search,new LinearLayout.LayoutParams(0,dp(46),1));Button go=TvUi.button(this,"搜索");find.addView(go);go.setOnClickListener(v->runSearch());search.setOnEditorActionListener((v,id,event)->{if(id==android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH){runSearch();return true;}return false;});search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);root.addView(find);
  status=TvUi.text(this,"正在同步 "+categoryName()+"…",16);status.setMaxLines(2);status.setPadding(0,dp(6),0,dp(6));root.addView(status);
  grid=new GridView(this);grid.setNumColumns(3);grid.setHorizontalSpacing(dp(12));grid.setVerticalSpacing(dp(12));grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);grid.setPadding(dp(4),dp(4),dp(4),dp(4));GradientDrawable selector=new GradientDrawable();selector.setColor(0x002169bc);selector.setStroke(dp(3),0xffa7d7ff);selector.setCornerRadius(dp(10));grid.setSelector(selector);grid.setDrawSelectorOnTop(true);adapter=new GridAdapter();grid.setAdapter(adapter);grid.setOnItemClickListener((a,v,index,id)->{if(index>=0&&index<items.size())loadDetails(items.get(index),false);});grid.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> a){}public void onItemSelected(AdapterView<?> a,View v,int p,long id){if(p>=0&&p<items.size())gridFocusId=items.get(p).provider+items.get(p).id;}});root.addView(grid,new LinearLayout.LayoutParams(-1,0,1));
  LinearLayout pages=TvUi.row(this);Button previous=TvUi.button(this,"上一页"),following=TvUi.button(this,"下一页");previous.setOnClickListener(v->{if(offset>0){offset=Math.max(0,offset-24);autoFocus=true;loadBrowse(false);}});following.setOnClickListener(v->{if(next>=0){offset=next;autoFocus=true;loadBrowse(false);}else Toast.makeText(this,"当前没有下一页",Toast.LENGTH_SHORT).show();});TvUi.gap(pages,previous,dp(130));TvUi.gap(pages,following,dp(130));pages.addView(TvUi.text(this,"方向键选片 · 确定看详情与选集 · 返回上一层",16));root.addView(pages);setContentView(root);int saved=0;for(int i=0;i<items.size();i++)if((items.get(i).provider+items.get(i).id).equals(gridFocusId)){saved=i;break;}grid.setSelection(saved);if(!items.isEmpty())grid.requestFocus();else{root.setFocusableInTouchMode(true);root.requestFocus();}
 }
 void runSearch(){words=search.getText().toString().trim();if(category<2||category>=5)category=7;offset=0;autoFocus=true;((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(search.getWindowToken(),0);loadBrowse(true);}
 File cache(String key){return new File(getCacheDir(),"vod_"+key+".json");}
 String read(InputStream in)throws Exception{try(InputStream source=in;ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[8192];int n;while((n=source.read(b))!=-1){out.write(b,0,n);if(out.size()>6*1024*1024)throw new IOException("缓存过大");}return out.toString("UTF-8");}}
 synchronized void write(File file,String data)throws Exception{File tmp=new File(file.getPath()+".tmp");try(OutputStream out=new FileOutputStream(tmp)){out.write(data.getBytes("UTF-8"));}if(!tmp.renameTo(file)){try(OutputStream out=new FileOutputStream(file)){out.write(data.getBytes("UTF-8"));}tmp.delete();}}
 void render(VodCatalog.Page page,String note,String key){
  int old=grid.getSelectedItemPosition();String selectedId=gridFocusId.isEmpty()?(old>=0&&old<items.size()?items.get(old).provider+items.get(old).id:""):gridFocusId;
  items.clear();items.addAll(page.items);next=page.next;renderedKey=key;adapter.notifyDataSetChanged();status.setText(note+(items.isEmpty()?" · 未找到匹配条目，可换个关键词":""));
  int restore=0;for(int i=0;i<items.size();i++)if((items.get(i).provider+items.get(i).id).equals(selectedId)){restore=i;break;}grid.setSelection(restore);if(autoFocus&&!items.isEmpty()&&!search.hasFocus()){grid.requestFocus();autoFocus=false;}
 }
 VodCatalog.Page albumPage(CctvCatalog.Snapshot data,String query,int start){ArrayList<VodCatalog.Item> matches=CctvCatalog.filter(data.items,query);VodCatalog.Page page=new VodCatalog.Page();page.total=matches.size();for(int i=start;i<Math.min(matches.size(),start+24);i++)page.items.add(matches.get(i));if(start+24<matches.size())page.next=start+24;return page;}
 CctvCatalog.Snapshot savedCatalog(String kind){
  CctvCatalog.Snapshot value=kind.equals("电视剧")?snapshot:kind.equals("电影")?movies:animation;if(value!=null)return value;
  String key=kind.equals("电视剧")?"cctv_catalog":kind.equals("电影")?"movies":"animation";
  try{File f=cache(key);if(f.exists())value=CctvCatalog.parseAlbums(read(new FileInputStream(f)),kind);}catch(Exception ignored){}
  if(value==null)try{value=CctvCatalog.parseAlbums(read(getAssets().open(kind.equals("电视剧")?"vod_cctv_seed.json":"vod_"+key+"_seed.json")),kind);}catch(Exception ignored){}
  putCatalog(kind,value);return value;
 }
 void putCatalog(String kind,CctvCatalog.Snapshot value){if(kind.equals("电视剧"))snapshot=value;else if(kind.equals("电影"))movies=value;else animation=value;}
 CctvCatalog.Snapshot catalog(String kind,boolean fresh)throws Exception{
  CctvCatalog.Snapshot value=savedCatalog(kind);if(fresh||value==null||System.currentTimeMillis()-value.fetchedAt>300000){String raw=CctvCatalog.fetchAlbums(kind);value=CctvCatalog.parseAlbums(raw,kind);putCatalog(kind,value);try{write(cache(kind.equals("电视剧")?"cctv_catalog":kind.equals("电影")?"movies":"animation"),raw);}catch(Exception ignored){}}return value;
 }
 VodCatalog.Page listPage(List<VodCatalog.Item> list,String query,int start){ArrayList<VodCatalog.Item> matches=CctvCatalog.filter(list,query);VodCatalog.Page page=new VodCatalog.Page();page.total=matches.size();for(int i=start;i<Math.min(matches.size(),start+24);i++)page.items.add(matches.get(i));if(start+24<matches.size())page.next=start+24;return page;}
 ArrayList<VodCatalog.Item> history(){ArrayList<VodCatalog.Item> result=new ArrayList<>();try{JSONArray list=new JSONArray(getPreferences(0).getString("watch_history","[]"));for(int n=0;n<list.length();n++){JSONObject o=list.getJSONObject(n);VodCatalog.Item i=new VodCatalog.Item(o.getString("provider"),o.getString("id"),o.getString("title"));i.albumId=o.optString("album");i.poster=o.optString("poster");i.page=o.optString("page");i.mediaType=o.optString("kind");i.author=o.optString("author");i.license=o.optString("license");i.declaredCount=o.optInt("count");i.access="已观看 · 打开选集继续";result.add(i);}}catch(Exception ignored){}return result;}
 void rememberTitle(){if(selected==null)return;try{ArrayList<VodCatalog.Item> list=history();for(int n=list.size()-1;n>=0;n--)if(list.get(n).provider.equals(selected.provider)&&list.get(n).id.equals(selected.id))list.remove(n);list.add(0,selected);JSONArray out=new JSONArray();for(int n=0;n<Math.min(20,list.size());n++){VodCatalog.Item i=list.get(n);out.put(new JSONObject().put("provider",i.provider).put("id",i.id).put("title",i.title).put("album",i.albumId).put("poster",i.poster).put("page",i.page).put("kind",i.mediaType).put("author",i.author).put("license",i.license).put("count",i.declaredCount));}getPreferences(0).edit().putString("watch_history",out.toString()).apply();}catch(Exception ignored){}}
 void loadBrowse(boolean fresh){
  stopRequest();final int token=generation,cat=category,start=offset;final String query=words,key=cat+"|"+start+"|"+query;if(!key.equals(renderedKey)){items.clear();gridFocusId="";}showBrowse();
  request=jobs.submit(()->{try{
   if(cat==8){ArrayList<VodCatalog.Item> recent=history();ui(token,BROWSE,()->render(listPage(recent,query,start),recent.isEmpty()?"还没有观看记录 · 播放后会自动记住剧目与进度":"继续观看 · 按确定查看选集并续播",key));return;}
   if(cat==7){
    ArrayList<VodCatalog.Item> cached=CctvCatalog.searchAcross(query,savedCatalog("电视剧"),savedCatalog("电影"),savedCatalog("动画片"));ui(token,BROWSE,()->render(listPage(cached,"",start),"跨分类片名搜索 · 正在更新官方目录",key));
    int failed=0;for(String kind:new String[]{"电视剧","电影","动画片"}){if(Thread.currentThread().isInterrupted())return;try{catalog(kind,fresh);}catch(Exception e){failed++;}}
    ArrayList<VodCatalog.Item> matches=CctvCatalog.searchAcross(query,snapshot,movies,animation);final int failures=failed;ui(token,BROWSE,()->render(listPage(matches,"",start),"电影 / 电视剧 / 动漫 · 匹配 "+matches.size()+" 部"+(failures>0?" · "+failures+" 类联网失败，使用已有目录":" · 已同步官方目录"),key));return;
   }
   if(cat<2||cat==5||cat==6){String kind=cat==5?"电影":cat==6?"动画片":"电视剧";CctvCatalog.Snapshot saved=savedCatalog(kind);
    if(cat!=1&&saved!=null)ui(token,BROWSE,()->render(albumPage(saved,query,start),"推荐片目 · "+categoryName()+" · 正在核验更新",key));
    CctvCatalog.Snapshot data=catalog(kind,fresh);
    if(cat==1){CctvCatalog.Latest latest=CctvCatalog.latest(CctvCatalog.filter(data.items,query),start);ui(token,BROWSE,()->render(latest.page,"本页检查 "+latest.checked+" 部的最新视频 · "+latest.failed+" 部暂不可查 · 同步 "+CctvCatalog.stamp(System.currentTimeMillis()),key));}
    else ui(token,BROWSE,()->render(albumPage(data,query,start),categoryName()+" · 可浏览 "+data.items.size()+" 部 · 同步 "+CctvCatalog.stamp(data.fetchedAt),key));
   }else{VodCatalog.Page page=cat==3?VodCatalog.archive(query,start):VodCatalog.commons(query.isEmpty()?(cat==2?VodCatalog.CHINESE:VodCatalog.SERIALS):"filetype:video "+query,start);ui(token,BROWSE,()->render(page,categoryName()+" · 许可明确的开放作品 · 索引 "+page.total+" 条",key));}
  }catch(Exception e){if(Thread.currentThread().isInterrupted())return;String message=error(e);CctvCatalog.Snapshot saved=(cat<2||cat==5||cat==6)?savedCatalog(cat==5?"电影":cat==6?"动画片":"电视剧"):null;
   if(saved!=null)ui(token,BROWSE,()->{if(cat==1&&!items.isEmpty())status.setText("更新失败，保留已有结果（非实时）："+message);else render(albumPage(saved,query,start),"联网失败，显示缓存片目（非实时） · "+message,key);});
   else if(cat==2&&start==0&&query.isEmpty()){try{VodCatalog.Page savedPage=VodCatalog.parseCommons(read(getAssets().open("vod_chinese_seed.json")));ui(token,BROWSE,()->render(savedPage,"联网失败，显示真实片目快照 · 播放仍需网络",key));}catch(Exception ignored){ui(token,BROWSE,()->status.setText("加载失败："+message+" · 可按刷新重试"));}}
   else ui(token,BROWSE,()->status.setText("加载失败："+message+" · 留在本页，可刷新重试"));
  }});
 }
 String episodeCacheKey(VodCatalog.Item item){return "episodes_"+(item.albumId.isEmpty()?item.id:item.albumId).replaceAll("[^A-Za-z0-9_-]","_");}
 String encodeEpisodes(ArrayList<VodCatalog.Episode> list)throws Exception{JSONArray out=new JSONArray();for(VodCatalog.Episode ep:list){VodCatalog.Item i=ep.item;out.put(new JSONObject().put("id",i.id).put("title",i.title).put("url",i.page).put("guid",i.id).put("brief",i.description).put("image",i.poster).put("time",i.published).put("vip_flag",i.nonVip?"0":"unknown"));}return new JSONObject().put("data",new JSONObject().put("list",out)).toString();}
 void showDetails(String note){
  screen=DETAIL;LinearLayout root=base(selected.title);LinearLayout actions=TvUi.row(this);actions.setPadding(0,dp(10),0,dp(8));Button refresh=TvUi.button(this,"刷新选集"),latest=TvUi.button(this,"播放最新 / 末集"),source=TvUi.button(this,"来源与权限");refresh.setOnClickListener(v->loadDetails(selected,true));latest.setOnClickListener(v->{if(!episodes.isEmpty())playEpisode(episodes.size()-1);});source.setOnClickListener(v->sourceInfo(selected));for(Button b:new Button[]{refresh,latest,source})TvUi.gap(actions,b,-2);root.addView(actions);
  TextView summary=TvUi.text(this,selected.description,18);summary.setMaxLines(3);summary.setEllipsize(TextUtils.TruncateAt.END);root.addView(summary);status=TvUi.text(this,note,17);status.setPadding(0,dp(10),0,dp(8));root.addView(status);
  episodeList=new ListView(this);GradientDrawable episodeFocus=new GradientDrawable();episodeFocus.setColor(0x222169bc);episodeFocus.setStroke(dp(3),0xffa7d7ff);episodeFocus.setCornerRadius(dp(8));episodeList.setSelector(episodeFocus);episodeList.setDrawSelectorOnTop(true);episodeList.setDividerHeight(dp(5));episodeList.setAdapter(new BaseAdapter(){public int getCount(){return episodes.size();}public Object getItem(int p){return episodes.get(p);}public long getItemId(int p){return p;}public View getView(int p,View convert,android.view.ViewGroup parent){TextView t=TvUi.text(VodActivity.this,episodes.get(p).title+"\n"+(episodes.get(p).item.provider.startsWith("cctv")?episodes.get(p).item.access+" · "+episodes.get(p).item.published:episodes.get(p).item.license),20);t.setPadding(dp(18),dp(12),dp(18),dp(12));t.setMinHeight(dp(72));t.setMaxLines(3);t.setBackgroundColor(0xff19263b);return t;}});
  episodeList.setOnItemClickListener((a,v,p,id)->{if(p>=0&&p<episodes.size())playEpisode(p);});episodeList.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> a){}public void onItemSelected(AdapterView<?> a,View v,int p,long id){if(screen==DETAIL&&p>=0&&p<episodes.size())detailFocusId=episodes.get(p).item.id;}});root.addView(episodeList,new LinearLayout.LayoutParams(-1,0,1));if(episodes.isEmpty()){Button official=TvUi.button(this,"打开来源页面");official.setOnClickListener(v->{if(CctvCatalog.officialPage(selected.page))showOfficialWeb(selected.page);else openExternal(selected.page);});root.addView(official);}setContentView(root);if(!episodes.isEmpty()){int position=0;String remembered=detailFocusId.isEmpty()?getPreferences(0).getString("episode_"+selected.id,""):detailFocusId;for(int i=0;i<episodes.size();i++)if(episodes.get(i).item.id.equals(selected.id)||episodes.get(i).item.id.equals(remembered)){position=i;break;}episodeList.setSelection(position);episodeList.requestFocus();}else{root.setFocusableInTouchMode(true);root.requestFocus();}
 }
 void loadDetails(VodCatalog.Item item,boolean refreshing){
  stopRequest();selected=item;final int token=generation;if(!refreshing){episodes=new ArrayList<>();detailFocusId="";}showDetails(refreshing?"正在重新获取官方选集…":"正在获取片目与选集…");
  request=jobs.submit(()->{
   boolean official=item.provider.startsWith("cctv");File file=cache(episodeCacheKey(item));
   if(official&&episodes.isEmpty()&&file.exists())try{ArrayList<VodCatalog.Episode> saved=CctvCatalog.parseEpisodes(read(new FileInputStream(file)),item.albumId.isEmpty()?item.id:item.albumId);ui(token,DETAIL,()->{episodes=saved;showDetails("缓存选集 · 正在联网核验最新更新…");});}catch(Exception ignored){}
   try{ArrayList<VodCatalog.Episode> list=official?CctvCatalog.episodes(item):VodCatalog.details(item);if(Thread.currentThread().isInterrupted())return;if(official)try{write(file,encodeEpisodes(list));}catch(Exception ignored){}ui(token,DETAIL,()->{episodes=list;String last=list.get(list.size()-1).item.published;showDetails((official?"当前已上线 "+list.size()+" 个视频 · "+(item.declaredCount>0?"专辑标注 "+item.declaredCount+" 集 · ":"")+"最近发布 "+last:"开放媒体 · "+list.size()+" 个分集/视频")+" · 同步 "+CctvCatalog.stamp(System.currentTimeMillis()));});}
   catch(Exception e){if(Thread.currentThread().isInterrupted())return;String message=error(e);if(!official&&episodes.isEmpty()&&!item.streams.isEmpty())ui(token,DETAIL,()->{episodes=new ArrayList<>(Collections.singletonList(new VodCatalog.Episode(item.title,item,item.streams)));showDetails("片库更新失败，保留已知开放片目 · "+message);});else ui(token,DETAIL,()->showDetails((episodes.isEmpty()?"无法获取最新选集":"更新失败，显示缓存选集（非实时）")+"："+message));}
  });
 }
 void sourceInfo(VodCatalog.Item item){new AlertDialog.Builder(this).setTitle("来源与权限").setMessage(item.author+"\n"+item.license+"\n"+item.access+"\n"+item.licenseUrl+"\n"+item.page).setPositiveButton("查看来源",(d,w)->{if(CctvCatalog.officialPage(item.page))showOfficialWeb(item.page);else openExternal(item.page);}).setNegativeButton("关闭",null).show();}
 void playEpisode(int index){
  if(index<0||index>=episodes.size())return;stopRequest();releasePlayer();episodeIndex=index;streamIndex=0;VodCatalog.Episode ep=episodes.get(index);getPreferences(0).edit().putString("episode_"+selected.id,ep.item.id).apply();
  if(ep.item.provider.startsWith("cctv")){
   screen=DETAIL;showDetails("正在实时核验官方播放权限…");final int token=generation;request=jobs.submit(()->{try{ArrayList<VodCatalog.Stream> streams=CctvCatalog.resolve(ep.item);ui(token,DETAIL,()->{ep.streams.clear();ep.streams.addAll(streams);if(streams.isEmpty()){Toast.makeText(this,"此集使用官方页面观看，访问条件以官方提示为准",Toast.LENGTH_LONG).show();showOfficialWeb(ep.item.page);}else playStream(0,resumePosition(ep));});}catch(Exception e){String message=error(e);ui(token,DETAIL,()->new AlertDialog.Builder(this).setTitle("暂未取得应用内播放授权").setMessage(message).setPositiveButton("官方页面观看",(d,w)->showOfficialWeb(ep.item.page)).setNegativeButton("留在选集",null).show());}});
  }else if(!ep.streams.isEmpty())playStream(0,resumePosition(ep));
 }
 String progressKey(VodCatalog.Episode ep){return "resume_"+ep.item.provider+"_"+ep.item.id+"_"+ep.title.hashCode();}
 long resumePosition(VodCatalog.Episode ep){return getPreferences(0).getLong(progressKey(ep),0);}
 void releasePlayer(){handler.removeCallbacks(hideBar);playGeneration++;if(player!=null){if(episodeIndex>=0&&episodeIndex<episodes.size()){long position=player.getCurrentPosition(),duration=player.getDuration();getPreferences(0).edit().putLong(progressKey(episodes.get(episodeIndex)),position>30000&&(duration<=0||position<duration-15000)?position:0).apply();}player.release();player=null;}playerView=null;}
 void showPlayerBar(){if(playerBar!=null){playerBar.setVisibility(View.VISIBLE);handler.removeCallbacks(hideBar);handler.postDelayed(hideBar,7000);}}
 void playStream(int index,long position){
  rememberTitle();VodCatalog.Episode ep=episodes.get(episodeIndex);if(index<0||index>=ep.streams.size())return;releasePlayer();streamIndex=index;screen=PLAYER;final int token=++playGeneration;VodCatalog.Stream stream=ep.streams.get(index);
  playerRoot=new FrameLayout(this);playerRoot.setBackgroundColor(0xff000000);playerView=new PlayerView(this);playerView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FIT);playerView.setControllerShowTimeoutMs(5000);playerView.setUseController(true);playerRoot.addView(playerView,new FrameLayout.LayoutParams(-1,-1));
  playerBar=TvUi.row(this);playerBar.setPadding(dp(24),dp(18),dp(24),dp(8));playerBar.setBackgroundColor(0xcc0b1422);Button back=TvUi.button(this,"‹ 选集"),previous=TvUi.button(this,"上一集"),choose=TvUi.button(this,"选集"),nextButton=TvUi.button(this,"下一集"),quality=TvUi.button(this,"格式 / 画质");
  back.setOnClickListener(v->leavePlayer());previous.setOnClickListener(v->{if(episodeIndex>0)playEpisode(episodeIndex-1);});nextButton.setOnClickListener(v->{if(episodeIndex+1<episodes.size())playEpisode(episodeIndex+1);});choose.setOnClickListener(v->chooseEpisode());quality.setOnClickListener(v->{String[] labels=new String[ep.streams.size()];for(int i=0;i<labels.length;i++)labels[i]=ep.streams.get(i).label;new AlertDialog.Builder(this).setTitle("兼容格式 / 画质").setSingleChoiceItems(labels,streamIndex,(d,w)->{long pos=player==null?0:player.getCurrentPosition();d.dismiss();playStream(w,pos);}).setNegativeButton("关闭",null).show();});for(Button button:new Button[]{back,previous,choose,nextButton,quality})TvUi.gap(playerBar,button,-2);playerRoot.addView(playerBar,new FrameLayout.LayoutParams(-1,-2,Gravity.TOP));setContentView(playerRoot);
  DefaultHttpDataSource.Factory http=new DefaultHttpDataSource.Factory().setUserAgent(VodCatalog.UA).setConnectTimeoutMs(8000).setReadTimeoutMs(15000);
  player=new ExoPlayer.Builder(this).setRenderersFactory(new DefaultRenderersFactory(this).setEnableDecoderFallback(true)).setMediaSourceFactory(new com.google.android.exoplayer2.source.DefaultMediaSourceFactory(new DefaultDataSource.Factory(this,http))).build();playerView.setPlayer(player);
  player.addListener(new Player.Listener(){public void onPlayerError(PlaybackException failure){if(token!=playGeneration||screen!=PLAYER)return;if(!ep.item.provider.startsWith("cctv")&&streamIndex+1<Math.min(ep.streams.size(),4)){long pos=player.getCurrentPosition();handler.post(()->{if(token==playGeneration&&screen==PLAYER)playStream(streamIndex+1,pos);});}else playerError(ep,failure.getErrorCodeName(),token);}public void onPlaybackStateChanged(int state){if(token!=playGeneration)return;if(state==Player.STATE_ENDED){showPlayerBar();Toast.makeText(VodActivity.this,"本集结束，可选择下一集",Toast.LENGTH_LONG).show();}}});
  player.setMediaItem(new MediaItem.Builder().setUri(stream.url).setMimeType(stream.mime).setMediaMetadata(new MediaMetadata.Builder().setTitle(ep.title).build()).build());if(position>0)player.seekTo(position);player.prepare();player.play();playerView.requestFocus();showPlayerBar();
 }
 void playerError(VodCatalog.Episode ep,String message,int token){new AlertDialog.Builder(this).setTitle("暂时无法播放").setMessage(message+"\n可重试；官方视频也可使用原页面观看。电视支持的编码可能不同。").setPositiveButton("重试本集",(d,w)->{if(token==playGeneration){if(ep.item.provider.startsWith("cctv")){leavePlayer();playEpisode(episodeIndex);}else playStream(streamIndex,resumePosition(ep));}}).setNeutralButton("查看来源",(d,w)->{releasePlayer();if(CctvCatalog.officialPage(ep.item.page))showOfficialWeb(ep.item.page);else{showDetails("可在来源页面核对片目与许可");openExternal(ep.item.page);}}).setNegativeButton("返回选集",(d,w)->leavePlayer()).show();}
 void chooseEpisode(){String[] labels=new String[episodes.size()];for(int i=0;i<labels.length;i++)labels[i]=episodes.get(i).title;new AlertDialog.Builder(this).setTitle("选择分集").setSingleChoiceItems(labels,episodeIndex,(d,w)->{d.dismiss();playEpisode(w);}).setNegativeButton("关闭",null).show();}
 void leavePlayer(){releasePlayer();showDetails("选集保留 · 重新打开剧目或点刷新获取最新集数");}
 void showOfficialWeb(String url){
  if(!CctvCatalog.officialPage(url)){Toast.makeText(this,"只能在内置页面打开央视官方 HTTPS 地址",Toast.LENGTH_LONG).show();return;}stopRequest();releasePlayer();destroyWeb();screen=WEB;LinearLayout root=base("央视官方页面观看");LinearLayout controls=TvUi.row(this);Button episodesButton=TvUi.button(this,"返回选集"),external=TvUi.button(this,"外部浏览器打开");episodesButton.setOnClickListener(v->{destroyWeb();showDetails("已返回选集");});external.setOnClickListener(v->openExternal(url));TvUi.gap(controls,episodesButton,-2);controls.addView(external);root.addView(controls);TextView note=TvUi.text(this,"官方页面与访问条件保持原样；如电视网页不支持播放，可外部打开。",16);note.setPadding(0,dp(8),0,dp(8));root.addView(note);
  web=new WebView(this);web.getSettings().setJavaScriptEnabled(true);web.getSettings().setDomStorageEnabled(true);web.getSettings().setMediaPlaybackRequiresUserGesture(true);web.getSettings().setAllowFileAccess(false);web.getSettings().setAllowContentAccess(false);
  web.setWebViewClient(new WebViewClient(){@Override public boolean shouldOverrideUrlLoading(WebView view,String address){if(CctvCatalog.officialPage(address))return false;Toast.makeText(VodActivity.this,"此跳转需使用外部浏览器或官方客户端",Toast.LENGTH_SHORT).show();return true;}});
  web.setWebChromeClient(new WebChromeClient(){@Override public void onShowCustomView(View view,CustomViewCallback callback){if(fullWeb!=null){callback.onCustomViewHidden();return;}fullWeb=view;fullCallback=callback;addContentView(view,new FrameLayout.LayoutParams(-1,-1));}@Override public void onHideCustomView(){hideFullWeb();}});
  root.addView(web,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);web.loadUrl(url);web.requestFocus();
 }
 void hideFullWeb(){if(fullWeb!=null){android.view.ViewGroup parent=(android.view.ViewGroup)fullWeb.getParent();if(parent!=null)parent.removeView(fullWeb);fullWeb=null;if(fullCallback!=null)fullCallback.onCustomViewHidden();fullCallback=null;}}
 void destroyWeb(){hideFullWeb();if(web!=null){web.stopLoading();web.onPause();web.destroy();web=null;}}
 void openExternal(String url){try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}catch(Exception e){Toast.makeText(this,"电视没有可用浏览器",Toast.LENGTH_LONG).show();}}
 void navigateBack(){if(fullWeb!=null){hideFullWeb();return;}if(screen==PLAYER){leavePlayer();return;}if(screen==WEB){destroyWeb();if(selected!=null)showDetails("已返回选集");else loadBrowse(false);return;}if(screen==DETAIL){stopRequest();autoFocus=false;loadBrowse(false);return;}finish();}
 @Override public void onBackPressed(){navigateBack();}
 @Override public boolean dispatchKeyEvent(KeyEvent event){if(entryConfirm!=null&&RemoteEntryGuard.confirm(event.getKeyCode())&&entryConfirm.consume(event.getAction(),event.getRepeatCount(),event.getDownTime(),SystemClock.uptimeMillis()))return true;if(screen==PLAYER&&event.getAction()==KeyEvent.ACTION_DOWN){if(event.getKeyCode()==KeyEvent.KEYCODE_MENU){showPlayerBar();playerBar.getChildAt(0).requestFocus();return true;}showPlayerBar();}return super.dispatchKeyEvent(event);}
 @Override protected void onPause(){super.onPause();handler.removeCallbacks(poll);if(player!=null){resumePlayback=player.getPlayWhenReady();player.pause();}if(web!=null)web.onPause();}
 @Override protected void onResume(){super.onResume();if(firstResume)firstResume=false;else if(screen==BROWSE&&(category<2||category>=5&&category<=7))loadBrowse(true);if(player!=null&&resumePlayback)player.play();if(web!=null)web.onResume();schedulePoll();}
 @Override protected void onDestroy(){closed=true;stopRequest();handler.removeCallbacksAndMessages(null);releasePlayer();destroyWeb();jobs.shutdownNow();images.shutdownNow();covers.evictAll();super.onDestroy();}
 final class Holder {ImageView image;TextView title,meta;}
 final class GridAdapter extends BaseAdapter {
  public int getCount(){return items.size();}public Object getItem(int p){return items.get(p);}public long getItemId(int p){return p;}
  public View getView(int p,View recycled,android.view.ViewGroup parent){Holder h;LinearLayout card;if(recycled instanceof LinearLayout){card=(LinearLayout)recycled;h=(Holder)card.getTag();}else{card=TvUi.column(VodActivity.this);card.setPadding(dp(9),dp(9),dp(9),dp(9));GradientDrawable bg=new GradientDrawable();bg.setColor(0xff19263b);bg.setCornerRadius(dp(10));card.setBackground(bg);h=new Holder();h.image=new ImageView(VodActivity.this);h.image.setScaleType(ImageView.ScaleType.CENTER_CROP);h.image.setBackgroundColor(0xff101c2c);card.addView(h.image,new LinearLayout.LayoutParams(-1,dp(108)));h.title=TvUi.text(VodActivity.this,"",20);h.title.setMaxLines(2);h.title.setEllipsize(TextUtils.TruncateAt.END);h.title.setMinHeight(dp(52));card.addView(h.title);h.meta=TvUi.text(VodActivity.this,"",15);h.meta.setMaxLines(2);h.meta.setEllipsize(TextUtils.TruncateAt.END);h.meta.setMinHeight(dp(38));card.addView(h.meta);card.setTag(h);}
   VodCatalog.Item item=items.get(p);h.title.setText(item.title);h.meta.setText(item.provider.startsWith("cctv")?(item.provider.equals("cctv")?item.mediaType+" · "+item.published+" · 标注 "+item.declaredCount+" 集":item.published+" · "+item.access):item.license+" · "+item.year);h.image.setImageDrawable(null);h.image.setTag(item.poster);loadCover(item.poster,h.image);return card;
  }
 }
 void loadCover(String url,ImageView image){if(!url.startsWith("https://"))return;Bitmap old=covers.get(url);if(old!=null){image.setImageBitmap(old);return;}images.execute(()->{HttpURLConnection conn=null;try{if(closed)return;conn=(HttpURLConnection)new URL(url).openConnection();conn.setConnectTimeout(6000);conn.setReadTimeout(6000);conn.setRequestProperty("User-Agent",VodCatalog.UA);try(InputStream in=conn.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1){out.write(b,0,n);if(out.size()>2*1024*1024)return;}Bitmap bitmap=PosterDecoder.decode(out.toByteArray());if(bitmap==null)return;covers.put(url,bitmap);handler.post(()->{if(!closed&&url.equals(image.getTag()))image.setImageBitmap(bitmap);});}}catch(OutOfMemoryError lowMemory){covers.evictAll();}catch(Exception ignored){}finally{if(conn!=null)conn.disconnect();}});}
}
