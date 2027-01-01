package com.skylivetv.app;
import org.junit.Test;
import static org.junit.Assert.*;

public class RemoteEntryGuardTest {
 @Test public void heldHomeConfirmAndOrphanReleaseNeverActivateTheNewPage(){
  RemoteEntryGuard guard=new RemoteEntryGuard(2000,1800);
  assertTrue(guard.consume(0,2,1800,2100));assertTrue(guard.consume(1,0,1800,4000));
  assertTrue(guard.consume(1,0,3900,4000));
  assertFalse(guard.consume(0,0,4100,4100));assertFalse(guard.consume(1,0,4100,4200));
  assertFalse(guard.consume(0,0,4300,4300));
 }
 @Test public void initialBounceIsIgnoredButZeroTimestampRemotesCanUseFreshPresses(){
  RemoteEntryGuard guard=new RemoteEntryGuard(1000,-1);
  assertTrue(guard.consume(0,0,0,1100));assertTrue(guard.consume(1,0,0,1150));
  assertFalse(guard.consume(0,0,0,2000));assertFalse(guard.consume(1,0,0,2050));
 }
}
