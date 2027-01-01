package com.skylivetv.app;

import android.content.Context;
import android.graphics.drawable.*;
import android.view.Gravity;
import android.widget.*;

final class TvUi {
 static int dp(Context c,int n){return (int)(n*c.getResources().getDisplayMetrics().density+.5f);}
 static TextView text(Context c,String value,int size){TextView t=new TextView(c);t.setText(value);t.setTextColor(0xffedf4ff);t.setTextSize(size);return t;}
 static Button button(Context c,String label){
  Button b=new Button(c);b.setText(label);b.setAllCaps(false);b.setTextColor(0xfff1f5ff);b.setTextSize(19);b.setMinHeight(dp(c,52));b.setPadding(dp(c,14),dp(c,6),dp(c,14),dp(c,6));
  StateListDrawable state=new StateListDrawable();
  GradientDrawable focused=new GradientDrawable();focused.setColor(0xff2169bc);focused.setCornerRadius(dp(c,10));focused.setStroke(dp(c,2),0xffb5ddff);
  GradientDrawable normal=new GradientDrawable();normal.setColor(0xff192a42);normal.setCornerRadius(dp(c,10));
  state.addState(new int[]{android.R.attr.state_focused},focused);state.addState(new int[]{},normal);b.setBackground(state);return b;
 }
 static LinearLayout column(Context c){LinearLayout l=new LinearLayout(c);l.setOrientation(LinearLayout.VERTICAL);return l;}
 static LinearLayout row(Context c){LinearLayout l=new LinearLayout(c);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
 static void gap(LinearLayout row,android.view.View v,int width){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(width,-2);p.setMargins(0,0,dp(row.getContext(),10),0);row.addView(v,p);}
}
