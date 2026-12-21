package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.HashMap;
import java.util.Map;
import org.junit.Test;

/** Per-app rules, composite shortcuts, new actions, and the old storage format surviving. */
public class ButtonMapTest {
    private static Map<String, Object> stored(Object... kv) {
        Map<String, Object> all = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) all.put((String) kv[i], kv[i + 1]);
        return all;
    }

    @Test public void oldGlobalRulesStillParseAndFireEverywhere() {
        // Exactly what earlier versions wrote: nothing may be lost in the upgrade.
        Map<String, Object> all = stored(
                "map.176.1", "settings",
                "map.190.2", "app:com.teamsmart.videomanager.tv",
                "map.190.H", "control_center",
                "map.82.1", "ignore");
        ButtonMap.Rules rules = ButtonMap.parseRules(all);
        assertEquals(ButtonMap.parse(all), rules.global);
        assertTrue(rules.perApp.isEmpty());
        assertEquals("settings", ButtonMap.resolve(rules, 176, "1", "com.netflix.ninja"));
        assertEquals("settings", ButtonMap.resolve(rules, 176, "1", null));
        assertEquals("control_center", ButtonMap.resolve(rules, 190, "H", "com.gathin.tvhome"));
    }

    @Test public void perAppRuleFiresOnlyInsideItsApp() {
        ButtonMap.Rules rules = ButtonMap.parseRules(stored(
                "appmap.com.netflix.ninja.190.1", "mute"));
        assertEquals("mute", ButtonMap.resolve(rules, 190, "1", "com.netflix.ninja"));
        assertNull(ButtonMap.resolve(rules, 190, "1", "com.google.android.youtube.tv"));
        assertNull(ButtonMap.resolve(rules, 190, "1", "com.gathin.tvhome"));
        assertNull(ButtonMap.resolve(rules, 190, "1", null));
        // Outside its app the button is not ours at all: it must pass through untouched.
        assertTrue(ButtonMap.effective(rules, 190, "com.google.android.youtube.tv").isEmpty());
        assertEquals(1, ButtonMap.effective(rules, 190, "com.netflix.ninja").size());
    }

    @Test public void perAppRuleWinsOverGlobalAndGlobalCoversElsewhere() {
        ButtonMap.Rules rules = ButtonMap.parseRules(stored(
                "map.190.1", "app:com.teamsmart.videomanager.tv",
                "appmap.com.netflix.ninja.190.1", "quick_panel",
                "appmap.com.netflix.ninja.190.2", "sleep"));
        assertEquals("quick_panel", ButtonMap.resolve(rules, 190, "1", "com.netflix.ninja"));
        assertEquals("sleep", ButtonMap.resolve(rules, 190, "2", "com.netflix.ninja"));
        assertEquals("app:com.teamsmart.videomanager.tv",
                ButtonMap.resolve(rules, 190, "1", "com.google.android.youtube.tv"));
        assertNull(ButtonMap.resolve(rules, 190, "2", "com.google.android.youtube.tv"));
        assertEquals(2, ButtonMap.effective(rules, 190, "com.netflix.ninja").size());
        assertEquals(1, ButtonMap.effective(rules, 190, "com.google.android.youtube.tv").size());
    }

    @Test public void perAppKeyRoundTripsAndMalformedEntriesAreSkipped() {
        assertEquals("appmap.com.netflix.ninja.190.H",
                ButtonMap.key("com.netflix.ninja", 190, PressPattern.HOLD));
        assertEquals("map.190.1", ButtonMap.key(null, 190, PressPattern.SINGLE));
        ButtonMap.Rules rules = ButtonMap.parseRules(stored(
                "appmap.com.netflix.ninja.190.1", "mute",
                "appmap.bad pkg.190.1", "mute",
                "appmap.com.netflix.ninja.x.1", "mute",
                "appmap.com.netflix.ninja.190.9", "mute",
                "appmap.com.netflix.ninja.191.1", "rm -rf",
                "appmap.single.192.1", "mute"));
        assertEquals(1, rules.perApp.size());
        assertEquals("mute", ButtonMap.resolve(rules, 190, "1", "com.netflix.ninja"));
        assertNull(ButtonMap.resolve(rules, 191, "1", "com.netflix.ninja"));
    }

    @Test public void newFixedActionsAreValid() {
        for (String a : new String[]{"quick_panel", "mute", "sleep", "screensaver", "store"}) {
            assertEquals(a, ButtonMap.validAction(a));
        }
        assertNull(ButtonMap.validAction("power_off"));
        assertNull(ButtonMap.validAction("quickpanel"));
    }

    @Test public void compositeShortcutParsesAndRunsInOrder() {
        assertEquals("seq:home+mute", ButtonMap.validAction("seq:home+mute"));
        assertEquals("seq:app:com.netflix.ninja+mute+quick_panel",
                ButtonMap.validAction("seq:app:com.netflix.ninja+mute+quick_panel"));
        assertEquals(java.util.Arrays.asList("home", "mute"), ButtonMap.steps("seq:home+mute"));
        assertEquals(java.util.Collections.singletonList("mute"), ButtonMap.steps("mute"));
        assertTrue(ButtonMap.steps(null).isEmpty());
        ButtonMap.Rules rules = ButtonMap.parseRules(stored(
                "map.82.H", "seq:home+screensaver",
                "appmap.com.netflix.ninja.82.H", "seq:mute+sleep"));
        assertEquals("seq:home+screensaver", ButtonMap.resolve(rules, 82, "H", "com.gathin.tvhome"));
        assertEquals("seq:mute+sleep", ButtonMap.resolve(rules, 82, "H", "com.netflix.ninja"));
    }

    @Test public void ignoreIsNeverOfferedAsCompositeStep() {
        // The picker offers only isCompositeStep actions, so choosing "ignore" inside a
        // composite (which would invalidate and silently drop the rule) cannot happen.
        assertTrue(!ButtonMap.isCompositeStep("ignore"));
        assertTrue(!ButtonMap.isCompositeStep("seq:home+mute"));
        assertTrue(!ButtonMap.isCompositeStep(null));
        assertTrue(!ButtonMap.isCompositeStep("unknown_action"));
        for (String a : ButtonMap.FIXED_ACTIONS) {
            assertEquals(!"ignore".equals(a), ButtonMap.isCompositeStep(a));
        }
        assertTrue(ButtonMap.isCompositeStep("app:com.netflix.ninja"));
        // Four steps is the cap the UI now allows; a fifth is still rejected.
        assertEquals("seq:home+back+mute+sleep",
                ButtonMap.validAction("seq:home+back+mute+sleep"));
    }

    @Test public void badCompositesAreRejected() {
        assertNull(ButtonMap.validAction("seq:mute"));                    // one step is not composite
        assertNull(ButtonMap.validAction("seq:mute+seq:home+back"));      // no nesting
        assertNull(ButtonMap.validAction("seq:mute+ignore"));             // a no-op step
        assertNull(ButtonMap.validAction("seq:mute+unknown_action"));
        assertNull(ButtonMap.validAction("seq:mute+"));
        assertNull(ButtonMap.validAction("seq:"));
        assertNull(ButtonMap.validAction("seq:home+back+mute+sleep+store"));  // over the cap
    }
}
