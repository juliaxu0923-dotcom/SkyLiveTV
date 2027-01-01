package com.skylivetv.app;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

/** Decode poster-sized pixels, rather than full-resolution images on low-memory TVs. */
final class PosterDecoder {
 static Bitmap decode(byte[] data){
  BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;
  BitmapFactory.decodeByteArray(data,0,data.length,bounds);
  if(bounds.outWidth<=0||bounds.outHeight<=0)return null;
  BitmapFactory.Options options=new BitmapFactory.Options();options.inSampleSize=1;
  while(bounds.outWidth/options.inSampleSize>640||bounds.outHeight/options.inSampleSize>360)options.inSampleSize*=2;
  options.inPreferredConfig=Bitmap.Config.RGB_565;
  return BitmapFactory.decodeByteArray(data,0,data.length,options);
 }
}
