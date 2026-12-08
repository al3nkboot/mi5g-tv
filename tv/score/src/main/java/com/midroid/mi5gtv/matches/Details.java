package com.midroid.mi5gtv.matches;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Mi5G 2.7 (issue Mi5G Score 2.2.3 parity): the parts of ESPN's summary JSON the match screen shows
 * besides events and team stats — line-ups with photos, the man of the match, the commentary, the
 * previous meetings and the red cards. Every parser is pure and tolerant: a missing block is an empty
 * list, never an exception.
 */
final class Details {
    private Details() {}

    static final class Player {
        final String id, name, team, jersey, position, photo;
        final double rating;
        final List<String[]> stats;

        Player(String id, String name, String team, String jersey, String position, String photo,
               double rating, List<String[]> stats) {
            this.id = id; this.name = name; this.team = team; this.jersey = jersey;
            this.position = position; this.photo = photo; this.rating = rating; this.stats = stats;
        }

        boolean rated() { return rating > 0; }

        String ratingText() { return rated() ? String.format(Locale.US, "%.1f", rating) : ""; }

        String line() {
            String head = jersey.isEmpty() ? name : jersey + "  " + name;
            return position.isEmpty() ? head : head + "  ·  " + position;
        }
    }

    /** Every player both teams listed, in the order ESPN gives them. */
    static List<Player> rosters(String json) {
        List<Player> out = new ArrayList<>();
        try {
            JSONArray groups = new JSONObject(json).optJSONArray("rosters");
            for (int i = 0; groups != null && i < groups.length(); i++) {
                JSONObject group = groups.getJSONObject(i);
                JSONObject team = group.optJSONObject("team");
                String teamName = team == null ? "" : MainActivity.translateTeamName(
                        team.optString("displayName", team.optString("name", "")));
                JSONArray roster = group.optJSONArray("roster");
                for (int k = 0; roster != null && k < roster.length() && k < 60; k++) {
                    JSONObject row = roster.getJSONObject(k);
                    JSONObject a = row.optJSONObject("athlete");
                    if (a == null) continue;
                    String name = a.optString("displayName", a.optString("shortName", "")).trim();
                    if (name.isEmpty()) continue;
                    String photo = "";
                    JSONObject head = a.optJSONObject("headshot");
                    if (head != null) photo = head.optString("href", "");
                    String position = "";
                    JSONObject pos = a.optJSONObject("position");
                    if (pos != null) position = pos.optString("abbreviation", pos.optString("displayName", ""));
                    double rating = -1;
                    List<String[]> stats = new ArrayList<>();
                    JSONArray st = row.optJSONArray("stats");
                    for (int s = 0; st != null && s < st.length(); s++) {
                        JSONObject stat = st.getJSONObject(s);
                        String key = stat.optString("name", "");
                        String value = stat.optString("displayValue", stat.optString("value", ""));
                        if ("rating".equals(key)) {
                            try { rating = Double.parseDouble(value.trim()); } catch (NumberFormatException ignored) { }
                            continue;
                        }
                        if (!key.isEmpty() && !value.isEmpty()) stats.add(new String[] {statLabel(key), value});
                    }
                    out.add(new Player(a.optString("id", ""), name, teamName, a.optString("jersey", ""),
                            position, photo, rating, stats));
                }
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    /** The best rated player on the pitch; null when ESPN published no ratings. */
    static Player manOfTheMatch(String json) {
        Player best = null;
        for (Player p : rosters(json)) {
            if (!p.rated()) continue;
            if (best == null || p.rating > best.rating) best = p;
        }
        return best;
    }

    /** "45'  Text": the running commentary, newest first, as ESPN publishes it. */
    static List<String> commentary(String json) {
        List<String> out = new ArrayList<>();
        try {
            JSONArray a = new JSONObject(json).optJSONArray("commentary");
            for (int i = 0; a != null && i < a.length() && out.size() < 80; i++) {
                JSONObject c = a.getJSONObject(i);
                String text = c.optString("text", "");
                JSONObject play = c.optJSONObject("play");
                if (text.isEmpty() && play != null) text = play.optString("text", "");
                text = text.trim();
                if (text.isEmpty()) continue;
                JSONObject time = c.optJSONObject("time");
                String clock = time == null ? "" : time.optString("displayValue", "");
                out.add(clock.isEmpty() ? text : clock + "  " + text);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    /** "2025  2 - 1": the previous meetings, with team names where the summary names the teams. */
    static List<String> headToHead(String json) {
        List<String> out = new ArrayList<>();
        try {
            JSONObject root = new JSONObject(json);
            Map<String, String> names = teamNames(root);
            JSONArray games = root.optJSONArray("headToHeadGames");
            for (int i = 0; games != null && i < games.length() && out.size() < 20; i++) {
                JSONObject g = games.getJSONObject(i);
                String season = g.optString("seasonYear", "");
                if (season.isEmpty()) season = g.optString("gameDate", "").split("-")[0];
                String home = names.getOrDefault(g.optString("homeTeamId", ""), "");
                String away = names.getOrDefault(g.optString("awayTeamId", ""), "");
                String hs = g.optString("homeTeamScore", "0"), as = g.optString("awayTeamScore", "0");
                String where = home.isEmpty() && away.isEmpty() ? "" : home + " × " + away + "  ";
                out.add(season + "  " + where + hs + " - " + as);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    /** Red cards per side, {home, away}, from the key events and the competition details. */
    static int[] redCards(String json) {
        int[] out = new int[2];
        try {
            JSONObject root = new JSONObject(json);
            Map<String, Integer> side = teamSides(root);
            JSONArray events = root.optJSONArray("keyEvents");
            for (int i = 0; events != null && i < events.length(); i++) {
                JSONObject e = events.getJSONObject(i);
                JSONObject type = e.optJSONObject("type");
                String text = type == null ? "" : type.optString("text", "").toLowerCase(Locale.ROOT);
                if (!text.contains("red") || text.contains("yellow")) continue;
                JSONObject team = e.optJSONObject("team");
                Integer s = team == null ? null : side.get(team.optString("id", ""));
                if (s != null) out[s]++;
            }
            JSONArray details = root.optJSONArray("details");
            for (int i = 0; details != null && i < details.length(); i++) {
                JSONObject d = details.getJSONObject(i);
                if (!d.optBoolean("redCard", false)) continue;
                JSONObject team = d.optJSONObject("team");
                Integer s = team == null ? null : side.get(team.optString("id", ""));
                if (s != null) out[s]++;
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    /** ESPN's stat keys in Arabic where the name is known, as published otherwise. */
    static String statLabel(String key) {
        switch (key) {
            case "rating": return "التقييم";
            case "totalGoals": return "الأهداف";
            case "goalAssists": return "صناعة الأهداف";
            case "totalShots": return "التسديدات";
            case "shotsOnTarget": return "على المرمى";
            case "appearances": return "المشاركات";
            case "minutesPlayed": return "دقائق اللعب";
            case "foulsCommitted": return "الأخطاء";
            case "foulsSuffered": return "أخطاء عليه";
            case "yellowCards": return "بطاقات صفراء";
            case "redCards": return "بطاقات حمراء";
            case "saves": return "التصديات";
            case "tackles": return "التدخلات";
            case "accuratePasses": return "تمريرات صحيحة";
            case "totalPasses": return "التمريرات";
            case "offsides": return "التسلل";
            case "ownGoals": return "أهداف عكسية";
            default: return key;
        }
    }

    private static JSONArray competitors(JSONObject root) {
        JSONObject header = root.optJSONObject("header");
        JSONArray comps = header == null ? root.optJSONArray("competitions")
                : header.optJSONArray("competitions");
        return comps == null || comps.length() == 0 ? null : comps.optJSONObject(0) == null ? null
                : comps.optJSONObject(0).optJSONArray("competitors");
    }

    private static Map<String, String> teamNames(JSONObject root) {
        Map<String, String> out = new LinkedHashMap<>();
        JSONArray cs = competitors(root);
        for (int i = 0; cs != null && i < cs.length(); i++) {
            JSONObject c = cs.optJSONObject(i);
            if (c == null) continue;
            JSONObject team = c.optJSONObject("team");
            if (team == null) continue;
            out.put(team.optString("id", ""),
                    MainActivity.translateTeamName(team.optString("displayName", team.optString("name", ""))));
        }
        return out;
    }

    /** Team id to 0 for the home side and 1 for the away side. */
    private static Map<String, Integer> teamSides(JSONObject root) {
        Map<String, Integer> out = new LinkedHashMap<>();
        JSONArray cs = competitors(root);
        for (int i = 0; cs != null && i < cs.length(); i++) {
            JSONObject c = cs.optJSONObject(i);
            if (c == null) continue;
            JSONObject team = c.optJSONObject("team");
            if (team == null) continue;
            String where = c.optString("homeAway", i == 0 ? "home" : "away");
            out.put(team.optString("id", ""), "home".equalsIgnoreCase(where) ? 0 : 1);
        }
        return out;
    }
}
