package com.skylivetv.app;

/** Channel-wide backoff: brief READY transitions must not reset repeated failures. */
final class RecoveryPolicy {
 private static final long[] DELAYS={2000,5000,15000,30000,60000};
 private int failures;
 long nextDelayMs(){return DELAYS[Math.min(failures++,DELAYS.length-1)];}
 void reset(){failures=0;}
}
