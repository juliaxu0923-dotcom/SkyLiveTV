package com.google.android.exoplayer2.upstream;

import com.skylivetv.app.VodTls;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;

/** Scoped hook for the pinned ExoPlayer 2.18.7 package-private connection factory. */
@SuppressWarnings("deprecation")
public final class VodHttpDataSource extends DefaultHttpDataSource {
 public VodHttpDataSource(String userAgent,int connectTimeout,int readTimeout){super(userAgent,connectTimeout,readTimeout);}
 @Override HttpURLConnection openConnection(URL url)throws IOException{return VodTls.open(url);}
}
