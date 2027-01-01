package com.skylivetv.app;

import android.os.Build;
import java.net.URI;
import java.security.Provider;
import java.security.Security;
import java.util.*;
import javax.net.ssl.*;
import com.google.android.exoplayer2.upstream.*;

/** Real Android runtime, including the packaged Android Conscrypt JNI library. */
public class LegacyTlsDeviceTest extends junit.framework.TestCase {
 public void testAndroid19LoadsScopedNativeTlsWithoutChangingGlobalProviders()throws Exception{
  assertEquals(19,Build.VERSION.SDK_INT);Provider[] before=Security.getProviders();Provider provider=VodTls.legacyProvider();assertNotNull("Packaged Android TLS native library must load",provider);assertTrue(provider.getName().contains("Conscrypt"));
  try(SSLSocket socket=(SSLSocket)VodTls.factory().createSocket()){assertTrue(Arrays.asList(socket.getEnabledProtocols()).contains("TLSv1.2"));for(String protocol:socket.getEnabledProtocols())assertTrue(protocol.equals("TLSv1.2")||protocol.equals("TLSv1.3"));}assertTrue(Arrays.equals(before,Security.getProviders()));
 }
 public void testOldAndroidCanLoadSiteEpisodesWithVerifiedCertificates()throws Exception{
  VodCatalog.Item album=new VodCatalog.Item("qiyou","123352","乐土之狱");album.page=SiteCatalog.ORIGIN+"/voddetail/123352.html";String html=VodCatalog.get(album.page);assertTrue(SiteCatalog.parseEpisodes(html,album).size()>0);
 }
 public void testOldAndroidNativeMediaConnectionCanReadTransportHeader()throws Exception{
  VodCatalog.Item episode=new VodCatalog.Item("qiyou-episode","66071-2-1","第三人称");episode.page=SiteCatalog.ORIGIN+"/vodplay/66071-2-1.html";String playlist=SiteCatalog.resolve(episode).get(0).url,manifest=VodCatalog.get(playlist),media="";for(String line:manifest.split("\\r?\\n")){String v=line.trim();if(!v.isEmpty()&&!v.startsWith("#")){media=new URI(playlist).resolve(v).toString();break;}}assertTrue(media.startsWith("https://"));
  VodHttpDataSource source=new VodHttpDataSource(VodCatalog.UA,12000,12000);try{source.open(new DataSpec.Builder().setUri(media).setPosition(0).setLength(4).build());byte[] header=new byte[4];int total=0;while(total<4){int n=source.read(header,total,4-total);if(n<0)break;total+=n;}assertEquals(4,total);assertEquals(0x47,header[0]&255);}finally{source.close();}
 }
}
