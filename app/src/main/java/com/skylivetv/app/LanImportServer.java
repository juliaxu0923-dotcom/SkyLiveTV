package com.skylivetv.app;

import android.app.Activity;
import android.content.Context;
import android.net.wifi.WifiManager;
import android.text.format.Formatter;
import java.io.*;
import java.net.*;
import java.security.SecureRandom;
import java.util.Locale;

/** Small LAN-only playlist upload endpoint. No internet/cloud service. */
final class LanImportServer {
 interface Receiver { void imported(String data); }
 private final Receiver receiver;
 private final String pin;
 private ServerSocket server;
 private volatile boolean running;
 private Thread worker;
 LanImportServer(Receiver receiver) {
  this.receiver=receiver;
  pin=String.format(Locale.US,"%06d",new SecureRandom().nextInt(1000000));
 }
 String pin(){return pin;}
 String address(Context context){
  try {
   WifiManager wm=(WifiManager)context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
   int ip=wm.getConnectionInfo().getIpAddress();
   if(ip!=0)return "http://"+Formatter.formatIpAddress(ip)+":8765";
  }catch(Exception ignored){}
  return "http://电视IP:8765";
 }
 void start() throws IOException {
  server=new ServerSocket();
  server.setReuseAddress(true);
  server.bind(new InetSocketAddress(8765));
  running=true;
  worker=new Thread(()->{
   while(running){
    try { final Socket s=server.accept(); new Thread(()->serve(s),"lan-import-client").start(); }
    catch(IOException e){if(running)android.util.Log.w("NiuBTV","LAN accept",e);}
   }
  },"lan-import-server");
  worker.setDaemon(true);worker.start();
 }
 void stop(){running=false;try{if(server!=null)server.close();}catch(IOException ignored){}}
 private static String escape(String s){return s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;");}
 private static void respond(OutputStream out,int status,String type,String body)throws IOException{
  byte[] b=body.getBytes("UTF-8");
  String head="HTTP/1.1 "+status+"\r\nContent-Type: "+type+"; charset=utf-8\r\nContent-Length: "+b.length+"\r\nCache-Control: no-store\r\nConnection: close\r\nX-Content-Type-Options: nosniff\r\n\r\n";
  out.write(head.getBytes("UTF-8"));out.write(b);out.flush();
 }
 private static String readLine(InputStream in)throws IOException{
  ByteArrayOutputStream b=new ByteArrayOutputStream();int c;
  while((c=in.read())!=-1){if(c==10)break;if(c!=13)b.write(c);if(b.size()>8192)throw new IOException("Header too long");}
  return c==-1&&b.size()==0?null:b.toString("ISO-8859-1");
 }
 private void serve(Socket socket){
  try(Socket s=socket){
   s.setSoTimeout(12000);
   // Only clients on private LAN ranges can reach the service.
   InetAddress peer=s.getInetAddress();
   byte[] a=peer.getAddress();
   if(!(peer.isSiteLocalAddress()||peer.isLoopbackAddress()))return;
   InputStream in=s.getInputStream();OutputStream out=s.getOutputStream();
   
   String request=readLine(in);if(request==null)return;
   String[] parts=request.split(" ");if(parts.length<2)return;
   String method=parts[0],path=parts[1];
   int length=-1;String line;
   while((line=reader.readLine())!=null&&!line.isEmpty()){
    int p=line.indexOf(':');if(p<0)continue;
    if(line.substring(0,p).equalsIgnoreCase("Content-Length"))try{length=Integer.parseInt(line.substring(p+1).trim());}catch(Exception ignored){}
   }
   if("GET".equals(method)&&"/".equals(path)){
    String html="<!doctype html><html lang='zh'><meta charset='utf-8'><meta name='viewport' content='width=device-width,initial-scale=1'><title>牛BTV 局域网导入</title><body style='font:18px sans-serif;max-width:560px;margin:30px auto;padding:12px'><h2>牛BTV 直播源导入</h2><p>手机与电视连接同一个 Wi-Fi。输入电视显示的六位配对码。</p><input id='pin' placeholder='电视配对码' inputmode='numeric' maxlength='6'><p><input id='file' type='file' accept='.m3u,.m3u8,.txt,text/plain'></p><p>或粘贴 M3U / TXT 内容：</p><textarea id='data' style='width:100%;height:150px'></textarea><p><button onclick='send()'>追加导入频道</button></p><pre id='msg'></pre><script>async function send(){let f=document.getElementById('file').files[0];let data=f?await f.text():document.getElementById('data').value;let pin=document.getElementById('pin').value;document.getElementById('msg').textContent='上传中...';try{let r=await fetch('/import?pin='+encodeURIComponent(pin),{method:'POST',headers:{'Content-Type':'text/plain'},body:data});document.getElementById('msg').textContent=await r.text()}catch(e){document.getElementById('msg').textContent='连接失败：'+e}}</script></body></html>";
    respond(out,200,"text/html",html);return;
   }
   if("POST".equals(method)&&path.startsWith("/import?pin=")){
    if(!pin.equals(path.substring("/import?pin=".length()))){respond(out,403,"text/plain","配对码错误");return;}
    if(length<1||length>1024*1024){respond(out,413,"text/plain","文件为空或超过 1MB");return;}
    byte[] bytes=new byte[length];int got=0;
    while(got<length){int n=in.read(bytes,got,length-got);if(n<0)break;got+=n;}
    if(got!=length){respond(out,400,"text/plain","上传不完整");return;}
    String data=new String(bytes,"UTF-8");
    if(!data.contains("http://")&&!data.contains("https://")){respond(out,400,"text/plain","没有找到直播地址");return;}
    receiver.imported(data);
    respond(out,200,"text/plain","上传成功，电视正在追加频道");return;
   }
   respond(out,404,"text/plain","Not found");
  }catch(Exception e){android.util.Log.w("NiuBTV","LAN upload",e);}
 }
}
