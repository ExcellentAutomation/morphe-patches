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

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import android.Manifest;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Log;
import app.morphe.extension.shared.Utils;

import app.hxreborn.extension.protonvpn.settings.VpnSettings;

@SuppressWarnings("unused")
public final class SplitTunnelingRules {

    static final String REFRESH_THREAD_NAME = "hxSplitTunnelingRules";

    private static final AtomicBoolean REFRESHING = new AtomicBoolean();

    // Harvested custom-category keywords are cached in app-private
    // storage and refreshed only when the selectable app set changes
    // (package added, removed, or updated) or the cache schema changes.
    // Bump the schema whenever word extraction changes.
    private static final int KEYWORD_CACHE_SCHEMA = 1;

    private static final String KEYWORD_CACHE_FILE = "split_tunneling_keywords_cache.txt";

    private SplitTunnelingRules() {

    }

    public static List<String> withMatchingApps(List<String> selected) {
        if (!SplitTunnelingRuleSettings.isActive()) {
            return selected;
        }

        final Context context = Utils.getContext();
        if (context == null) {
            return selected;
        }
        return withMatchingApps(context, selected);
    }

    static List<String> withMatchingApps(Context context, List<String> selected) {
        try {
            if (SplitTunnelingRuleSettings.hasCurrentMatches()) {
                refreshMatchesInBackground(context.getApplicationContext());
                return union(selected, installedPackages(context, SplitTunnelingRuleSettings.matchedApps()));
            }
            return union(selected, SplitTunnelingApp.packageNames(findAndSaveMatches(context)));
        } catch (RuntimeException ex) {
            Log.w(VpnSettings.LOG_TAG, "Installed app lookup failed, keeping the apps these rules matched last time",
                    ex);
            SplitTunnelingRuleSettings.saveMatchCount(SplitTunnelingRuleSettings.UNKNOWN_MATCH_COUNT);
            return union(selected, SplitTunnelingRuleSettings.matchedApps());
        }
    }

    private static List<SplitTunnelingApp> findAndSaveMatches(Context context) {
        final Set<SplitTunnelingCategory> categories = SplitTunnelingRuleSettings.categories();
        final List<String> keywords = SplitTunnelingRuleSettings.keywords();
        final List<SplitTunnelingApp> matches = new SplitTunnelingRuleMatcher(categories, keywords)
            .select(installedApps(context));
        SplitTunnelingRuleSettings.saveMatchesIfCurrent(categories, keywords, matches);
        return matches;
    }

    private static void refreshMatchesInBackground(Context context) {
        if (!REFRESHING.compareAndSet(false, true)) {
            return;
        }
        new Thread(() -> {
            try {
                findAndSaveMatches(context);
            } catch (RuntimeException ex) {
                Log.w(VpnSettings.LOG_TAG, "Installed app lookup failed, keeping the saved rule matches", ex);
            } finally {
                REFRESHING.set(false);
            }
        }, REFRESH_THREAD_NAME).start();
    }

    private static List<String> installedPackages(Context context, List<String> packageNames) {
        final PackageManager packageManager = context.getPackageManager();
        final List<String> installed = new ArrayList<>();
        for (String packageName : packageNames) {
            try {
                packageManager.getApplicationInfo(packageName, 0);
                installed.add(packageName);
            } catch (PackageManager.NameNotFoundException ex) {
                Log.i(VpnSettings.LOG_TAG, "A matched app is no longer installed, leaving it out", ex);
            }
        }
        return installed;
    }

    private static List<String> union(List<String> selected, List<String> matchedApps) {
        final Set<String> merged = new LinkedHashSet<>(selected);
        merged.addAll(matchedApps);
        return new ArrayList<>(merged);
    }

    static List<SplitTunnelingApp> installedApps(Context context) {
        final PackageManager packageManager = context.getPackageManager();
        final List<ApplicationInfo> selectable = new ArrayList<>();
        for (ApplicationInfo info : packageManager
            .getInstalledApplications(PackageManager.GET_META_DATA)) {
            if (isSelectable(context, packageManager, info.packageName)) {
                selectable.add(info);
            }
        }
        final String fingerprint = keywordFingerprint(packageManager, selectable);
        final Map<String, Set<String>> cachedWords = readKeywordCache(context, fingerprint);
        final SplitTunnelingCapabilities.Detection detection = SplitTunnelingCapabilities
            .readDetection(packageManager, selectable, cachedWords == null);
        final Map<String, Set<String>> harvestedWords = (cachedWords != null) ? cachedWords : detection.words;
        if (cachedWords == null) {
            writeKeywordCache(context, fingerprint, harvestedWords);
        }
        final List<SplitTunnelingApp> apps = new ArrayList<>();
        for (ApplicationInfo info : selectable) {
            final String label = packageManager.getApplicationLabel(info).toString();
            final Set<String> words = new HashSet<>();
            final Set<String> detectedWords = harvestedWords.get(info.packageName);
            if (detectedWords != null) {
                words.addAll(detectedWords);
            }
            SplitTunnelingCapabilities.addWords(words, label);
            apps.add(new SplitTunnelingApp(info.packageName, label, applicationCategory(info),
                    detectedCategories(detection.categories, info.packageName), words));
        }
        Collections.sort(apps, (left, right) -> String.CASE_INSENSITIVE_ORDER.compare(left.label, right.label));
        return apps;
    }

