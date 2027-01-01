package com.skylivetv.app;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class SourceSelectionTest {
 @Test public void successfulLocalPlaybackWinsOverNewCatalogCandidate(){
  assertEquals(1,SourceSelection.preferred("CCTV-2","old",Arrays.asList("working",SourceSelection.CCTV1_CONFIRMED),"","working"));
 }
 @Test public void confirmedCctv1UsesIdentityEvenWhenIndexesChange(){
  assertEquals(2,SourceSelection.preferred("CCTV-1 综合","old",Arrays.asList("other",SourceSelection.CCTV1_CONFIRMED),"","old"));
  assertEquals(0,SourceSelection.preferred("CCTV-1",SourceSelection.CCTV1_CONFIRMED,Arrays.asList("old"),"",""));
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
