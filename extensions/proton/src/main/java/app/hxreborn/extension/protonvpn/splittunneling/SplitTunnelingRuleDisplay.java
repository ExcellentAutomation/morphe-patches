/*
 * Copyright © 2026 hxreborn
 * https://github.com/hxreborn/morphe-patches
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, version 3.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to
 * this code.
 */
package app.hxreborn.extension.protonvpn.splittunneling;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import app.morphe.extension.shared.Utils;

import app.hxreborn.extension.protonvpn.settings.VpnSettings;

/**
 * TEMPORARY trial: rule-controlled apps shown greyed and tagged in Proton's own
 * split tunneling apps list. Revert this class and its patch hooks to remove.
 */
@SuppressWarnings("unused")
public final class SplitTunnelingRuleDisplay {

    private static final float RULE_ALPHA = 0.45f;

    private static Map<String, String> cachedTags;

    private static String cachedKey;

    private static Set<String> originalManual = Collections.emptySet();

    private static Set<String> includedManual = Collections.emptySet();

    private static Set<String> excludedManual = Collections.emptySet();

    private static boolean includedManualKnown;

    private static boolean excludedManualKnown;

    private static boolean diagnosticShown;

    private static boolean activityDiagnosticShown;

    private static boolean rowDiagnosticShown;

    private static boolean itemDiagnosticShown;

    private static boolean failureDiagnosticShown;

    private static int constructorCalls;

    private static int siteCalls;

    private static int listCalls;

    private static int rowCalls;

    private static final Set<String> taggedIds = new LinkedHashSet<>();

    private SplitTunnelingRuleDisplay() {

    }

