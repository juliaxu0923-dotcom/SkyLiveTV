package com.skylivetv.app;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class SourceSelectionTest {
 @Test public void cctv13SourceThreeIdentitySurvivesAppendedCatalogResults(){
  String stable="http://shangyan-livod-cdn.cmsrict.com/gitv_live/G_CCTV-13-HQ/G_CCTV-13-HQ.m3u8";
  List<String> backups=new ArrayList<>(Arrays.asList("old-operator",stable,"other"));
  assertEquals(2,SourceSelection.indexOf("primary",backups,stable)); // UI source 3.
  backups.add("late-catalog-result");
  SourceSelection.restore("primary",backups,stable);
  assertEquals(2,SourceSelection.indexOf("primary",backups,stable));
 }
 @Test public void successfulLocalPlaybackWinsOverNewCatalogCandidate(){
  assertEquals(1,SourceSelection.preferred("CCTV-2","old",Arrays.asList("working",SourceSelection.CCTV1_CONFIRMED),"","working"));
 }
 @Test public void confirmedCctv1UsesIdentityEvenWhenIndexesChange(){
  assertEquals(2,SourceSelection.preferred("CCTV-1 综合","old",Arrays.asList("other",SourceSelection.CCTV1_CONFIRMED),"",""));
  assertEquals(0,SourceSelection.preferred("CCTV-1",SourceSelection.CCTV1_CONFIRMED,Arrays.asList("old"),"",""));
 }
 @Test public void discoveredSuccessSurvivesRestartWithoutCatalogLookup(){
  String saved="https://example.com/discovered/live.m3u8";
  for(int restart=0;restart<2;restart++){
   List<String> backups=new ArrayList<>(Arrays.asList("https://example.com/builtin.m3u8"));
   assertEquals(2,SourceSelection.restore("primary",backups,saved));
   assertEquals(2,SourceSelection.restore("primary",backups,saved));
   assertEquals(2,backups.size());
   assertEquals(2,SourceSelection.preferred("测试频道","primary",backups,"",saved));
  }
 }
 @Test public void laterConfirmedCctv1SuccessOverridesFirstRunDefault(){
  assertEquals(2,SourceSelection.preferred("CCTV-1","old",Arrays.asList(SourceSelection.CCTV1_CONFIRMED,"locked"),"","locked"));
  assertEquals(1,SourceSelection.preferred("CCTV-1","old",Arrays.asList(SourceSelection.CCTV1_CONFIRMED,"locked"),SourceSelection.CCTV1_CONFIRMED,"locked"));
 }
 @Test public void restoreRejectsInvalidRememberedAddresses(){
  List<String> backups=new ArrayList<>();
  for(String invalid:Arrays.asList("","file:///tmp/a","https://", "https://example.com/\n"))assertEquals(-1,SourceSelection.restore("primary",backups,invalid));
  assertTrue(backups.isEmpty());
 }
 @Test public void lockRequiresFirstFrameForegroundPlayingAndProgress(){
  assertTrue(SourceSelection.canLock(true,true,true,1500));
  assertFalse(SourceSelection.canLock(false,true,true,3000));
  assertFalse(SourceSelection.canLock(true,false,true,3000));
  assertFalse(SourceSelection.canLock(true,true,false,3000));
  assertFalse(SourceSelection.canLock(true,true,true,1499));
  assertFalse(SourceSelection.canLock(true,true,true,-10000));
  assertFalse(SourceSelection.canLock(true,true,true,120000));
 }
 @Test public void catalogLookupWaitsForConfirmedLockFailureAndNeverRunsWhilePlaying(){
  List<String> backups=Arrays.asList("locked");Set<String> failed=new HashSet<>();
  assertFalse(SourceSelection.canDiscover("primary",backups,"locked",failed,false));
  failed.add("locked");
  assertTrue(SourceSelection.canDiscover("primary",backups,"locked",failed,false));
  assertFalse(SourceSelection.canDiscover("primary",backups,"locked",failed,true));
 }
 @Test public void explicitUserChoiceWinsAndRemovedChoicesFallBack(){
  assertEquals(0,SourceSelection.preferred("CCTV-1","manual",Arrays.asList(SourceSelection.CCTV1_CONFIRMED),"manual",""));
  assertEquals(1,SourceSelection.preferred("广东卫视","old",Arrays.asList("working"),"removed","working"));
 }
 @Test public void failureOfPreferredBackupStillTriesEarlierSources(){
  Set<String> failed=new HashSet<>(Arrays.asList("preferred"));
  assertEquals(0,SourceSelection.next("primary",Arrays.asList("preferred","other"),failed));
  failed.add("primary");assertEquals(2,SourceSelection.next("primary",Arrays.asList("preferred","other"),failed));
  failed.add("other");assertEquals(-1,SourceSelection.next("primary",Arrays.asList("preferred","other"),failed));
 }
}
