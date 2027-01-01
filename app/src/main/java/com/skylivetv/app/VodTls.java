package com.skylivetv.app;

import java.io.IOException;
import java.net.*;
import java.security.*;
import java.security.cert.*;
import java.util.*;
import javax.net.ssl.*;

/** Per-connection VOD TLS. Never installs a global provider or changes trust/hostname policy. */
public final class VodTls {
 private static volatile SSLSocketFactory shared;
 private VodTls(){}
 static int androidSdk(){try{return Class.forName("android.os.Build$VERSION").getField("SDK_INT").getInt(null);}catch(ReflectiveOperationException|LinkageError ignored){return Integer.MAX_VALUE;}}
 static Provider legacyProvider(){if(androidSdk()>=29)return null;try{return (Provider)Class.forName("org.conscrypt.Conscrypt").getMethod("newProvider").invoke(null);}catch(ReflectiveOperationException|LinkageError|SecurityException unavailable){return null;}}
 static X509TrustManager x509(TrustManager[] managers)throws GeneralSecurityException{for(TrustManager tm:managers)if(tm instanceof X509TrustManager)return (X509TrustManager)tm;throw new GeneralSecurityException("X509 trust manager unavailable");}
 static X509Certificate compatibilityRoot()throws GeneralSecurityException{return compatibilityRoot("isrg-root-x1.pem","96BCEC06264976F37460779ACF28C5A7CFE8A3C0AAE11A8FFCEE05C0BDDF08C6");}
 static X509Certificate compatibilityRoot(String resource,String expected)throws GeneralSecurityException{try(java.io.InputStream in=VodTls.class.getResourceAsStream(resource)){if(in==null)throw new CertificateException("Compatibility root missing");X509Certificate root=(X509Certificate)CertificateFactory.getInstance("X.509").generateCertificate(in);byte[] hash=MessageDigest.getInstance("SHA-256").digest(root.getEncoded());StringBuilder fingerprint=new StringBuilder();for(byte b:hash)fingerprint.append(String.format(Locale.US,"%02X",b&255));if(!fingerprint.toString().equals(expected))throw new CertificateException("Compatibility root fingerprint mismatch");root.checkValidity();return root;}catch(java.io.IOException e){throw new GeneralSecurityException(e);}}
 static TrustManager[] legacyTrust(TrustManager[] system)throws GeneralSecurityException{KeyStore roots=KeyStore.getInstance(KeyStore.getDefaultType());try{roots.load(null,null);}catch(java.io.IOException e){throw new GeneralSecurityException(e);}roots.setCertificateEntry("isrg-root-x1",compatibilityRoot());roots.setCertificateEntry("sectigo-root-r46",compatibilityRoot("sectigo-root-r46.pem","7BB647A62AEEAC88BF257AA522D01FFEA395E0AB45C73F93F65654EC38F25A06"));TrustManagerFactory tm=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());tm.init(roots);return new TrustManager[]{new ExtendedRoots(x509(system),x509(tm.getTrustManagers()))};}
 static TrustManager[] systemTrust()throws GeneralSecurityException{TrustManagerFactory tm=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());tm.init((KeyStore)null);TrustManager[] system=tm.getTrustManagers();return androidSdk()<29?legacyTrust(system):system;}
 static final class ExtendedRoots implements X509TrustManager {
  final X509TrustManager system,compatibility;ExtendedRoots(X509TrustManager s,X509TrustManager c){system=s;compatibility=c;}
  public void checkClientTrusted(X509Certificate[] chain,String authType)throws CertificateException{system.checkClientTrusted(chain,authType);}
  public void checkServerTrusted(X509Certificate[] chain,String authType)throws CertificateException{for(X509Certificate cert:chain)cert.checkValidity();try{system.checkServerTrusted(chain,authType);}catch(CertificateException original){try{compatibility.checkServerTrusted(chain,authType);}catch(CertificateException rejected){throw original;}}}
  public X509Certificate[] getAcceptedIssuers(){ArrayList<X509Certificate> all=new ArrayList<>(Arrays.asList(system.getAcceptedIssuers()));all.addAll(Arrays.asList(compatibility.getAcceptedIssuers()));return all.toArray(new X509Certificate[0]);}
 }
 static SSLSocketFactory createFactory(Provider provider,TrustManager[] trust)throws GeneralSecurityException{SSLContext context=provider==null?SSLContext.getInstance("TLS"):SSLContext.getInstance("TLS",provider);context.init(null,trust,null);return new ModernSockets(context.getSocketFactory());}
 static SSLSocketFactory factory()throws IOException{SSLSocketFactory result=shared;if(result!=null)return result;synchronized(VodTls.class){if(shared==null)try{shared=createFactory(legacyProvider(),systemTrust());}catch(GeneralSecurityException e){throw new IOException("无法初始化安全连接组件",e);}return shared;}}
 public static HttpURLConnection open(URL url)throws IOException{HttpURLConnection connection=(HttpURLConnection)url.openConnection();if(connection instanceof HttpsURLConnection)((HttpsURLConnection)connection).setSSLSocketFactory(factory());return connection;}
 static final class ModernSockets extends SSLSocketFactory {
  final SSLSocketFactory delegate;ModernSockets(SSLSocketFactory d){delegate=d;}
  private Socket configure(Socket socket)throws IOException{if(socket instanceof SSLSocket){SSLSocket ssl=(SSLSocket)socket;List<String> supported=Arrays.asList(ssl.getSupportedProtocols());ArrayList<String> protocols=new ArrayList<>();for(String p:new String[]{"TLSv1.3","TLSv1.2"})if(supported.contains(p))protocols.add(p);if(protocols.isEmpty()){socket.close();throw new SSLHandshakeException("设备安全连接组件不支持 TLS 1.2");}ssl.setEnabledProtocols(protocols.toArray(new String[0]));}return socket;}
  public String[] getDefaultCipherSuites(){return delegate.getDefaultCipherSuites();}public String[] getSupportedCipherSuites(){return delegate.getSupportedCipherSuites();}
  public Socket createSocket()throws IOException{return configure(delegate.createSocket());}
  public Socket createSocket(Socket s,String h,int p,boolean close)throws IOException{return configure(delegate.createSocket(s,h,p,close));}
  public Socket createSocket(String h,int p)throws IOException{return configure(delegate.createSocket(h,p));}
  public Socket createSocket(String h,int p,InetAddress local,int localPort)throws IOException{return configure(delegate.createSocket(h,p,local,localPort));}
  public Socket createSocket(InetAddress h,int p)throws IOException{return configure(delegate.createSocket(h,p));}
  public Socket createSocket(InetAddress h,int p,InetAddress local,int localPort)throws IOException{return configure(delegate.createSocket(h,p,local,localPort));}
 }
 static String userError(Throwable error){boolean handshake=false;for(Throwable t=error;t!=null;t=t.getCause()){if(t instanceof java.security.cert.CertificateExpiredException||t instanceof java.security.cert.CertificateNotYetValidException)return "证书时间校验失败，请检查电视日期时间后重试";if(t instanceof SSLPeerUnverifiedException||t instanceof java.security.cert.CertificateException)return "服务器证书校验失败，请稍后重试";if(t instanceof SSLException)handshake=true;}return handshake?"安全连接握手失败，请反馈电视型号和系统版本":"";}
}
