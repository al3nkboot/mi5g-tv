package com.gathin.tvhome;
import android.app.Activity;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import androidx.tvprovider.media.tv.TvContractCompat;
import java.util.*;
/** Local TV provider data only; querying and displaying it is opt-in. */
final class ContinueWatching {
 static final String KEY = "mi5g_continue_watching";
 /** Watch Next needs this on vendor firmware (issue #48); it is a system permission, so it can be
  *  declared but not granted to us. When it is missing the row stays off and [status] says why. */
 static final String EPG = "com.android.providers.tv.permission.READ_EPG_DATA";
 /** What the last read produced, so Settings can name the reason instead of the row vanishing. */
 static final int OK = 0, EMPTY = 1, REFUSED = 2;
 private static volatile int lastStatus = EMPTY;
 static boolean enabled(Context c){return c.getSharedPreferences(Config.SETTINGS_NAME,Context.MODE_PRIVATE).getBoolean(KEY,false);}
 static final class Item {
  final String title,pkg,uri;final long position,duration;
  Item(String t,String p,String u,long pos,long dur){title=t;pkg=p;uri=u;position=pos;duration=dur;}
  int progress(){return position>0&&duration>position?(int)Math.max(1,Math.min(99,position*100.0/duration)):-1;}
 }
 /** The state to show in Settings: on and working, on but the provider shows nothing, or refused. */
 static int status(Context c){return enabled(c)?lastStatus:EMPTY;}
 static String reason(Context c){
  switch(status(c)){
   case OK: return "ok";
   case REFUSED: return "refused";
   default: return "empty";
  }
 }
 static List<Item> dedupe(List<Item> items){
  LinkedHashMap<String,Item> unique=new LinkedHashMap<>();
  for(Item i:items){String title=java.text.Normalizer.normalize(i.title,java.text.Normalizer.Form.NFKC).trim().replaceAll("\\s+"," ").toLowerCase(Locale.ROOT);if(!title.isEmpty()&&!unique.containsKey(title))unique.put(title,i);}
  return new ArrayList<>(unique.values());
 }
 static List<Item> read(Context c){
  List<Item> items=new ArrayList<>();boolean refused=false;
  for(Uri source:new Uri[]{TvContractCompat.WatchNextPrograms.CONTENT_URI,TvContractCompat.PreviewPrograms.CONTENT_URI}){
   try(Cursor cursor=c.getContentResolver().query(source,null,null,null,null)){
    items.addAll(rows(cursor,source.equals(TvContractCompat.PreviewPrograms.CONTENT_URI)));
   }catch(SecurityException denied){refused=true;}
   catch(RuntimeException ignored){} // Provider may not exist on vendor firmware.
  }
  List<Item> out=dedupe(items);
  lastStatus=!out.isEmpty()?OK:(refused?REFUSED:EMPTY);
  return out.subList(0,Math.min(12,out.size()));
 }
 /** Watch Next rows become cards; a Preview row only counts while it is part-watched. */
 static List<Item> rows(Cursor cursor,boolean preview){
  List<Item> items=new ArrayList<>();
  if(cursor==null)return items;
  int n=0;
  while(n++<100&&cursor.moveToNext()){
   String title=str(cursor,"title"),pkg=str(cursor,"package_name"),uri=str(cursor,"intent_uri");
   if(!HomeLayout.validPackage(pkg)||title.isEmpty()||uri.isEmpty())continue;
   long pos=num(cursor,"last_playback_position_millis"),dur=num(cursor,"duration_millis");
   if(preview&&(pos<=0||(dur>0&&pos>=dur)))continue;
   items.add(new Item(title.substring(0,Math.min(512,title.length())),pkg,uri,pos,dur));
  }
  return items;
 }
 private static String str(Cursor c,String key){int i=c.getColumnIndex(key);return i<0||c.isNull(i)?"":c.getString(i);}
 private static long num(Cursor c,String key){int i=c.getColumnIndex(key);return i<0||c.isNull(i)?0:c.getLong(i);}
 static void refresh(Activity a,LinearLayout container){
  container.removeAllViews();container.setVisibility(View.GONE);if(!enabled(a)||KidsProfile.on(a))return;   // 2.4 M7: not in the kids profile
  new Thread(()->{List<Item> items=read(a);a.runOnUiThread(()->{if(!a.isFinishing()&&!a.isDestroyed()&&enabled(a))bind(a,container,items);});},"Mi5gWatchNext").start();
 }
 static void bind(Activity a,LinearLayout container,List<Item> items){
  container.removeAllViews();items=dedupe(items);container.setVisibility(items.isEmpty()?View.GONE:View.VISIBLE);if(items.isEmpty())return;
  TextView label=new TextView(a);label.setText(R.string.mi5g_continue_watching);label.setTypeface(a.getResources().getFont(R.font.cairo));label.setTextColor(0xFFD4AF37);label.setTextSize(17);container.addView(label);
  HorizontalScrollView scroll=new HorizontalScrollView(a);scroll.setHorizontalScrollBarEnabled(false);LinearLayout row=new LinearLayout(a);row.setLayoutDirection(View.LAYOUT_DIRECTION_LOCALE);scroll.addView(row);container.addView(scroll);
  float d=a.getResources().getDisplayMetrics().density;
  for(Item item:items){
   LinearLayout card=new LinearLayout(a);card.setOrientation(LinearLayout.VERTICAL);card.setPadding((int)(12*d),(int)(6*d),(int)(12*d),(int)(6*d));card.setBackgroundResource(R.drawable.glass_panel);card.setFocusable(true);card.setClickable(true);
   TextView title=new TextView(a);title.setText(item.title);title.setMaxLines(1);title.setEllipsize(android.text.TextUtils.TruncateAt.END);title.setTextSize(18);title.setTypeface(a.getResources().getFont(R.font.cairo));title.setTextColor(0xFFFFFFFF);card.addView(title);
   if(item.progress()>=0){ProgressBar progress=new ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(100);progress.setProgress(item.progress());card.addView(progress,new LinearLayout.LayoutParams(-1,(int)(8*d)));}
   card.setOnFocusChangeListener((v,f)->v.setBackgroundColor(f?0xFF0E6F66:0xFF12302E));
   card.setOnClickListener(v->open(a,item));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams((int)(220*d),(int)(64*d));lp.setMargins((int)(4*d),0,(int)(4*d),0);row.addView(card,lp);
  }
 }
 private static void open(Context c,Item item){
  try{
   Intent parsed=Intent.parseUri(item.uri,Intent.URI_INTENT_SCHEME);Uri data=parsed.getData();if(data==null||data.getScheme()==null)return;
   String scheme=data.getScheme().toLowerCase(Locale.ROOT);if(Arrays.asList("file","javascript","data","intent").contains(scheme))return;
   Intent view=new Intent(Intent.ACTION_VIEW,data).setPackage(item.pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
   if(view.resolveActivity(c.getPackageManager())!=null)c.startActivity(view);
  }catch(Exception ignored){}
 }
}
