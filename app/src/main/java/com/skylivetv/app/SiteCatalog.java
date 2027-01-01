package com.skylivetv.app;

import java.io.IOException;
import java.net.URI;
import java.util.*;
import java.util.regex.*;
import org.jsoup.Jsoup;
import org.jsoup.nodes.*;
import org.json.*;

/** User-authorized public catalog and plain free playback configuration. Never evaluates scripts. */
final class SiteCatalog {
 static final String ORIGIN="https://m.hdhjgc.cn";
 static final class Page {final VodCatalog.Page page=new VodCatalog.Page();String next="";}
 static String page(String base,String link){try{URI u=new URI(base).resolve(link);return "https".equalsIgnoreCase(u.getScheme())&&"m.hdhjgc.cn".equalsIgnoreCase(u.getHost())&&u.getUserInfo()==null&&(u.getPort()==-1||u.getPort()==443)?u.toString():"";}catch(Exception e){return "";}}
 static boolean allowed(String url){return url!=null&&url.startsWith("https://")&&!page(ORIGIN,url).isEmpty();}
 static String type(int category){return ORIGIN+"/vodtype/"+(category==5?1:category==6?4:2)+".html";}
 static String search(String words)throws Exception{return ORIGIN+"/vodsearch/-------------.html?wd="+VodCatalog.enc(words);}
 static boolean publicMedia(String url){
  try{
   URI u=new URI(url);
   if(!"https".equalsIgnoreCase(u.getScheme())||u.getUserInfo()!=null||
      (u.getPort()!=-1&&u.getPort()!=443)||u.getHost()==null)return false;
   String host=u.getHost().toLowerCase(Locale.US);
   // The site's CDN can rotate between episodes and between HLS levels.
   return host.matches("[a-z0-9.-]+\\.[a-z]{2,63}")&&
     !host.matches(".*\\.(localhost|local|internal|invalid|example|test|onion)")&&
     u.getPath().toLowerCase(Locale.US).endsWith(".m3u8");
  }catch(Exception invalid){return false;}
 }
 static String parsePlayback(String html,String episodeId)throws Exception{
  for(Element script:Jsoup.parse(html).select("script:not([src])")){String text=script.data().trim();Matcher start=Pattern.compile("^var\\s+player_[A-Za-z0-9_]+\\s*=\\s*").matcher(text);if(!start.find())continue;
   JSONObject p=new JSONObject(text.substring(start.end()).replaceFirst(";\\s*$",""));if(p.optInt("encrypt",-1)!=0||p.optInt("points",-1)!=0||p.optInt("trysee",-1)!=0)throw new IOException("此线路未提供公开免费完整播放配置，请更换线路");
   if(!(p.optString("id")+"-"+p.optString("sid")+"-"+p.optString("nid")).equals(episodeId))throw new IOException("播放配置与当前选集不匹配");String url=p.optString("url");if(!publicMedia(url))throw new IOException("未获取到有效的 HTTPS 播放清单地址");return url;
  }throw new IOException("原站未返回可直接使用的公开播放配置");
 }
 static String nextPlaylist(String text,String base)throws Exception{
  if(!text.trim().startsWith("#EXTM3U"))throw new IOException("线路未返回 HLS 清单");
  for(String line:text.split("\\r?\\n")){String v=line.trim();if(v.startsWith("#EXT-X-SESSION-KEY")||v.startsWith("#EXT-X-KEY")&&!v.matches(".*METHOD=NONE(?:,.*)?"))throw new IOException("此线路含加密标识，不自动接入");}
  if(!text.contains("#EXT-X-STREAM-INF"))return "";for(String line:text.split("\\r?\\n")){String v=line.trim();if(!v.isEmpty()&&!v.startsWith("#")){String next=new URI(base).resolve(v).toString();if(!publicMedia(next))throw new IOException("分级播放清单地址无效");return next;}}throw new IOException("播放清单中缺少可用画质");
 }
 static ArrayList<VodCatalog.Stream> resolve(VodCatalog.Item episode)throws Exception{
  if(!episode.provider.equals("qiyou-episode")||!allowed(episode.page))throw new IOException("只能加载奇优影院当前选集");String url=parsePlayback(VodCatalog.get(episode.page),episode.id);
  for(int depth=0;depth<4;depth++){if(Thread.currentThread().isInterrupted())throw new InterruptedException();String[] resolved=new String[1];String manifest=VodCatalog.getMedia(url,resolved);url=resolved[0];String next=nextPlaylist(manifest,url);if(next.isEmpty())return new ArrayList<>(Collections.singletonList(new VodCatalog.Stream(url,"原生 HLS · 公开线路","application/x-mpegURL",5000)));url=next;}throw new IOException("播放清单跳转过多");
 }
 static String encode(Page data,String url)throws Exception{JSONArray list=new JSONArray();for(VodCatalog.Item i:data.page.items)list.put(new JSONObject().put("id",i.id).put("title",i.title).put("page",i.page).put("poster",i.poster).put("access",i.access));return new JSONObject().put("url",url).put("fetched_at",System.currentTimeMillis()).put("next",data.next).put("items",list).toString();}
 static Page decode(String json,String url)throws Exception{JSONObject root=new JSONObject(json);if(!root.getString("url").equals(url)||!allowed(url))throw new IOException("片目缓存地址不匹配");Page out=new Page();JSONArray list=root.getJSONArray("items");for(int n=0;n<list.length();n++){JSONObject o=list.getJSONObject(n);String target=page(url,o.optString("page")),id=id(target,"/voddetail/([0-9]+)\\.html");if(id.isEmpty())continue;VodCatalog.Item i=new VodCatalog.Item("qiyou",id,o.optString("title"));i.page=target;i.albumId=id;i.poster=o.optString("poster");i.access=o.optString("access");i.author="奇优影院 · 用户站点";i.license="原站正常观看 · 不复制影片";out.page.items.add(i);}out.next=page(url,root.optString("next"));if(root.optString("next").isEmpty())out.next="";return out;}
 static String id(String url,String pattern){try{Matcher m=Pattern.compile(pattern).matcher(new URI(url).getPath());return m.matches()?m.group(1):"";}catch(Exception e){return "";}}
 static Document document(String html,String url)throws Exception{if(html.contains("_antispider")||html.contains("请开启浏览器 Cookie"))throw new IOException("原站要求浏览器验证，需站方提供可调用的搜索接口");Document d=Jsoup.parse(html,url);if(d.selectFirst(".macplus-vodlist, .macplus-vodlist__rank, .macplus-content__playlist, .macplus-content__thumb") == null)throw new IOException("原站页面格式变化或暂不可用");return d;}
 static Page parsePage(String html,String url)throws Exception{
  Document d=document(html,url);Page out=new Page();LinkedHashMap<String,VodCatalog.Item> unique=new LinkedHashMap<>();
  for(Element a:d.select("a.macplus-vodlist__thumb[href], .macplus-vodlist__rank a[href]")){String target=page(url,a.attr("href")),id=id(target,"/voddetail/([0-9]+)\\.html");if(id.isEmpty())continue;String title=a.attr("title").trim();if(title.isEmpty())title=a.ownText().trim();if(title.isEmpty())continue;VodCatalog.Item i=new VodCatalog.Item("qiyou",id,title);i.page=target;i.albumId=id;i.author="奇优影院 · 用户站点";i.license="原站正常观看 · 不复制影片";i.access=a.select(".pic-text, .text-muted").text();String image=a.attr("data-original");if(image.isEmpty()){Element img=a.selectFirst("img");if(img!=null)image=img.hasAttr("data-original")?img.attr("data-original"):img.attr("src");}try{String poster=image.isEmpty()?"":new URI(url).resolve(image).toString();if(poster.startsWith("https://"))i.poster=poster;}catch(Exception ignored){}VodCatalog.Item old=unique.get(id);if(old==null)unique.put(id,i);else{if(old.access.isEmpty())old.access=i.access;if(old.poster.isEmpty())old.poster=i.poster;}}
  out.page.items.addAll(unique.values());for(Element a:d.select("a.page_link[href], .macplus-page a[href]"))if(a.text().contains("下一页")||a.attr("title").equals("下一页")){String next=page(url,a.attr("href"));if(!next.equals(url))out.next=next;break;}return out;
 }
 static ArrayList<VodCatalog.Episode> parseEpisodes(String html,VodCatalog.Item album)throws Exception{
  if(!album.id.matches("[0-9]+"))throw new IOException("原站片目编号无效");
  Document d=document(html,album.page);LinkedHashMap<String,VodCatalog.Episode> unique=new LinkedHashMap<>();
  for(Element list:d.select("ul.macplus-content__playlist[id]")){String label="原站线路";for(Element tab:d.select("#playTab a[href]"))if(tab.attr("href").equals("#"+list.id())){label=tab.text();break;}
   for(Element a:list.select("a[href]")){String target=page(album.page,a.attr("href")),id=id(target,"/vodplay/("+album.id+"-[0-9]+-[0-9]+)\\.html");if(id.isEmpty())continue;VodCatalog.Item ep=new VodCatalog.Item("qiyou-episode",id,a.text());ep.albumId=album.id;ep.page=target;ep.author=album.author;ep.license=album.license;ep.access="播放线路 · "+label;if(!unique.containsKey(id))unique.put(id,new VodCatalog.Episode(label+" · "+a.text(),ep,Collections.emptyList()));}
  }if(unique.isEmpty())throw new IOException("原站暂无公开选集，可打开原站详情页");return new ArrayList<>(unique.values());
 }
}
