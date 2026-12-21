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
  final String title,pkg,uri,poster,subtitle;final long position,duration,engaged;
  Item(String t,String p,String u,long pos,long dur){this(t,p,u,pos,dur,"");}
  Item(String t,String p,String u,long pos,long dur,String poster){this(t,p,u,pos,dur,poster,0,"");}
  // #48 prototype: engaged is the provider's last-engagement time (0 = unknown, sorts last);
  // it stays on the device, only ordering the row. subtitle is the episode line, "" when absent.
  Item(String t,String p,String u,long pos,long dur,String poster,long engaged,String subtitle){
   title=t;pkg=p;uri=u;position=pos;duration=dur;this.poster=poster==null?"":poster;
   this.engaged=Math.max(0,engaged);this.subtitle=subtitle==null?"":subtitle;}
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
 /** One card per title, newest first: a duplicate keeps its most recently engaged row (ties keep
  *  provider order), so a preview row with no engagement time never displaces a Watch Next row. */
 static List<Item> dedupe(List<Item> items){
  LinkedHashMap<String,Item> unique=new LinkedHashMap<>();
  for(Item i:items){String title=java.text.Normalizer.normalize(i.title,java.text.Normalizer.Form.NFKC).trim().replaceAll("\\s+"," ").toLowerCase(Locale.ROOT);
   if(title.isEmpty())continue;Item kept=unique.get(title);if(kept==null||i.engaged>kept.engaged)unique.put(title,i);}
  List<Item> out=new ArrayList<>(unique.values());
  out.sort((a,b)->Long.compare(b.engaged,a.engaged)); // stable: equal times keep provider order
  return out;
 }
 /** "S1 E2 · Episode title" from whichever parts the provider gave; "" when it gave none. */
 static String subtitle(long season,long episode,String episodeTitle){
  StringBuilder out=new StringBuilder();
  if(season>0)out.append('S').append(season);
  if(episode>0){if(out.length()>0)out.append(' ');out.append('E').append(episode);}
  String ep=episodeTitle==null?"":episodeTitle.trim();
  if(!ep.isEmpty()){if(out.length()>0)out.append(" \u00b7 ");out.append(ep.substring(0,Math.min(128,ep.length())));}
  return out.toString();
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
   // 2.7.1 (issue #52): the provider's poster art, so a card looks like the title, not a text chip.
   String poster=str(cursor,"poster_art_uri");if(poster.isEmpty())poster=str(cursor,"thumbnail_uri");
   // #48 prototype: recency + episode line. Columns are read by name off a null projection, so a
   // provider without them (preview rows, vendor firmware) simply yields 0/"" via str/num.
   long engaged=num(cursor,"last_engagement_time_millis");
   String subtitle=subtitle(num(cursor,"season_number"),num(cursor,"episode_number"),str(cursor,"episode_title"));
   items.add(new Item(title.substring(0,Math.min(512,title.length())),pkg,uri,pos,dur,poster,engaged,subtitle));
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
   LinearLayout card=new LinearLayout(a);card.setOrientation(LinearLayout.VERTICAL);card.setPadding((int)(8*d),(int)(8*d),(int)(8*d),(int)(8*d));card.setBackgroundResource(R.drawable.glass_panel);card.setFocusable(true);card.setClickable(true);
   // 2.7.1 (issue #52): poster art at 16:9, the app banner/icon when the provider gave no poster.
   ImageView art=new ImageView(a);art.setScaleType(ImageView.ScaleType.CENTER_CROP);art.setContentDescription(item.title);
   card.addView(art,new LinearLayout.LayoutParams((int)(204*d),(int)(115*d)));
   loadArt(a,art,item);
   TextView title=new TextView(a);title.setText(item.title);title.setMaxLines(1);title.setEllipsize(android.text.TextUtils.TruncateAt.END);title.setTextSize(16);title.setTypeface(a.getResources().getFont(R.font.cairo));title.setTextColor(0xFFFFFFFF);title.setPadding(0,(int)(6*d),0,0);card.addView(title);
   if(!item.subtitle.isEmpty()){TextView sub=new TextView(a);sub.setText(item.subtitle);sub.setMaxLines(1);sub.setEllipsize(android.text.TextUtils.TruncateAt.END);sub.setTextSize(13);sub.setTypeface(a.getResources().getFont(R.font.cairo));sub.setTextColor(0xFFCCCCCC);card.addView(sub);}
   if(item.progress()>=0){ProgressBar progress=new ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(100);progress.setProgress(item.progress());card.addView(progress,new LinearLayout.LayoutParams(-1,(int)(8*d)));}
   card.setOnFocusChangeListener((v,f)->v.setBackgroundColor(f?0xFF0E6F66:0xFF12302E));
   card.setOnClickListener(v->open(a,item));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams((int)(220*d),LinearLayout.LayoutParams.WRAP_CONTENT);lp.setMargins((int)(4*d),0,(int)(4*d),0);row.addView(card,lp);
  }
 }
 /** Poster from the provider URI, decoded off the UI thread at card size; banner/icon fallback. */
 private static void loadArt(Activity a,ImageView art,Item item){
  art.setTag(item.poster);
  android.graphics.drawable.Drawable fallback=null;
  try{fallback=a.getPackageManager().getApplicationBanner(item.pkg);}catch(Exception ignored){}
  if(fallback==null)try{fallback=a.getPackageManager().getApplicationIcon(item.pkg);}catch(Exception ignored){}
  if(fallback!=null)art.setImageDrawable(fallback);
  if(item.poster.isEmpty())return;
  new Thread(()->{
   android.graphics.Bitmap bmp=null;
   try(java.io.InputStream in=a.getContentResolver().openInputStream(Uri.parse(item.poster))){
    if(in!=null){android.graphics.BitmapFactory.Options o=new android.graphics.BitmapFactory.Options();o.inSampleSize=2;bmp=android.graphics.BitmapFactory.decodeStream(in,null,o);}
   }catch(Exception ignored){} // A poster that will not load leaves the banner/icon in place.
   if(bmp==null)return;
   android.graphics.Bitmap shown=bmp;
   a.runOnUiThread(()->{if(item.poster.equals(art.getTag()))art.setImageBitmap(shown);});
  },"Mi5gWatchNextArt").start();
 }
 /** The provider's intent, confined to the row's own package; null when nothing safe to launch.
  *  2.7.2: component, extras, action, categories, flags and type are kept as published (extras
  *  included, nested intents and all — they go to the publishing app's own exported activity);
  *  a component naming another package is stripped, URI grants and clip data never pass. */
 static Intent intentFor(Item item){
  try{
   Intent parsed=Intent.parseUri(item.uri,Intent.URI_INTENT_SCHEME);
   Uri data=parsed.getData();
   String scheme=data==null||data.getScheme()==null?"":data.getScheme().toLowerCase(Locale.ROOT);
   if(Arrays.asList("file","javascript","data","intent").contains(scheme))return null;
   ComponentName comp=parsed.getComponent();
   if(comp!=null&&!item.pkg.equals(comp.getPackageName()))parsed.setComponent(null); // not its own app: drop, fall back below
   if(parsed.getComponent()==null&&(data==null||scheme.isEmpty()))return null;         // nothing to aim at
   if(parsed.getAction()==null&&data!=null)parsed.setAction(Intent.ACTION_VIEW);
   parsed.setSelector(null); // first: setPackage throws while a selector is set (2.7.2 review)
   parsed.setPackage(item.pkg);
   // Keep the app's own flags (CLEAR_TOP etc.) but never hand out URI grants or clip data.
   parsed.setFlags((parsed.getFlags()&~(Intent.FLAG_GRANT_READ_URI_PERMISSION
       |Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
       |Intent.FLAG_GRANT_PREFIX_URI_PERMISSION))|Intent.FLAG_ACTIVITY_NEW_TASK);
   parsed.setClipData(null);
   return parsed;
  }catch(Exception ignored){return null;}
 }
 private static boolean launchable(Context c,Intent intent){
  android.content.pm.ResolveInfo ri=c.getPackageManager().resolveActivity(intent,0);
  return ri!=null&&ri.activityInfo!=null&&ri.activityInfo.exported;
 }
 static void open(Context c,Item item){
  ParentalControl.tryOpen(c,item.pkg,()->openLocked(c,item));
 }
 private static void openLocked(Context c,Item item){
  Intent intent=intentFor(item);
  if(intent!=null&&launchable(c,intent)){try{c.startActivity(intent);return;}catch(Exception ignored){}}
  // Fallback: exactly the pre-2.7.2 behaviour.
  try{
   Uri data=Intent.parseUri(item.uri,Intent.URI_INTENT_SCHEME).getData();
   if(data==null||data.getScheme()==null)return;
   String scheme=data.getScheme().toLowerCase(Locale.ROOT);
   if(Arrays.asList("file","javascript","data","intent").contains(scheme))return;
   Intent view=new Intent(Intent.ACTION_VIEW,data).setPackage(item.pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
   if(view.resolveActivity(c.getPackageManager())!=null)c.startActivity(view);
  }catch(Exception ignored){}
 }
}
