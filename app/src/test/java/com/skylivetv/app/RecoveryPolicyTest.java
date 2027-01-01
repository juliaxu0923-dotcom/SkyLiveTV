package com.skylivetv.app;

import org.junit.Test;
import static org.junit.Assert.*;

public class RecoveryPolicyTest {
 @Test public void backsOffAndCapsRetriesDuringLongOutages(){
  RecoveryPolicy policy=new RecoveryPolicy();
  assertEquals(2000,policy.nextDelayMs());
  assertEquals(5000,policy.nextDelayMs());
  assertEquals(15000,policy.nextDelayMs());
  assertEquals(30000,policy.nextDelayMs());
  for(int i=0;i<100;i++)assertEquals(60000,policy.nextDelayMs());
 }
 @Test public void newChannelOrSustainedPlaybackResetsBackoff(){
  RecoveryPolicy policy=new RecoveryPolicy();
  for(int i=0;i<8;i++)policy.nextDelayMs();
  policy.reset();
  assertEquals(2000,policy.nextDelayMs());
 }
}
