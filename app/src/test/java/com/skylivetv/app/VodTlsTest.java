package com.skylivetv.app;

import org.junit.Test;
import static org.junit.Assert.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.*;

public class VodTlsTest {
 static final char[] PASSWORD="local-test-only".toCharArray();
 static KeyStore store()throws Exception{KeyStore ks=KeyStore.getInstance("PKCS12");try(InputStream in=new FileInputStream(System.getProperty("vod.test.keystore"))){ks.load(in,PASSWORD);}return ks;}
 static SSLSocketFactory trustingFixture()throws Exception{KeyStore anchors=KeyStore.getInstance(KeyStore.getDefaultType());anchors.load(null,null);anchors.setCertificateEntry("localhost",store().getCertificate("localhost"));TrustManagerFactory tm=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());tm.init(anchors);return VodTls.createFactory(null,tm.getTrustManagers());}
 static final class Server implements AutoCloseable {
  final SSLServerSocket listener;final ExecutorService worker=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"test-tls-server");t.setDaemon(true);return t;});final Future<String> protocol;
  Server()throws Exception{KeyManagerFactory km=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());km.init(store(),PASSWORD);SSLContext ssl=SSLContext.getInstance("TLSv1.2");ssl.init(km.getKeyManagers(),null,null);listener=(SSLServerSocket)ssl.getServerSocketFactory().createServerSocket(0,1,InetAddress.getByName("127.0.0.1"));listener.setEnabledProtocols(new String[]{"TLSv1.2"});protocol=worker.submit(()->{try(SSLSocket socket=(SSLSocket)listener.accept()){socket.setSoTimeout(5000);socket.startHandshake();String negotiated=socket.getSession().getProtocol();BufferedReader in=new BufferedReader(new InputStreamReader(socket.getInputStream(),StandardCharsets.US_ASCII));for(String line;(line=in.readLine())!=null&&!line.isEmpty();){}socket.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\nok".getBytes(StandardCharsets.US_ASCII));socket.getOutputStream().flush();return negotiated;}catch(IOException expectedClientRejection){return "rejected";}});}
  URL url(String host)throws Exception{return new URL("https://"+host+":"+listener.getLocalPort()+"/test");}
  public void close()throws Exception{listener.close();worker.shutdownNow();worker.awaitTermination(5,TimeUnit.SECONDS);}
 }
 @Test public void connectsToTls12OnlyServerWithValidScopedTrust()throws Exception{try(Server s=new Server()){HttpsURLConnection c=(HttpsURLConnection)s.url("localhost").openConnection();c.setSSLSocketFactory(trustingFixture());c.setConnectTimeout(5000);c.setReadTimeout(5000);try{assertEquals(200,c.getResponseCode());try(InputStream in=c.getInputStream()){assertEquals('o',in.read());assertEquals('k',in.read());}assertEquals("TLSv1.2",s.protocol.get(5,TimeUnit.SECONDS));}finally{c.disconnect();}}}
 @Test public void productionTrustRejectsAnUntrustedCertificate()throws Exception{try(Server s=new Server()){HttpsURLConnection c=(HttpsURLConnection)VodTls.open(s.url("localhost"));c.setConnectTimeout(5000);c.setReadTimeout(5000);try{c.getResponseCode();fail("Untrusted certificate must fail");}catch(SSLException expected){}finally{c.disconnect();}}}
 @Test public void hostnameMismatchFailsEvenWithTrustedCertificate()throws Exception{try(Server s=new Server()){HttpsURLConnection c=(HttpsURLConnection)s.url("127.0.0.1").openConnection();c.setSSLSocketFactory(trustingFixture());c.setConnectTimeout(5000);c.setReadTimeout(5000);try{c.getResponseCode();fail("Wrong hostname must fail");}catch(SSLException expected){}finally{c.disconnect();}}}
 @Test public void onlyModernProtocolsAreEnabledWithoutGlobalChanges()throws Exception{SSLSocketFactory old=HttpsURLConnection.getDefaultSSLSocketFactory();HostnameVerifier verifier=HttpsURLConnection.getDefaultHostnameVerifier();Provider[] providers=Security.getProviders();try(SSLSocket socket=(SSLSocket)VodTls.factory().createSocket()){assertTrue(Arrays.asList(socket.getEnabledProtocols()).contains("TLSv1.2"));for(String p:socket.getEnabledProtocols())assertTrue(p,p.equals("TLSv1.2")||p.equals("TLSv1.3"));}HttpsURLConnection c=(HttpsURLConnection)VodTls.open(new URL("https://localhost/"));assertSame(verifier,c.getHostnameVerifier());assertSame(old,HttpsURLConnection.getDefaultSSLSocketFactory());assertSame(verifier,HttpsURLConnection.getDefaultHostnameVerifier());assertArrayEquals(providers,Security.getProviders());c.disconnect();}
 @Test public void tvErrorDoesNotExposeRawOpenSslDump(){String text=VodTls.userError(new IOException("outer",new SSLProtocolException("SSL23_GET_SERVER_HELLO 0x123")));assertTrue(text.contains("安全连接握手失败"));assertFalse(text.contains("0x123"));assertTrue(VodTls.userError(new SSLHandshakeException("protocol")).contains("握手"));}
 @Test public void compatibilityRootIsPinnedAndStillRejectsUnrelatedCertificates()throws Exception{TrustManagerFactory system=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());system.init((KeyStore)null);X509TrustManager trust=VodTls.x509(VodTls.legacyTrust(system.getTrustManagers()));assertTrue(VodTls.compatibilityRoot().getSubjectX500Principal().getName().contains("ISRG Root X1"));boolean found=false;for(java.security.cert.X509Certificate c:trust.getAcceptedIssuers())if(c.equals(VodTls.compatibilityRoot()))found=true;assertTrue(found);try{trust.checkServerTrusted(new java.security.cert.X509Certificate[]{(java.security.cert.X509Certificate)store().getCertificate("localhost")},"RSA");fail("Unrelated self-signed certificate must remain rejected");}catch(java.security.cert.CertificateException expected){}}
}