    private static Set<SplitTunnelingCategory> detectedCategories(Map<String, Set<SplitTunnelingCategory>> detected,
            String packageName) {
        final Set<SplitTunnelingCategory> categories = detected.get(packageName);
        return (categories != null) ? categories : EnumSet.noneOf(SplitTunnelingCategory.class);
    }

    // Package, version, and last update time per selectable app: any
    // install, removal, or update changes the fingerprint.
    static String keywordFingerprint(PackageManager packageManager, List<ApplicationInfo> selectable) {
        final StringBuilder fingerprint = new StringBuilder();
        for (ApplicationInfo info : selectable) {
            long versionCode = 0;
            long lastUpdateTime = 0;
            try {
                final PackageInfo packageInfo = packageManager.getPackageInfo(info.packageName, 0);
                versionCode = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
                        ? packageInfo.getLongVersionCode() : packageInfo.versionCode;
                lastUpdateTime = packageInfo.lastUpdateTime;
            } catch (PackageManager.NameNotFoundException ex) {
                Log.i(VpnSettings.LOG_TAG, "A selectable app vanished while fingerprinting keywords", ex);
            }
            fingerprint.append(info.packageName).append(':').append(versionCode).append(':')
                    .append(lastUpdateTime).append('\n');
        }
        return fingerprint.toString();
    }

    private static Map<String, Set<String>> readKeywordCache(Context context, String fingerprint) {
        final File file = new File(context.getFilesDir(), KEYWORD_CACHE_FILE);
        if (!file.isFile()) {
            return null;
        }
        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            if (!String.valueOf(KEYWORD_CACHE_SCHEMA).equals(reader.readLine())
                    || !fingerprint.equals(readBlock(reader))) {
                return null;
            }
            final Map<String, Set<String>> words = new HashMap<>();
            String line;
            while ((line = reader.readLine()) != null) {
                final int tab = line.indexOf('\t');
                if (tab <= 0) {
                    continue;
                }
                final Set<String> appWords = new HashSet<>();
                final String joined = line.substring(tab + 1);
                if (!joined.isEmpty()) {
                    Collections.addAll(appWords, joined.split(","));
                }
                words.put(line.substring(0, tab), appWords);
            }
            return words;
        } catch (IOException ex) {
            Log.w(VpnSettings.LOG_TAG, "Keyword cache could not be read, harvesting again", ex);
            return null;
        }
    }

    // Fingerprint block ends with a blank line in the cache file.
    private static String readBlock(BufferedReader reader) throws IOException {
        final StringBuilder block = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null && !line.isEmpty()) {
            block.append(line).append('\n');
        }
        return block.toString();
    }

    private static void writeKeywordCache(Context context, String fingerprint,
            Map<String, Set<String>> wordsByPackage) {
        final File file = new File(context.getFilesDir(), KEYWORD_CACHE_FILE);
        try (BufferedWriter writer = new BufferedWriter(new FileWriter(file))) {
            writer.write(String.valueOf(KEYWORD_CACHE_SCHEMA));
            writer.newLine();
            writer.write(fingerprint);
            writer.newLine();
            for (Map.Entry<String, Set<String>> entry : wordsByPackage.entrySet()) {
                writer.write(entry.getKey());
                writer.write('\t');
                writer.write(android.text.TextUtils.join(",", entry.getValue()));
                writer.newLine();
            }
        } catch (IOException ex) {
            Log.w(VpnSettings.LOG_TAG, "Keyword cache could not be saved", ex);
        }
    }

    private static boolean isSelectable(Context context, PackageManager packageManager, String packageName) {
        return !packageName.equals(context.getPackageName())
                && packageManager.getLaunchIntentForPackage(packageName) != null && packageManager
                    .checkPermission(Manifest.permission.INTERNET, packageName) == PackageManager.PERMISSION_GRANTED;
    }

    private static int applicationCategory(ApplicationInfo info) {
        return (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) ? info.category : ApplicationInfo.CATEGORY_UNDEFINED;
    }

}
