package com.skylivetv.app;

import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class CctvCatalogTest {
 @Test public void genresAndGlobalSearchUseMatchingRealCatalogs()throws Exception{
  assertTrue(CctvCatalog.episodeEndpoint("动画片").contains("mode=2"));assertTrue(CctvCatalog.episodeEndpoint("电影").contains("mode=2"));assertTrue(CctvCatalog.episodeEndpoint("电视剧").contains("mode=0"));
  String movie=new JSONObject().put("data",new JSONObject().put("list",new JSONArray().put(album("VIDAM","电影《守龙者》","电影","内地（大陆）")).put(album("VIDAE","北京电影节","电影","")).put(album("VIDAX","错误类别","动画片","中国")))).toString();
  String anime=new JSONObject().put("data",new JSONObject().put("list",new JSONArray().put(album("VIDAA","《海底小纵队》","动画片","英国")))).toString();
  CctvCatalog.Snapshot m=CctvCatalog.parseAlbums(movie,"电影"),a=CctvCatalog.parseAlbums(anime,"动画片");assertEquals(1,m.items.size());assertEquals("电影",m.items.get(0).mediaType);assertEquals(1,a.items.size());assertEquals("动画片",a.items.get(0).mediaType);
  assertEquals(2,CctvCatalog.searchAcross("",m,a,m).size());assertEquals(1,CctvCatalog.searchAcross("海底",m,a).size());assertTrue(CctvCatalog.searchAcross("不存在",m,a).isEmpty());
 }
 JSONObject album(String id,String title,String category,String area)throws Exception{return new JSONObject().put("id",id).put("title",title).put("fc",category).put("area",area).put("count","34").put("url","https://tv.cctv.com/2026/12/14/"+id+".shtml");}
 @Test public void nativeSearchUsesEntireDeduplicatedDramaCatalog()throws Exception{
  JSONArray list=new JSONArray().put(album("VIDA1","《家在澳门》","电视剧","内地（大陆）")).put(album("VIDA1","《家在澳门》","电视剧","内地（大陆）")).put(album("VIDA2","动画","动画片","内地（大陆）")).put(album("VIDA3","Foreign drama","电视剧","美国"));
  String raw=new JSONObject().put("data",new JSONObject().put("total",4).put("list",list)).toString();CctvCatalog.Snapshot result=CctvCatalog.parseAlbums(raw);
  assertEquals(1,result.items.size());assertEquals(4,result.total);assertEquals(1,CctvCatalog.filter(result.items,"家在澳门").size());assertEquals(0,CctvCatalog.filter(result.items,"不存在的剧名").size());assertEquals(34,result.items.get(0).declaredCount);
 }
 @Test public void availableEpisodesAreNotMistakenForPlannedCount()throws Exception{
  JSONObject episode=new JSONObject().put("id","VIDE1").put("guid","0123456789abcdef0123456789abcdef").put("title","第1集").put("vip_flag","0").put("url","https://tv.cctv.com/2026/12/15/VIDE1.shtml");
  String raw=new JSONObject().put("data",new JSONObject().put("total",1).put("list",new JSONArray().put(episode).put(episode))).toString();
  java.util.ArrayList<VodCatalog.Episode> list=CctvCatalog.parseEpisodes(raw,"VIDA1");assertEquals(1,list.size());assertTrue(list.get(0).item.nonVip);assertEquals("VIDA1",list.get(0).item.albumId);
 }
 JSONObject permission()throws Exception{return new JSONObject().put("ack","yes").put("public","1").put("play","1").put("is_preview","0").put("is_invalid_copyright","0").put("is_protected","0").put("hls_url","https://example.com/official.m3u8");}
 @Test public void protectedVipAndPreviewVideosNeverBecomeNativeFreeStreams()throws Exception{
  assertEquals(1,CctvCatalog.parsePlayback(permission().toString(),true).size());assertTrue(CctvCatalog.parsePlayback(permission().toString(),false).isEmpty());
  for(String flag:new String[]{"is_preview","is_invalid_copyright","is_protected"})assertTrue(CctvCatalog.parsePlayback(permission().put(flag,"1").toString(),true).isEmpty());
  assertTrue(CctvCatalog.parsePlayback(permission().put("public","0").toString(),true).isEmpty());assertTrue(CctvCatalog.parsePlayback("{}",true).isEmpty());
  assertTrue(CctvCatalog.parsePlayback(permission().put("embed","0").toString(),true).isEmpty());
 }
 @Test public void officialWebFallbackRejectsNonOfficialAndInsecurePages(){
  assertTrue(CctvCatalog.officialPage("https://tv.cctv.com/2026/video.shtml"));assertFalse(CctvCatalog.officialPage("https://cctv.com.evil.example/video"));assertFalse(CctvCatalog.officialPage("javascript:alert(1)"));assertFalse(CctvCatalog.officialPage("http://tv.cctv.com/video"));
 }
 @Test public void bundledOfficialSnapshotContainsRealSearchableTitles()throws Exception{
  String json=new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("src/main/assets/vod_cctv_seed.json")),java.nio.charset.StandardCharsets.UTF_8);CctvCatalog.Snapshot s=CctvCatalog.parseAlbums(json);assertTrue(s.items.size()>=100);assertTrue(CctvCatalog.filter(s.items,"家在澳门").size()>0);assertTrue(s.total>=s.items.size());
 }
}
