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
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import android.Manifest;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.text.TextUtils;
import android.util.Log;
import app.morphe.extension.shared.Utils;

import app.hxreborn.extension.protonvpn.settings.VpnSettings;

@SuppressWarnings("unused")
public final class SplitTunnelingRules {

    static final String REFRESH_THREAD_NAME = "hxSplitTunnelingRules";

    private static final AtomicBoolean REFRESHING = new AtomicBoolean();

    private static final AtomicBoolean WARMING = new AtomicBoolean();

    // The whole installed-app snapshot (selectable apps, labels,
    // detected categories, harvested keywords) is cached in app-private
    // storage and refreshed only when any installed package is added,
    // removed, or updated, or the cache schema changes. A cache hit
    // skips category detection and word harvesting entirely: that
    // detection pass (intent probes plus a full component read per
    // app) was the slow part, and the old keyword-only cache still
    // ran it on every open. Bump the schema whenever detection or
    // word extraction changes.
    private static final int KEYWORD_CACHE_SCHEMA = 3;

    private static final String KEYWORD_CACHE_FILE = "split_tunneling_keywords_cache.txt";

    // Last snapshot in this process, so a repeat open with no app
    // changes does not even re-read the cache file.
    private static String cachedFingerprint;

    private static List<SplitTunnelingApp> cachedApps;

    private SplitTunnelingRules() {

    }

    public static List<String> withMatchingApps(List<String> selected) {
        if (!SplitTunnelingRuleSettings.isActive()) {
            return selected;
        }
        warmCacheInBackground();

        final Context context = Utils.getContext();
        if (context == null) {
            return selected;
        }
        return withMatchingApps(context, selected);
    }

    // Warm snapshot and icons in background at earliest existing hooks
    // (VPN config read, split tunneling screen summaries, settings row).
    // No safe app-start fingerprint in existing patch, so this is the
    // earliest reachable point without touching native apps list.
    public static void warmCacheInBackground() {
        final Context context = Utils.getContext();
        if (context != null) {
            warmCacheInBackground(context.getApplicationContext());
        }
    }

