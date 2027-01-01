package com.skylivetv.app;

import org.json.*;
import java.io.*;
import java.net.URI;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;

/** Public official catalog; playback is resolved afresh and respects all access flags. */
final class CctvCatalog {
 static final String ALBUMS="https://api.cntv.cn/list/getVideoAlbumList?serviceId=tvcctv&mode=2&sort=desc&fc=%E7%94%B5%E8%A7%86%E5%89%A7&n=100&p=";
 static final String EPISODES="https://api.cntv.cn/NewVideo/getVideoListByAlbumIdNew?serviceId=tvcctv&mode=0";
 static final class Snapshot {final String raw;final ArrayList<VodCatalog.Item> items;final int total,received;final long fetchedAt;Snapshot(String r,ArrayList<VodCatalog.Item> i,int t,int n,long f){raw=r;items=i;total=t;received=n;fetchedAt=f;}}
 static final class Latest {final VodCatalog.Page page=new VodCatalog.Page();int checked,failed;}
 static JSONObject data(String json)throws Exception{JSONObject root=new JSONObject(json),data=root.optJSONObject("data");if(data==null)throw new IOException("央视未返回可用目录："+root.optString("msg","服务暂不可用"));return data;}
 static boolean officialPage(String url){try{URI u=new URI(url);String h=u.getHost();return "https".equalsIgnoreCase(u.getScheme())&&h!=null&&(h.equals("cctv.com")||h.endsWith(".cctv.com")||h.equals("cntv.cn")||h.endsWith(".cntv.cn"));}catch(Exception e){return false;}}
 static String stamp(long ms){SimpleDateFormat f=new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.CHINA);f.setTimeZone(TimeZone.getTimeZone("Asia/Shanghai"));return ms<=0?"":f.format(new Date(ms));}
 static String normal(String s){return s.toLowerCase(Locale.US).replaceAll("[\\s\\p{Punct}《》〈〉「」『』]","");}
 static ArrayList<VodCatalog.Item> filter(List<VodCatalog.Item> items,String words){ArrayList<VodCatalog.Item> out=new ArrayList<>();String q=normal(words);for(VodCatalog.Item item:items)if(q.isEmpty()||normal(item.title).contains(q))out.add(item);return out;}
 static Snapshot parseAlbums(String json)throws Exception{return parseAlbums(json,"电视剧");}
 static Snapshot parseAlbums(String json,String kind)throws Exception{
  JSONObject root=new JSONObject(json),d=data(json);JSONArray list=d.optJSONArray("list");if(list==null)throw new IOException("央视目录格式变化");LinkedHashMap<String,VodCatalog.Item> unique=new LinkedHashMap<>();
  for(int i=0;i<list.length();i++){JSONObject v=list.getJSONObject(i);if(!v.optString("fc").equals(kind))continue;
   String area=v.optString("area");if(kind.equals("电视剧")&&!area.isEmpty()&&!area.contains("内地")&&!area.contains("大陆")&&!area.contains("中国")&&!area.contains("香港")&&!area.contains("台湾"))continue;
   if(kind.equals("电影")&&v.optString("title").matches(".*(电影节|颁奖|预告|影讯|片花|首映|幕后|访谈).*"))continue;
   String id=v.optString("id"),url=v.optString("url");if(!id.matches("[A-Za-z0-9]+")||!officialPage(url))continue;
   VodCatalog.Item item=new VodCatalog.Item("cctv",id,VodCatalog.plain(v.optString("title")));item.mediaType=kind;item.albumId=id;item.page=url;item.poster=v.optString("image");item.description=VodCatalog.plain(v.optString("brief"));item.author="央视网 · "+area;item.license="官方"+kind+" · 播放权限实时核验";item.declaredCount=v.optInt("count");item.published=stamp(v.optLong("focus_date"));item.access="专辑标注 "+item.declaredCount+" 集 · 打开获取当前上线集数";unique.put(id,item);
  }
  return new Snapshot(json,new ArrayList<>(unique.values()),d.optInt("total",list.length()),list.length(),root.optLong("fetched_at",0));
 }
 static String fetchAlbums()throws Exception{return fetchAlbums("电视剧");}
 static String fetchAlbums(String kind)throws Exception{
  String endpoint="https://api.cntv.cn/list/getVideoAlbumList?serviceId=tvcctv&mode=2&sort=desc&fc="+VodCatalog.enc(kind)+"&n=100&p=";
  JSONObject first=data(VodCatalog.get(endpoint+1));int total=first.optInt("total"),pages=Math.min(30,(total+99)/100);JSONArray all=new JSONArray(),head=first.getJSONArray("list");for(int i=0;i<head.length();i++)all.put(head.get(i));
  ExecutorService pool=Executors.newFixedThreadPool(4);ArrayList<Future<JSONArray>> jobs=new ArrayList<>();
  try{for(int page=2;page<=pages;page++){final int n=page;jobs.add(pool.submit(()->data(VodCatalog.get(endpoint+n)).getJSONArray("list")));}
   for(Future<JSONArray> job:jobs){if(Thread.currentThread().isInterrupted())throw new InterruptedException();JSONArray records=job.get(25,TimeUnit.SECONDS);for(int i=0;i<records.length();i++)all.put(records.get(i));}
  }finally{pool.shutdownNow();}
  return new JSONObject().put("fetched_at",System.currentTimeMillis()).put("data",new JSONObject().put("total",total).put("list",all)).toString();
 }
 static ArrayList<VodCatalog.Item> searchAcross(String words,Snapshot... catalogs){LinkedHashMap<String,VodCatalog.Item> unique=new LinkedHashMap<>();for(Snapshot s:catalogs)if(s!=null)for(VodCatalog.Item i:filter(s.items,words))unique.put(i.provider+":"+i.id,i);return new ArrayList<>(unique.values());}
 static VodCatalog.Item episode(JSONObject v,String albumId){
  String url=v.optString("url");if(!officialPage(url))return null;
  String guid=v.optString("guid");VodCatalog.Item item=new VodCatalog.Item("cctv-episode",guid.matches("[0-9a-fA-F]{32}")?guid:v.optString("id"),VodCatalog.plain(v.optString("title")));
  item.albumId=albumId;item.page=url;item.poster=v.optString("image");item.description=VodCatalog.plain(v.optString("brief"));item.published=v.optString("time",v.optString("focus_date"));item.nonVip=v.optString("vip_flag").equals("0");item.license="央视官方 · 不再分发";item.author="央视网";item.access=item.nonVip?"官方标记非 VIP · 实时核验播放权限":"官方页面观看 · 可能存在访问条件";return item;
 }
 static ArrayList<VodCatalog.Episode> parseEpisodes(String json,String albumId)throws Exception{
  JSONObject d=data(json);JSONArray list=d.optJSONArray("list");if(list==null)throw new IOException("未返回剧集列表");LinkedHashMap<String,VodCatalog.Episode> episodes=new LinkedHashMap<>();
  for(int i=0;i<list.length();i++){VodCatalog.Item item=episode(list.getJSONObject(i),albumId);if(item!=null)episodes.put(item.id,new VodCatalog.Episode(item.title,item,Collections.emptyList()));}
  return new ArrayList<>(episodes.values());
 }
 static ArrayList<VodCatalog.Episode> episodes(VodCatalog.Item album)throws Exception{
  String id=album.albumId.isEmpty()?album.id:album.albumId;String base=episodeEndpoint(album.mediaType)+"&sort=asc&n=100&id="+VodCatalog.enc(id)+"&p=";
  String first=VodCatalog.get(base+1);ArrayList<VodCatalog.Episode> result=parseEpisodes(first,id);int pages=Math.min(20,(data(first).optInt("total")+99)/100);
  HashSet<String> ids=new HashSet<>();for(VodCatalog.Episode ep:result)ids.add(ep.item.id);
  for(int page=2;page<=pages;page++){if(Thread.currentThread().isInterrupted())throw new InterruptedException();for(VodCatalog.Episode ep:parseEpisodes(VodCatalog.get(base+page),id))if(ids.add(ep.item.id))result.add(ep);}
  if(result.isEmpty())throw new IOException("官方暂无已上线剧集，可打开官方专辑页");return result;
 }
 static String episodeEndpoint(String kind){return EPISODES.replace("mode=0",kind.equals("电影")||kind.equals("动画片")?"mode=2":"mode=0");}
 static Latest latest(List<VodCatalog.Item> albums,int offset)throws Exception{
  Latest result=new Latest();int end=Math.min(albums.size(),offset+24);if(end<albums.size())result.page.next=end;result.page.total=albums.size();ExecutorService pool=Executors.newFixedThreadPool(4);ArrayList<Future<VodCatalog.Item>> jobs=new ArrayList<>();
  HashSet<String> seen=new HashSet<>();try{for(int i=offset;i<end;i++){final VodCatalog.Item album=albums.get(i);jobs.add(pool.submit(()->{
    String raw=VodCatalog.get(EPISODES+"&sort=desc&n=1&p=1&id="+VodCatalog.enc(album.id));JSONArray list=data(raw).optJSONArray("list");return list==null||list.length()==0?null:episode(list.getJSONObject(0),album.id);
   }));}
   for(Future<VodCatalog.Item> job:jobs){try{VodCatalog.Item item=job.get(25,TimeUnit.SECONDS);result.checked++;if(item!=null&&seen.add(item.id))result.page.items.add(item);}catch(ExecutionException|TimeoutException e){result.failed++;}}
  }finally{pool.shutdownNow();}
  if(result.page.items.isEmpty()&&result.failed>0)throw new IOException("本页最新更新接口暂不可用，保留缓存供浏览");
  Collections.sort(result.page.items,(a,b)->b.published.compareTo(a.published));return result;
 }
 static ArrayList<VodCatalog.Stream> parsePlayback(String json,boolean nonVip)throws Exception{
  JSONObject r=new JSONObject(json);ArrayList<VodCatalog.Stream> streams=new ArrayList<>();
  if(!nonVip||!r.optString("ack").equals("yes")||!r.optString("public").equals("1")||!r.optString("play").equals("1")||!r.optString("is_preview").equals("0")||!r.optString("is_invalid_copyright").equals("0")||!r.optString("is_protected").equals("0")||r.optString("embed").equals("0"))return streams;
  String url=r.optString("hls_url");if(url.startsWith("https://"))streams.add(new VodCatalog.Stream(url,"央视公开 HLS · 实时获取","application/x-mpegURL",5000));return streams;
 }
 static ArrayList<VodCatalog.Stream> resolve(VodCatalog.Item episode)throws Exception{
  if(!episode.nonVip||!episode.id.matches("[0-9a-fA-F]{32}"))return new ArrayList<>();
  return parsePlayback(VodCatalog.get("https://vdn.apps.cntv.cn/api/getHttpVideoInfo.do?pid="+episode.id),episode.nonVip);
 }
}
