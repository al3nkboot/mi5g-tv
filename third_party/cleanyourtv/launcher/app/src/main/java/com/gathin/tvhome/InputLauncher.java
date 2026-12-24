package com.gathin.tvhome;
import android.content.*;
import android.content.pm.*;
import android.media.tv.TvContract;
import java.util.*;
/** Always chooses a real handler, never Android's resolver/chooser. */
final class InputLauncher {
 // Issue #60 (t950s_be30ak): Cultraview's Live TV declares no VIEW filter for the
 // passthrough channel URI, so no handler exists for a specific HDMI input; its Source
 // panel is the only working route, opened by the original remote through VIEW_INPUTS.
 static final String CULTRAVIEW_PANEL = "com.cultraview.setting/.SourceActivity";
 static final String ACTION_VIEW_INPUTS = "com.android.tv.action.VIEW_INPUTS";

 static boolean open(Context c,String id){
  if(!HomeLayout.validId(id))return false;
  Config cfg=Config.load(c);
  Intent view=new Intent(Intent.ACTION_VIEW).setDataAndType(TvContract.buildChannelUriForPassthroughInput(id),"vnd.android.cursor.item/channel").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
  PackageManager pm=c.getPackageManager();
  List<ResolveInfo> handlers=pm.queryIntentActivities(view,PackageManager.MATCH_DEFAULT_ONLY);
  for(String pkg:new String[]{cfg.liveTvPackage,"com.android.tv","com.google.android.tv","com.mediatek.tv"}){
   for(ResolveInfo r:handlers)if(r.activityInfo!=null && pkg.equals(r.activityInfo.packageName) && launch(c,view,r))return true;
  }
  for(ResolveInfo r:handlers)if(r.activityInfo!=null && r.activityInfo.applicationInfo!=null && (r.activityInfo.applicationInfo.flags&ApplicationInfo.FLAG_SYSTEM)!=0 && launch(c,view,r))return true;
  if(handlers.size()==1 && launch(c,view,handlers.get(0)))return true;
  if(!cfg.inputAction.isEmpty()){
   Intent custom=new Intent(cfg.inputAction).setDataAndType(view.getData(),view.getType()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
   List<ResolveInfo> rs=pm.queryIntentActivities(custom,PackageManager.MATCH_DEFAULT_ONLY);
   if(rs.size()==1 && launch(c,custom,rs.get(0)))return true;
  }
  // No direct route to this input: open the maker's Source panel instead of doing
  // nothing, so the user can still pick the input there (issue #60).
  String panel=fallbackPanel(cfg.sourcePanelService,cfg.liveTvPackage);
  if(!panel.isEmpty()){
   String action=cfg.sourcePanelService.isEmpty()||cfg.sourcePanelAction.isEmpty()?ACTION_VIEW_INPUTS:cfg.sourcePanelAction;
   if(launchPanel(c,panel,action))return true;
  }
  return false;
 }

 /** The panel to fall back to: the configured one, else Cultraview's when its Live TV is bound. */
 static String fallbackPanel(String configuredPanel,String liveTvPackage){
  if(configuredPanel!=null && !configuredPanel.isEmpty())return configuredPanel;
  if("com.cultraview.livetv".equals(liveTvPackage))return CULTRAVIEW_PANEL;
  return "";
 }

 private static boolean launchPanel(Context c,String panel,String action){
  ComponentName cn=ComponentName.unflattenFromString(panel);
  if(cn==null)return false;
  try{
   ActivityInfo info=c.getPackageManager().getActivityInfo(cn,0);
   if(!info.exported)return false;
   c.startActivity(new Intent(action).setComponent(cn).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
   return true;
  }catch(PackageManager.NameNotFoundException|ActivityNotFoundException|SecurityException e){return false;}
 }
 private static boolean launch(Context c,Intent i,ResolveInfo r){if(r.activityInfo==null||!r.activityInfo.exported)return false;try{c.startActivity(new Intent(i).setComponent(new ComponentName(r.activityInfo.packageName,r.activityInfo.name)));return true;}catch(ActivityNotFoundException|SecurityException e){return false;}}
}
