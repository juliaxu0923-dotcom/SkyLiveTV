package com.skylivetv.app;

import org.junit.Test;
import static org.junit.Assert.*;

public class PlaylistTest {
 @Test public void extraCctvCandidatesAreUniqueAndDoNotReplaceChannelOne() throws Exception {
  String data=new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("src/main/assets/cctv-extra.m3u")),java.nio.charset.StandardCharsets.UTF_8);
  java.util.HashSet<String> channels=new java.util.HashSet<>();
  for(Playlist.Entry entry:Playlist.parse(data)){
   assertFalse(Playlist.sameChannel(entry.name,"CCTV-1"));
   assertTrue(channels.add(Playlist.key(entry.name)));
   assertTrue(entry.url.startsWith("http://shangyan-livod-cdn.cmsrict.com/gitv_live/"));
   assertFalse(entry.url.contains("?"));
  }
  assertTrue(channels.contains("CCTV2"));
 }
 @Test public void cctvPriorityListExcludesChannelOneAndTemporaryTokens() throws Exception {
  String data=new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("src/main/assets/cctv-priority.m3u")),java.nio.charset.StandardCharsets.UTF_8);
  java.util.HashSet<String> channels=new java.util.HashSet<>();
  for(Playlist.Entry entry:Playlist.parse(data)){
   assertFalse("Must preserve CCTV-1 order",Playlist.sameChannel(entry.name,"CCTV-1"));
   assertTrue(channels.add(Playlist.key(entry.name)));
   assertFalse(entry.url.contains("?"));
  }
  assertEquals(new java.util.HashSet<>(java.util.Arrays.asList("CCTV2","CCTV4","CCTV7","CCTV10","CCTV13","CCTV17")),channels);
 }
 @Test public void recommendedPlaylistHasUniqueChannelsAndNoTemporaryQueryTokens() throws Exception {
  String data=new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("src/main/assets/recommended.m3u")),java.nio.charset.StandardCharsets.UTF_8);
  java.util.ArrayList<Playlist.Entry> entries=Playlist.parse(data);
  assertFalse(entries.isEmpty());
  java.util.HashSet<String> channels=new java.util.HashSet<>();
  for(Playlist.Entry entry:entries){
   assertTrue("Duplicate channel: "+entry.name,channels.add(Playlist.key(entry.name)));
   assertTrue(entry.url.startsWith("https://"));
   assertFalse(entry.url.contains("?"));
  }
 }
 @Test public void parsesM3uWithBomAndWindowsNewlines() {
  java.util.ArrayList<Playlist.Entry> entries=Playlist.parse("\uFEFF#EXTM3U\r\n#EXTINF:-1 tvg-id=\"one\",CCTV-1 综合\r\nhttps://example.com/one.m3u8\r\n#EXTINF:-1,CCTV-10\r\nhttps://example.com/ten.m3u8");
  assertEquals(2,entries.size());
  assertEquals("CCTV-1 综合",entries.get(0).name);
  assertEquals("https://example.com/ten.m3u8",entries.get(1).url);
 }
 @Test public void parsesTxtAndBareUrlsWithoutMergingTheirNames() {
  java.util.ArrayList<Playlist.Entry> entries=Playlist.parse("浙江卫视,https://example.com/live?id=1,2\nhttps://example.com/other\n# comment");
  assertEquals(2,entries.size());
  assertEquals("浙江卫视",entries.get(0).name);
  assertEquals("https://example.com/live?id=1,2",entries.get(0).url);
  assertEquals("频道",entries.get(1).name);
 }
 @Test public void matchesCctvNumbersAndPlusExactly() {
  assertTrue(Playlist.sameChannel("CCTV-1 综合","CCTV1 HD"));
  assertFalse(Playlist.sameChannel("CCTV-1","CCTV-10"));
  assertFalse(Playlist.sameChannel("CCTV-1","CCTV-13 新闻"));
  assertFalse(Playlist.sameChannel("CCTV-5","CCTV-5+ 体育赛事"));
  assertTrue(Playlist.sameChannel("CCTV-5+ 体育赛事","CCTV5+ HD"));
 }
 @Test public void ignoresMetadataAndRejectsUnsupportedSchemes() {
  assertTrue(Playlist.parse("#EXTM3U\n#EXTINF:-1,test\nfile:///tmp/test\n频道,udp://example.com").isEmpty());
  assertTrue(Playlist.sameChannel("浙江卫视","浙江卫视 HD"));
  assertFalse(Playlist.sameChannel("浙江卫视","浙江国际"));
 }
}
