package tv.cleanyour.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Home-screen entry to the remote: the launcher shortcut (res/xml/shortcuts.xml) and the widget
 * below both send this one explicit action to MainActivity. It is not a browsable deep link and
 * carries no extras; it only asks AppRoot to open the remote for the most recently seen saved TV
 * (the same TV resolveStart would pick), or leaves the normal start screen when no TV is saved.
 */
object RemoteEntry {
    const val ACTION_OPEN_REMOTE = "tv.cleanyour.app.action.OPEN_REMOTE"

    fun isOpenRemote(action: String?): Boolean = action == ACTION_OPEN_REMOTE

    /** The most recently seen saved TV, as (id, lastSeenAt) pairs; null when none is saved. */
    fun targetTvId(candidates: List<Pair<String, Long>>): String? =
        candidates.maxByOrNull { it.second }?.first
}

/** A remote request from the shortcut or widget, taken once by AppRoot (like PendingConnect). */
object PendingRemote {
    val requested = MutableStateFlow(false)

    fun offer(action: String?): Boolean {
        if (!RemoteEntry.isOpenRemote(action)) return false
        requested.value = true
        return true
    }
}

/**
 * The back stack after a shortcut/widget tap: the TV's Manage under its remote, so Back lands
 * where the full setup is (the existing "remoteonly" route's shape). No saved TV, or already on
 * that TV's remote: the stack is left as it is. Returns whether the remote is now on top.
 */
internal fun applyRemote(stack: MutableList<androidx.navigation3.runtime.NavKey>, tvId: String?): Boolean {
    if (tvId == null) return false
    if (stack.lastOrNull() == Dest.Remote(tvId)) return true
    stack.clear()
    stack.add(Dest.Manage(tvId))
    stack.add(Dest.Remote(tvId))
    return true
}

/**
 * The home-screen widget: one tap opens the remote. Exported only so the system widget host can
 * ask for updates; onUpdate reads nothing from the intent and only rebuilds the tap target.
 * Text is set from the app's own language choice (Arabic by default), not the host's locale.
 */
class RemoteWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val localized = ArabicLocale.wrap(context)
        val open = Intent(context, MainActivity::class.java)
            .setAction(RemoteEntry.ACTION_OPEN_REMOTE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val tap = PendingIntent.getActivity(
            context, 0, open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        for (id in ids) {
            val views = RemoteViews(context.packageName, R.layout.widget_remote)
            views.setTextViewText(R.id.widget_remote_title, localized.getString(R.string.app_remote_widget_title))
            views.setTextViewText(R.id.widget_remote_sub, localized.getString(R.string.app_remote_widget_sub))
            views.setOnClickPendingIntent(R.id.widget_remote_root, tap)
            manager.updateAppWidget(id, views)
        }
    }
}
