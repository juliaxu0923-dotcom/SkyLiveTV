package com.skylivetv.app;

import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class VodCatalogTest {
 @Test public void licenseFilterDoesNotTreatUnlabelledOrNonFreeMediaAsOpen(){
  assertTrue(VodCatalog.allowedLicense("Public domain","",false));assertTrue(VodCatalog.allowedLicense("CC BY-SA 4.0","https://creativecommons.org/licenses/by-sa/4.0/",true));
  assertFalse(VodCatalog.allowedLicense("","",true));assertFalse(VodCatalog.allowedLicense("All rights reserved","https://example.com/license",true));assertFalse(VodCatalog.allowedLicense("","https://creativecommons.org/licenses/by-nc-nd/4.0/",true));assertFalse(VodCatalog.allowedLicense("","https://creativecommons.org.evil.example/licenses/by/4.0/",true));
 }
 @Test public void serialTitleAndEpisodeNumberSupportNaturalOrdering(){
  assertEquals("Judex",VodCatalog.seriesStem("Judex - Episode 09 - When the Child Appears (1916)"));assertEquals(9,VodCatalog.episodeNumber("Judex - Episode 09"));assertEquals(11,VodCatalog.episodeNumber("Zorro's Black Whip, Chapter 11"));assertEquals("",VodCatalog.seriesStem("The Peach Girl (1931)"));
 }
 @Test public void archiveDerivativesAreQualityChoicesRatherThanFakeEpisodes()throws Exception{
  VodCatalog.Item item=new VodCatalog.Item("archive","sample","Sample");JSONObject metadata=new JSONObject().put("licenseurl","https://creativecommons.org/publicdomain/mark/1.0/").put("access-restricted-item",false);
  JSONArray files=new JSONArray().put(new JSONObject().put("name","sample.mp4").put("original","sample.mpeg").put("format","h.264").put("height",480)).put(new JSONObject().put("name","sample_512kb.mp4").put("original","sample.mpeg").put("height",240));
  java.util.ArrayList<VodCatalog.Episode> episodes=VodCatalog.parseArchiveFiles(item,new JSONObject().put("metadata",metadata).put("files",files).toString());assertEquals(1,episodes.size());assertEquals(2,episodes.get(0).streams.size());assertEquals("480p · h.264",episodes.get(0).streams.get(0).label);
 }
 @Test public void realChineseSnapshotOffersLicensedPlayableVariants()throws Exception{
  String json=new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("src/main/assets/vod_chinese_seed.json")),java.nio.charset.StandardCharsets.UTF_8);VodCatalog.Page page=VodCatalog.parseCommons(json);assertTrue(page.items.size()>0);for(VodCatalog.Item item:page.items){assertFalse(item.license.isEmpty());assertTrue(item.page.startsWith("https://commons.wikimedia.org/"));assertFalse(item.streams.isEmpty());}
 }
}