    static void warmCacheInBackground(Context context) {
        if (!WARMING.compareAndSet(false, true)) {
            return;
        }
        new Thread(() -> {
            try {
                final List<SplitTunnelingApp> apps = installedApps(context);
                for (SplitTunnelingApp app : apps) {
                    SplitTunnelingIconCache.icon(context, app.packageName);
                }
            } catch (RuntimeException ex) {
                Log.w(VpnSettings.LOG_TAG, "Split tunneling cache warm failed", ex);
            } finally {
                WARMING.set(false);
            }
        }, REFRESH_THREAD_NAME).start();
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

    static synchronized List<SplitTunnelingApp> installedApps(Context context) {
        final PackageManager packageManager = context.getPackageManager();
        final String fingerprint = appFingerprint(packageManager);
        SplitTunnelingIconCache.useFingerprint(context, fingerprint);
        if (fingerprint.equals(cachedFingerprint) && cachedApps != null) {
            return cachedApps;
        }
        final List<SplitTunnelingApp> cached = readAppCache(context, fingerprint);
        if (cached != null) {
            cachedFingerprint = fingerprint;
            cachedApps = cached;
            return cached;
        }
        final List<ApplicationInfo> selectable = new ArrayList<>();
        for (ApplicationInfo info : packageManager
            .getInstalledApplications(PackageManager.GET_META_DATA)) {
            if (isSelectable(context, packageManager, info.packageName)) {
                selectable.add(info);
            }
        }
        final SplitTunnelingCapabilities.Detection detection = SplitTunnelingCapabilities
            .readDetection(packageManager, selectable, true);
        final List<SplitTunnelingApp> apps = new ArrayList<>();
        for (ApplicationInfo info : selectable) {
            final String label = packageManager.getApplicationLabel(info).toString();
            final Set<String> words = new HashSet<>();
            final Set<String> detectedWords = detection.words.get(info.packageName);
            if (detectedWords != null) {
                words.addAll(detectedWords);
            }
            SplitTunnelingCapabilities.addWords(words, label);
            apps.add(new SplitTunnelingApp(info.packageName, label, applicationCategory(info),
                    detectedCategories(detection.categories, info.packageName), words));
        }
        Collections.sort(apps, (left, right) -> String.CASE_INSENSITIVE_ORDER.compare(left.label, right.label));
        writeAppCache(context, fingerprint, apps);
        cachedFingerprint = fingerprint;
        cachedApps = apps;
        return apps;
    }

    private static Set<SplitTunnelingCategory> detectedCategories(Map<String, Set<SplitTunnelingCategory>> detected,
            String packageName) {
        final Set<SplitTunnelingCategory> categories = detected.get(packageName);
        return (categories != null) ? categories : EnumSet.noneOf(SplitTunnelingCategory.class);
    }

    // Package, version, last update time, and enabled state for every
    // installed package, sorted by package name so the order the
    // package manager returns them in cannot change the fingerprint.
    // One bulk read instead of a getPackageInfo call per app. Any
    // install, removal, update, enable, or disable changes it.
    static String appFingerprint(PackageManager packageManager) {
        final List<PackageInfo> packages = new ArrayList<>(packageManager.getInstalledPackages(0));
        Collections.sort(packages, (left, right) -> left.packageName.compareTo(right.packageName));
        final StringBuilder fingerprint = new StringBuilder();
        fingerprint.append(Locale.getDefault().toLanguageTag()).append('\n');
        for (PackageInfo info : packages) {
            final long versionCode = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
                    ? info.getLongVersionCode() : info.versionCode;
            final boolean enabled = info.applicationInfo == null || info.applicationInfo.enabled;
            fingerprint.append(info.packageName).append(':').append(versionCode).append(':')
                    .append(info.lastUpdateTime).append(':').append(enabled ? 1 : 0).append('\n');
        }
        return fingerprint.toString();
    }

    // Cache line per selectable app:
    // package \t manifestCategory \t detectedIds \t label \t words
    // Labels and words cannot contain tabs or newlines from the
    // package manager in practice; tabs are stripped on write.
    private static List<SplitTunnelingApp> readAppCache(Context context, String fingerprint) {
        final File file = new File(context.getFilesDir(), KEYWORD_CACHE_FILE);
        if (!file.isFile()) {
            return null;
        }
        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            if (!String.valueOf(KEYWORD_CACHE_SCHEMA).equals(reader.readLine())
                    || !fingerprint.equals(readBlock(reader))) {
                return null;
            }
            final List<SplitTunnelingApp> apps = new ArrayList<>();
            String line;
            while ((line = reader.readLine()) != null) {
                final String[] fields = line.split("\t", -1);
                if (fields.length != 5) {
                    return null;
                }
                final Set<SplitTunnelingCategory> detected = EnumSet.noneOf(SplitTunnelingCategory.class);
                if (!fields[2].isEmpty()) {
                    for (String id : fields[2].split(",")) {
                        final SplitTunnelingCategory category = categoryById(id);
                        if (category == null) {
                            return null;
                        }
                        detected.add(category);
                    }
                }
                final Set<String> words = new HashSet<>();
                if (!fields[4].isEmpty()) {
                    Collections.addAll(words, fields[4].split(","));
                }
                apps.add(new SplitTunnelingApp(fields[0], fields[3],
                        Integer.parseInt(fields[1]), detected, words));
            }
            return apps;
        } catch (IOException | NumberFormatException ex) {
            Log.w(VpnSettings.LOG_TAG, "App cache could not be read, detecting again", ex);
            return null;
        }
    }

    private static SplitTunnelingCategory categoryById(String id) {
        for (SplitTunnelingCategory category : SplitTunnelingCategory.values()) {
            if (category.id.equals(id)) {
                return category;
            }
        }
        return null;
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

    private static void writeAppCache(Context context, String fingerprint, List<SplitTunnelingApp> apps) {
        final File file = new File(context.getFilesDir(), KEYWORD_CACHE_FILE);
        try (BufferedWriter writer = new BufferedWriter(new FileWriter(file))) {
            writer.write(String.valueOf(KEYWORD_CACHE_SCHEMA));
            writer.newLine();
            writer.write(fingerprint);
            writer.newLine();
            for (SplitTunnelingApp app : apps) {
                final List<String> ids = new ArrayList<>();
                for (SplitTunnelingCategory category : app.detected) {
                    ids.add(category.id);
                }
                writer.write(app.packageName);
                writer.write('\t');
                writer.write(String.valueOf(app.category));
                writer.write('\t');
                writer.write(TextUtils.join(",", ids));
                writer.write('\t');
                writer.write(app.label.replace('\t', ' ').replace('\n', ' '));
                writer.write('\t');
                writer.write(TextUtils.join(",", app.words));
                writer.newLine();
            }
        } catch (IOException ex) {
            Log.w(VpnSettings.LOG_TAG, "App cache could not be saved", ex);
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