    // TEMPORARY diagnostic A: hooked into the apps activity onCreate, whose
    // class name is retained in the manifest. If this toast does not appear,
    // the patched bundle is not the one running.
    public static synchronized void activityOpened(Object activity) {
        Log.i(VpnSettings.LOG_TAG, "Rule display trial: apps activity opened");
        if (activityDiagnosticShown) {
            return;
        }
        activityDiagnosticShown = true;
        final int rule = SplitTunnelingRuleSettings.isActive() ? rulePackages().size() : 0;
        Utils.showToastLong("Rule display A: apps list opened, rule " + rule);
        // TEMPORARY diagnostic E: if nothing was tagged a few seconds after
        // the list opened, say which hooks ran at all. Zero everywhere means
        // the item/state/row anchors all missed (inlined or stripped); list
        // calls with no tags means the items reaching the list are not the
        // shape or ids expected.
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            synchronized (SplitTunnelingRuleDisplay.class) {
                if (failureDiagnosticShown || !taggedIds.isEmpty()) {
                    return;
                }
                failureDiagnosticShown = true;
                Utils.showToastLong("Rule display E: tagged 0, constructor " + constructorCalls
                        + ", site " + siteCalls + ", list " + listCalls + ", row " + rowCalls);
            }
        }, 4000);
    }

    public static synchronized List<String> displayIncludedApps(List<String> stored) {
        includedManual = new LinkedHashSet<>(stored);
        includedManualKnown = true;
        return displayApps(stored);
    }

    public static synchronized List<String> displayExcludedApps(List<String> stored) {
        excludedManual = new LinkedHashSet<>(stored);
        excludedManualKnown = true;
        return displayApps(stored);
    }

    private static List<String> displayApps(List<String> stored) {
        if (!SplitTunnelingRuleSettings.isActive()) {
            diagnostic(stored.size(), 0, stored.size());
            return stored;
        }
        final Set<String> rulePackages = rulePackages();
        final List<String> display = new ArrayList<>(stored);
        for (String packageName : rulePackages) {
            if (!display.contains(packageName)) {
                display.add(packageName);
            }
        }
        diagnostic(stored.size(), rulePackages.size(), display.size());
        return display;
    }

    public static synchronized List<String> saveIncludedApps(List<String> current) {
        return includedManualKnown ? saveApps(current, includedManual) : current;
    }

    public static synchronized List<String> saveExcludedApps(List<String> current) {
        return excludedManualKnown ? saveApps(current, excludedManual) : current;
    }

    private static List<String> saveApps(List<String> current, Set<String> manual) {
        if (!SplitTunnelingRuleSettings.isActive()) {
            return current;
        }
        return saveSelected(current, manual, rulePackages());
    }

    private static Set<String> rulePackages() {
        // Union the saved matches as well as the scanned tags, so a scan
        // that misses or fails cannot hide rule apps from the list.
        final Set<String> rulePackages = new LinkedHashSet<>(SplitTunnelingRuleSettings.matchedApps());
        rulePackages.addAll(ruleTags().keySet());
        return rulePackages;
    }

    public static synchronized Set<String> displaySelected(Set<String> stored) {
        if (!SplitTunnelingRuleSettings.isActive()) {
            originalManual = Collections.emptySet();
            diagnostic(stored.size(), 0, stored.size());
            return stored;
        }
        originalManual = new LinkedHashSet<>(stored);
        final Set<String> rulePackages = rulePackages();
        final Set<String> display = displaySelected(stored, rulePackages);
        diagnostic(stored.size(), rulePackages.size(), display.size());
        return display;
    }

    // TEMPORARY diagnostic: one toast per process so a test report can tell
    // whether this hook ran at all and what it computed.
    private static void diagnostic(int stored, int rule, int display) {
        Log.i(VpnSettings.LOG_TAG, "Rule display trial: stored=" + stored + " rule=" + rule + " display=" + display);
        if (diagnosticShown) {
            return;
        }
        diagnosticShown = true;
        Utils.showToastLong("Rule display B: stored " + stored + ", rule " + rule + ", shown " + display);
    }

    static Set<String> displaySelected(Set<String> stored, Set<String> rulePackages) {
        final Set<String> display = new LinkedHashSet<>(stored);
        display.addAll(rulePackages);
        return display;
    }

    public static synchronized List<String> saveSelected(List<String> current) {
        if (!SplitTunnelingRuleSettings.isActive()) {
            return current;
        }
        return saveSelected(current, originalManual, ruleTags().keySet());
    }

    static List<String> saveSelected(List<String> current, Set<String> manual, Set<String> rulePackages) {
        final List<String> saved = new ArrayList<>();
        for (String packageName : current) {
            if (!rulePackages.contains(packageName) || manual.contains(packageName)) {
                saved.add(packageName);
            }
        }
        return saved;
    }

    public static synchronized boolean isRuleControlled(String packageName) {
        // Saved matches count too, not only the scanned tags: the union that
        // selected these apps uses both, so the row check must as well.
        return packageName != null && SplitTunnelingRuleSettings.isActive()
                && rulePackages().contains(packageName);
    }

    static String ruleTag(String packageName) {
        final String tag = ruleTags().get(packageName);
        return (tag != null) ? tag : "Rule";
    }

    // TEMPORARY diagnostic C: proves the row hook ran on a rule-controlled
    // row, separate from toasts A and B proving selection.
    private static synchronized void rowDiagnostic(String packageName) {
        Log.i(VpnSettings.LOG_TAG, "Rule display trial: rule row " + packageName);
        if (rowDiagnosticShown) {
            return;
        }
        rowDiagnosticShown = true;
        Utils.showToastLong("Rule display C: rule row " + packageName);
    }

    /**
     * Data-level tag, hooked into the labeled item constructor: the label
     * itself carries the tag, so it shows even if the row composable hook
     * misses. Toast D is long and once per process, unmissable.
     */
    public static synchronized String taggedLabel(String id, String label) {
        constructorCalls++;
        if (label == null || !isRuleControlled(id)) {
            return label;
        }
        final String tag = "  [" + ruleTag(id) + "]";
        taggedIds.add(id);
        if (!itemDiagnosticShown) {
            itemDiagnosticShown = true;
            Utils.showToastLong("Rule display D: tagged " + taggedIds.size()
                    + " items, first " + id + tag);
        }
        return label.endsWith(tag) ? label : label + tag;
    }

    /**
     * Tags an item in place after construction, hooked at construction
     * sites. Covers builds where the constructor itself is inlined or its
     * shape anchor misses, since the call site still creates the item.
     */
    public static synchronized void tagItemInPlace(Object item) {
        siteCalls++;
        final String id = itemId(item);
        if (id == null || !isRuleControlled(id)) {
            return;
        }
        final String tag = "  [" + ruleTag(id) + "]";
        try {
            final Field label = stringField(item, 1);
            if (label != null) {
                label.setAccessible(true);
                final Object value = label.get(item);
                if (value instanceof String && !((String) value).endsWith(tag)) {
                    label.set(item, value + tag);
                }
            }
            final Object icon = itemField(item, Drawable.class);
            if (icon instanceof Drawable) {
                ((Drawable) icon).mutate().setAlpha(115);
            }
        } catch (ReflectiveOperationException | RuntimeException ex) {
            Log.w(VpnSettings.LOG_TAG, "Could not tag a rule-controlled app item in place", ex);
            return;
        }
        taggedIds.add(id);
        if (!itemDiagnosticShown) {
            itemDiagnosticShown = true;
            Utils.showToastLong("Rule display D: tagged " + taggedIds.size()
                    + " items, first " + id + tag);
        }
    }

    /**
     * Tags every rule-controlled item in a list in place. Hooked at the
     * view-state constructors and at list-returning load methods, the last
     * points before rendering: if the item constructor and row composable
     * were inlined away, the state lists still carry the actual items the
     * lazy list renders. Returns how many items were mutated.
     */
    public static synchronized int tagItemsInList(Object list) {
        listCalls++;
        if (!(list instanceof List) || !SplitTunnelingRuleSettings.isActive()) {
            return 0;
        }
        int mutated = 0;
        String first = null;
        for (Object item : (List<?>) list) {
            if (item == null || !hasItemShape(item)) {
                continue;
            }
            final String id = itemId(item);
            if (id == null || !isRuleControlled(id)) {
                continue;
            }
            final String tag = "  [" + ruleTag(id) + "]";
            try {
                final Field label = stringField(item, 1);
                boolean changed = false;
                if (label != null) {
                    label.setAccessible(true);
                    final Object value = label.get(item);
                    if (value instanceof String && !((String) value).endsWith(tag)) {
                        label.set(item, value + tag);
                        changed = true;
                    }
                }
                final Object icon = itemField(item, Drawable.class);
                if (icon instanceof Drawable) {
                    ((Drawable) icon).mutate().setAlpha(115);
                    changed = true;
                }
                if (changed) {
                    mutated++;
                    taggedIds.add(id);
                    if (first == null) {
                        first = id;
                    }
                }
            } catch (ReflectiveOperationException | RuntimeException ex) {
                Log.w(VpnSettings.LOG_TAG, "Could not tag a rule-controlled item in a list", ex);
            }
        }
        if (mutated > 0 && !itemDiagnosticShown) {
            itemDiagnosticShown = true;
            Utils.showToastLong("Rule display D: tagged " + mutated + " items in list, first " + first);
        }
        Log.i(VpnSettings.LOG_TAG, "Rule display trial: list tag mutated=" + mutated
                + " taggedTotal=" + taggedIds.size());
        return mutated;
    }

    // The labeled item shape: id and label strings, icon resource, icon
    // drawable. Other list element types reaching a broad hook are skipped.
    private static boolean hasItemShape(Object item) {
        int strings = 0;
        boolean hasInt = false;
        boolean hasDrawable = false;
        for (Field field : item.getClass().getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers())) {
                continue;
            }
            if (field.getType() == String.class) {
                strings++;
            } else if (field.getType() == int.class) {
                hasInt = true;
            } else if (field.getType() == Drawable.class) {
                hasDrawable = true;
            }
        }
        return strings == 2 && hasInt && hasDrawable;
    }

    /** True when the item is rule-controlled, so add/remove must do nothing. */
    public static synchronized boolean shouldBlockItemAction(Object item) {
        final String id = itemId(item);
        final boolean block = id != null && isRuleControlled(id);
        if (block) {
            rowDiagnostic(id);
        }
        return block;
    }

    /** Fades the icon at data level, so grey shows even without the row hook. */
    public static Object greyIcon(String id, Object icon) {
        if (icon == null || !isRuleControlled(id)) {
            return icon;
        }
        try {
            final Drawable faded = ((Drawable) icon).mutate();
            faded.setAlpha(115);
            return faded;
        } catch (RuntimeException ex) {
            Log.w(VpnSettings.LOG_TAG, "Could not fade a rule-controlled app icon", ex);
            return icon;
        }
    }

    /** Returns the item unchanged, or a dummy with an empty id so removal is a no-op. */
    public static Object guardRemoveItem(Object item) {
        final String id = itemId(item);
        if (id == null || !isRuleControlled(id)) {
            return item;
        }
        try {
            final Constructor<?> constructor = item.getClass()
                .getConstructor(String.class, String.class, int.class, Drawable.class);
            return constructor.newInstance("", itemLabel(item), 0, null);
        } catch (ReflectiveOperationException ex) {
            Log.w(VpnSettings.LOG_TAG, "Could not guard a rule-controlled app row", ex);
            return item;
        }
    }

    /**
     * Wraps the row action so tapping a rule-controlled app does nothing.
     * Other rows keep the original action untouched.
     */
    public static Object guardRowAction(Object item, Object action) {
        final String id = itemId(item);
        if (action == null || id == null || !isRuleControlled(id)) {
            return action;
        }
        rowDiagnostic(id);
        try {
            final Class<?> function = Class.forName("kotlin.jvm.functions.Function0");
            if (!function.isInstance(action)) {
                return action;
            }
            return Proxy.newProxyInstance(action.getClass().getClassLoader(), new Class<?>[] {function},
                    (proxy, method, args) -> null);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            Log.w(VpnSettings.LOG_TAG, "Could not guard a rule-controlled app row action", ex);
            return action;
        }
    }

    /** Returns a copy of the item with the rule tag appended to its label. */
    public static synchronized Object taggedItem(Object item) {
        rowCalls++;
        final String id = itemId(item);
        if (id == null || !isRuleControlled(id)) {
            return item;
        }
        final String taggedLabel = itemLabel(item) + "  [" + ruleTag(id) + "]";
        try {
            // Declared constructor, any visibility: release builds may make
            // the data-class constructor non-public.
            final Constructor<?> constructor = item.getClass()
                .getDeclaredConstructor(String.class, String.class, int.class, Drawable.class);
            constructor.setAccessible(true);
            final Object iconRes = itemField(item, int.class);
            final Object iconDrawable = itemField(item, Drawable.class);
            final Object copy = constructor.newInstance(id, taggedLabel, iconRes, iconDrawable);
            taggedIds.add(id);
            return copy;
        } catch (ReflectiveOperationException | RuntimeException ex) {
            Log.w(VpnSettings.LOG_TAG, "Could not copy a rule-controlled app row, tagging in place", ex);
        }
        // Fallback: write the label field directly. The item is rebuilt on
        // every list emission, so this does not accumulate tags.
        try {
            final Field label = stringField(item, 1);
            if (label != null && !taggedLabel.equals(itemLabel(item))) {
                label.setAccessible(true);
                label.set(item, taggedLabel);
            }
        } catch (ReflectiveOperationException | RuntimeException ex) {
            Log.w(VpnSettings.LOG_TAG, "Could not tag a rule-controlled app row", ex);
        }
        return item;
    }

    public static Object rowModifier(Object item, Object modifier) {
        final String id = itemId(item);
        if (id == null || modifier == null || !isRuleControlled(id)) {
            return modifier;
        }
        for (String alphaClass : new String[] {
                "androidx.compose.ui.draw.AlphaKt", "androidx.compose.ui.draw.DrawModifierKt",
                "androidx.compose.ui.draw.AlphaModifierKt"}) {
            try {
                final Method alpha = Class.forName(alphaClass)
                    .getMethod("alpha", Class.forName("androidx.compose.ui.Modifier"), float.class);
                return alpha.invoke(null, modifier, RULE_ALPHA);
            } catch (ReflectiveOperationException | RuntimeException ex) {
                Log.w(VpnSettings.LOG_TAG, "No compose alpha modifier via " + alphaClass, ex);
            }
        }
        return modifier;
    }

    private static String itemId(Object item) {
        return itemText(item, "getId");
    }

    private static String itemLabel(Object item) {
        final String label = itemText(item, "getLabel");
        return (label != null) ? label : "";
    }

    // Release builds rename the item getters, so read fields by type and
    // declaration order: id and label are the two strings, then the icon
    // resource and drawable the constructor takes.
    private static Field stringField(Object item, int index) {
        int seen = 0;
        for (Field field : item.getClass().getDeclaredFields()) {
            if (field.getType() == String.class && !Modifier.isStatic(field.getModifiers())) {
                if (seen == index) {
                    return field;
                }
                seen++;
            }
        }
        return null;
    }

    private static String itemText(Object item, String getter) {
        if (item == null) {
            return null;
        }
        final Field field = stringField(item, "getId".equals(getter) ? 0 : 1);
        if (field == null) {
            return null;
        }
        try {
            field.setAccessible(true);
            final Object value = field.get(item);
            return (value instanceof String) ? (String) value : null;
        } catch (ReflectiveOperationException | RuntimeException ex) {
            return null;
        }
    }

    private static Object itemField(Object item, Class<?> type) {
        for (Field field : item.getClass().getDeclaredFields()) {
            if (field.getType() == type && !Modifier.isStatic(field.getModifiers())) {
                try {
                    field.setAccessible(true);
                    return field.get(item);
                } catch (ReflectiveOperationException | RuntimeException ex) {
                    return null;
                }
            }
        }
        return (type == int.class) ? 0 : null;
    }

    private static synchronized Map<String, String> ruleTags() {
        final Set<SplitTunnelingCategory> categories = SplitTunnelingRuleSettings.categories();
        final List<String> keywords = SplitTunnelingRuleSettings.keywords();
        final String key = categories + "|" + keywords;
        if (cachedTags != null && key.equals(cachedKey)) {
            return cachedTags;
        }
        final Map<String, String> tags = new HashMap<>();
        final Context context = Utils.getContext();
        if (context != null) {
            try {
                for (SplitTunnelingApp app : SplitTunnelingRules.installedApps(context)) {
                    final String tag = tagFor(app, categories, keywords);
                    if (tag != null) {
                        tags.put(app.packageName, tag);
                    }
                }
            } catch (RuntimeException ex) {
                Log.w(VpnSettings.LOG_TAG, "Could not read rule tags, using saved matches", ex);
                tags.clear();
            }
        }
        if (tags.isEmpty()) {
            for (String packageName : SplitTunnelingRuleSettings.matchedApps()) {
                tags.put(packageName, "Rule");
            }
        }
        cachedTags = tags;
        cachedKey = key;
        return tags;
    }

    static String tagFor(SplitTunnelingApp app, Set<SplitTunnelingCategory> categories, List<String> keywords) {
        for (SplitTunnelingCategory category : categories) {
            if (category.contains(app)) {
                return category.label;
            }
        }
        final String name = app.label.toLowerCase(Locale.ROOT);
        for (String keyword : keywords) {
            final String normalized = keyword.toLowerCase(Locale.ROOT);
            if (startsAWord(name, normalized) || app.words.contains(normalized)) {
                return keyword;
            }
        }
        return null;
    }

    private static boolean startsAWord(String name, String keyword) {
        int index = name.indexOf(keyword);
        while (index >= 0) {
            if (index == 0 || !Character.isLetterOrDigit(name.charAt(index - 1))) {
                return true;
            }
            index = name.indexOf(keyword, index + 1);
        }
        return false;
    }

}
