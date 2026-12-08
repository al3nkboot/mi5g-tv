package com.midroid.mi5gtv.matches;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;

/**
 * One match: the score with its red cards, the man of the match, both line-ups with photos, the
 * commentary, the previous meetings, then goals, cards, substitutions and the team statistics.
 */
public class MatchActivity extends Activity {
    private final Handler main = new Handler(Looper.getMainLooper());
    private LinearLayout body;
    private TextView status;
    private LinearLayout actions;
    TextView remindBtn, pinBtn;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout page = Screens.page(this, getIntent().getStringExtra("title"), getIntent().getStringExtra("league"));
        status = Screens.text(this, "جاري التحميل…", 15, 0xCCFFFFFF, false);
        actions = actionsRow();
        if (actions.getChildCount() > 0) page.addView(actions);
        page.addView(status);
        ScrollView sv = new ScrollView(this);
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        sv.addView(body);
        page.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(page);
        String slug = getIntent().getStringExtra("slug"), event = getIntent().getStringExtra("event");
        if (slug == null || event == null || !slug.matches("[a-z0-9.]+") || !event.matches("\\d+")) { finish(); return; }
        new Thread(() -> {
            String json = Espn.get(Espn.SITE + slug + "/summary?event=" + event);
            if (json == null) { main.post(() -> status.setText("لا يوجد اتصال بالإنترنت")); return; }
            Loaded l = new Loaded();
            l.live = Football.fromSummary(json);
            l.red = Details.redCards(json);
            l.events = Espn.keyEvents(json);
            l.stats = Espn.stats(json);
            l.squad = Details.rosters(json);
            l.motm = Details.manOfTheMatch(json);
            l.commentary = Details.commentary(json);
            l.headToHead = Details.headToHead(json);
            main.post(() -> show(l));
        }).start();
    }

    static final class Loaded {
        Football.Live live;
        int[] red = new int[2];
        List<String> events = new ArrayList<>(), commentary = new ArrayList<>(), headToHead = new ArrayList<>();
        List<String[]> stats = new ArrayList<>();
        List<Details.Player> squad = new ArrayList<>();
        Details.Player motm;
    }

    void show(Loaded l) {
        body.removeAllViews();
        boolean empty = l.events.isEmpty() && l.stats.isEmpty() && l.squad.isEmpty()
                && l.commentary.isEmpty() && l.headToHead.isEmpty();
        status.setText(empty ? "لا توجد تفاصيل لهذه المباراة بعد" : "");

        addScore(l);
        addManOfTheMatch(l.motm);
        addSquad(l.squad, l.motm);
        section("التعليق", l.commentary);
        section("المواجهات السابقة", l.headToHead);

        if (!l.events.isEmpty()) body.addView(head("أحداث المباراة"));
        for (String e : l.events) {
            TextView t = Screens.text(this, e, 17, 0xFFFFFFFF, false);
            t.setPadding(Screens.dp(this, 14), Screens.dp(this, 6), Screens.dp(this, 14), Screens.dp(this, 6));
            Screens.focusable(t);
            body.addView(t, gap());
        }
        if (!l.stats.isEmpty()) body.addView(head("الإحصائيات"));
        for (String[] s : l.stats) {
            LinearLayout r = Screens.row(this, new String[] {s[1], s[0], s[2]}, new float[] {1, 2, 1}, 0xFFFFFFFF, false);
            Screens.focusable(r);
            body.addView(r, gap());
        }
        if (actions.getChildCount() > 0) actions.getChildAt(0).requestFocus();
        else if (body.getChildCount() > 0) body.getChildAt(0).requestFocus();
    }

    /** The score, with one red-card count on each side when a side went a man down. */
    private void addScore(Loaded l) {
        if (l.live == null) return;
        String score;
        if ("pre".equals(l.live.state)) score = l.live.home + " × " + l.live.away;
        else score = l.live.home + "  " + l.live.homeScore + " - " + l.live.awayScore + "  " + l.live.away;
        if ("in".equals(l.live.state) && !l.live.clock.isEmpty()) score = score + "   " + l.live.clock;
        if (l.red[0] > 0) score = score + "   🟥" + l.red[0] + " " + l.live.home;
        if (l.red[1] > 0) score = score + "   🟥" + l.red[1] + " " + l.live.away;
        TextView t = Screens.text(this, score, 22, 0xFFFFFFFF, true);
        t.setPadding(Screens.dp(this, 14), Screens.dp(this, 6), Screens.dp(this, 14), Screens.dp(this, 10));
        body.addView(t);
    }

    private void addManOfTheMatch(Details.Player p) {
        if (p == null) return;
        body.addView(head("⭐ لاعب المباراة"));
        body.addView(playerRow(p, true), gap());
    }

    /** Both line-ups under their team names, the man of the match marked where he appears. */
    private void addSquad(List<Details.Player> squad, Details.Player motm) {
        if (squad.isEmpty()) return;
        body.addView(head("التشكيلتان"));
        String team = null;
        for (Details.Player p : squad) {
            if (!p.team.equals(team)) {
                team = p.team;
                TextView t = Screens.text(this, team, 17, 0xFFD4AF37, true);
                t.setPadding(0, Screens.dp(this, 10), 0, Screens.dp(this, 2));
                body.addView(t);
            }
            boolean star = motm != null && !motm.name.isEmpty() && motm.name.equals(p.name);
            body.addView(playerRow(p, star), gap());
        }
    }

    private LinearLayout playerRow(Details.Player p, boolean star) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setFocusable(true);
        row.setClickable(true);
        row.setPadding(Screens.dp(this, 12), Screens.dp(this, 4), Screens.dp(this, 12), Screens.dp(this, 4));
        int px = Screens.dp(this, 40);
        ImageView photo = new ImageView(this);
        photo.setTag(p.photo);
        photo.setBackground(Screens.round(this, 0x22FFFFFF, 0));
        row.addView(photo, new LinearLayout.LayoutParams(px, px));
        Photos.into(photo, p.photo, 96);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(Screens.dp(this, 12), 0, 0, 0);
        texts.addView(Screens.text(this, (star ? "⭐ " : "") + p.line(), 16, 0xFFFFFFFF, star));
        String tail = p.ratingText();
        if (!tail.isEmpty()) {
            texts.addView(Screens.text(this, "التقييم  " + tail, 14, 0xFFD4AF37, false));
        }
        row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));
        row.setOnClickListener(v -> openPlayer(p, star));
        Screens.focusable(row);
        return row;
    }

    private void openPlayer(Details.Player p, boolean star) {
        Intent in = new Intent(this, PlayerActivity.class);
        in.putExtra("name", p.name).putExtra("team", p.team).putExtra("jersey", p.jersey)
                .putExtra("position", p.position).putExtra("photo", p.photo)
                .putExtra("rating", p.ratingText()).putExtra("motm", star);
        JSONArray stats = new JSONArray();
        for (String[] s : p.stats) {
            JSONArray pair = new JSONArray();
            pair.put(s[0]);
            pair.put(s[1]);
            stats.put(pair);
        }
        in.putExtra("stats", stats.toString());
        startActivity(in);
    }

    private void section(String title, List<String> lines) {
        if (lines.isEmpty()) return;
        body.addView(head(title));
        for (String line : lines) {
            TextView t = Screens.text(this, line, 16, 0xFFFFFFFF, false);
            t.setPadding(Screens.dp(this, 14), Screens.dp(this, 5), Screens.dp(this, 14), Screens.dp(this, 5));
            Screens.focusable(t);
            body.addView(t, gap());
        }
    }

    private TextView head(String title) {
        TextView h = Screens.text(this, title, 19, 0xFFD4AF37, true);
        h.setPadding(0, Screens.dp(this, 14), 0, Screens.dp(this, 4));
        return h;
    }

    /** M6: remind me before kick-off (upcoming matches) and pin the score in a corner over any app (not finished). */
    private LinearLayout actionsRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, Screens.dp(this, 10), 0, Screens.dp(this, 6));
        final android.content.Intent in = getIntent();
        final String event = in.getStringExtra("event"), slug = in.getStringExtra("slug");
        final String state = in.getStringExtra("state") == null ? "" : in.getStringExtra("state");
        final long kickoff = in.getLongExtra("kickoff", -1);
        if (event == null || slug == null) return row;
        final String home = in.getStringExtra("home") == null ? "" : in.getStringExtra("home");
        final String away = in.getStringExtra("away") == null ? "" : in.getStringExtra("away");
        final String league = in.getStringExtra("league") == null ? "" : in.getStringExtra("league");
        if ("pre".equals(state) && Football.remindAt(kickoff, System.currentTimeMillis()) > 0) {
            remindBtn = button(row, getString(Reminders.has(this, event) ? R.string.score_remind_off : R.string.score_remind_on));
            remindBtn.setOnClickListener(v -> {
                if (Reminders.has(this, event)) {
                    Reminders.remove(this, event);
                    remindBtn.setText(R.string.score_remind_on);
                    toast(getString(R.string.score_remind_cleared));
                } else if (Reminders.add(this, new Reminders.Item(event, slug, home, away, league, kickoff))) {
                    remindBtn.setText(R.string.score_remind_off);
                    toast(getString(R.string.score_remind_set, Football.REMIND_BEFORE_MIN));
                }
            });
        }
        if (!"post".equals(state)) {
            pinBtn = button(row, getString(event.equals(CornerService.pinned(this)) ? R.string.score_unpin : R.string.score_pin));
            pinBtn.setOnClickListener(v -> {
                if (event.equals(CornerService.pinned(this))) {
                    CornerService.unpin(this);
                    pinBtn.setText(R.string.score_pin);
                } else if (CornerService.pin(this, slug, event, league, home + " × " + away)) {
                    pinBtn.setText(R.string.score_unpin);
                    toast(getString(R.string.score_pinned));
                } else {
                    toast(getString(R.string.score_overlay_needed));
                }
            });
        }
        return row;
    }

    private TextView button(LinearLayout row, String label) {
        TextView t = Screens.text(this, label, 16, 0xFFFFFFFF, true);
        t.setPadding(Screens.dp(this, 18), Screens.dp(this, 8), Screens.dp(this, 18), Screens.dp(this, 8));
        Screens.focusable(t);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMarginEnd(Screens.dp(this, 10));
        row.addView(t, lp);
        return t;
    }

    private void toast(String s) { android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_LONG).show(); }

    private LinearLayout.LayoutParams gap() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Screens.dp(this, 5);
        return lp;
    }
}
