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

import java.io.IOException;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import android.Manifest;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.content.res.XmlResourceParser;
import android.net.Uri;
import android.os.Build;
import android.util.Log;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;

import app.hxreborn.extension.protonvpn.settings.VpnSettings;

final class SplitTunnelingCapabilities {

    private static final String BROWSER_PROBE_URL = "https://example.com";

    private static final String BROWSER_PROBE_MIME_TYPE = "text/html";

    private static final String EMAIL_PROBE_URL = "mailto:someone@example.com";

    private static final String SMS_PROBE_URL = "sms:+10000000000";

    private static final String SMSTO_PROBE_URL = "smsto:+10000000000";

    private static final String GEO_PROBE_URL = "geo:0,0?q=coffee";

    private static final String HOST_APDU_ACTION = "android.nfc.cardemulation.action.HOST_APDU_SERVICE";

    private static final String HOST_APDU_METADATA = "android.nfc.cardemulation.host_apdu_service";

    private static final String AID_GROUP_TAG = "aid-group";

    private static final String ANDROID_NAMESPACE = "http://schemas.android.com/apk/res/android";

    private static final String CATEGORY_ATTRIBUTE = "category";

    private static final String PAYMENT_AID_CATEGORY = "payment";

    private static final String TAP_AND_PAY_ISSUER_ACTION = "com.google.android.gms.tapandpay.issuer"
            + ".GENERATE_PAYMENT_CREDENTIALS";

    private static final String SAMSUNG_PAY_ISSUER_METADATA = "spay_sdk_api_level";

    private static final String MFOUNDRY_PACKAGE_PREFIX = "com.mfoundry.mb.";

    private static final String GOOGLE_PAY_CHECKOUT_METADATA = "com.google.android.gms.wallet.api.enabled";

    private static final String HEALTH_CONNECT_PERMISSION_PREFIX = "android.permission.health.";

    private static final String CAST_OPTIONS_PROVIDER_METADATA =
            "com.google.android.gms.cast.framework.OPTIONS_PROVIDER_CLASS_NAME";

    private static final int FLAG_SUPPORTS_PICTURE_IN_PICTURE = 0x400000;

    private static final String[] BANKING_WORDS = {"bank", "banking", "finance", "financial", "credit union",
            "savings", "checking", "investing", "brokerage", "trading", "trade"};

    private static final String[] SHOPPING_WORDS = {"shop", "shopping", "store", "market", "marketplace", "mall",
            "boutique", "outlet", "retail", "cart", "checkout", "orders", "deals", "grocery", "groceries",
            "pharmacy", "mart"};

    private static final String[] HEALTH_WORDS = {"health", "fitness", "workout", "sleep", "meditation", "pharmacy",
            "doctor", "clinic", "heart", "steps"};

    private static final String[] TRAVEL_WORDS = {"flights", "flight", "hotels", "hotel", "travel", "trips", "trip",
            "booking", "rental", "rent a car", "airline", "vacation", "kayak", "hertz"};


    private SplitTunnelingCapabilities() {

    }

    static Map<String, Set<SplitTunnelingCategory>> read(PackageManager packageManager,
            List<ApplicationInfo> selectableApps) {
        final Map<String, Set<SplitTunnelingCategory>> detected = new HashMap<>();
        markOpeners(detected, packageManager, SplitTunnelingCategory.BROWSER, browserProbes());
        markOpeners(detected, packageManager, SplitTunnelingCategory.EMAIL,
                Arrays.asList(new Intent(Intent.ACTION_VIEW, Uri.parse(EMAIL_PROBE_URL)),
                        new Intent(Intent.ACTION_SENDTO, Uri.parse(EMAIL_PROBE_URL))));
        markOpeners(detected, packageManager, SplitTunnelingCategory.MESSAGING,
                Arrays.asList(new Intent(Intent.ACTION_VIEW, Uri.parse(SMS_PROBE_URL)),
                        new Intent(Intent.ACTION_VIEW, Uri.parse(SMSTO_PROBE_URL)),
                        new Intent(Intent.ACTION_SENDTO, Uri.parse(SMS_PROBE_URL)),
                        new Intent(Intent.ACTION_SENDTO, Uri.parse(SMSTO_PROBE_URL))));
        markOpeners(detected, packageManager, SplitTunnelingCategory.MAPS,
                Arrays.asList(new Intent(Intent.ACTION_VIEW, Uri.parse(GEO_PROBE_URL))));
        markPaymentApps(detected, packageManager);
        markBankingApps(detected, packageManager, selectableApps);
        markHealthAndVideoApps(detected, packageManager, selectableApps);
        markShoppingApps(detected, packageManager, selectableApps);
        return detected;
    }

    static boolean registersPaymentGroup(XmlPullParser parser) throws XmlPullParserException, IOException {
        for (int event = parser.getEventType(); event != XmlPullParser.END_DOCUMENT; event = parser.next()) {
            if (event == XmlPullParser.START_TAG && AID_GROUP_TAG.equals(parser.getName())
                    && PAYMENT_AID_CATEGORY.equals(parser.getAttributeValue(ANDROID_NAMESPACE, CATEGORY_ATTRIBUTE))) {
                return true;
            }
        }
        return false;
    }

    private static List<Intent> browserProbes() {
        final Uri probeUri = Uri.parse(BROWSER_PROBE_URL);
        final Intent untypedProbe = new Intent(Intent.ACTION_VIEW, probeUri).addCategory(Intent.CATEGORY_BROWSABLE);
        final Intent typedProbe = new Intent(Intent.ACTION_VIEW).addCategory(Intent.CATEGORY_BROWSABLE)
            .setDataAndType(probeUri, BROWSER_PROBE_MIME_TYPE);
        return Arrays.asList(untypedProbe, typedProbe);
    }

    private static void markOpeners(Map<String, Set<SplitTunnelingCategory>> detected, PackageManager packageManager,
            SplitTunnelingCategory category, List<Intent> probes) {
        for (Intent probe : probes) {
            for (ResolveInfo resolved : packageManager.queryIntentActivities(probe, PackageManager.MATCH_ALL)) {
                mark(detected, resolved.activityInfo.packageName, category);
            }
        }
    }

    private static void markPaymentApps(Map<String, Set<SplitTunnelingCategory>> detected,
            PackageManager packageManager) {
        final Intent hostApduService = new Intent(HOST_APDU_ACTION);
        for (ResolveInfo resolved : packageManager.queryIntentServices(hostApduService,
                PackageManager.GET_META_DATA | PackageManager.MATCH_ALL)) {
            final ServiceInfo service = resolved.serviceInfo;
            if (Manifest.permission.BIND_NFC_SERVICE.equals(service.permission)
                    && registersPayment(packageManager, service)) {
                mark(detected, service.packageName, SplitTunnelingCategory.PAYMENTS);
            }
        }
    }

    private static boolean registersPayment(PackageManager packageManager, ServiceInfo service) {
        final XmlResourceParser parser = service.loadXmlMetaData(packageManager, HOST_APDU_METADATA);
        if (parser == null) {
            return false;
        }

        try {
            return registersPaymentGroup(parser);
        } catch (XmlPullParserException | IOException ex) {
            Log.w(VpnSettings.LOG_TAG, "A card emulation service description could not be read", ex);
            return false;
        } finally {
            parser.close();
        }
    }

    private static void markBankingApps(Map<String, Set<SplitTunnelingCategory>> detected,
            PackageManager packageManager, List<ApplicationInfo> selectableApps) {
        final Set<String> issuers = new HashSet<>();
        for (ResolveInfo resolved : packageManager.queryIntentServices(new Intent(TAP_AND_PAY_ISSUER_ACTION),
                PackageManager.MATCH_ALL)) {
            issuers.add(resolved.serviceInfo.packageName);
        }

        for (ApplicationInfo info : selectableApps) {
            if (issuers.contains(info.packageName) || info.packageName.startsWith(MFOUNDRY_PACKAGE_PREFIX)
                    || (info.metaData != null && info.metaData.containsKey(SAMSUNG_PAY_ISSUER_METADATA))) {
                mark(detected, info.packageName, SplitTunnelingCategory.BANKING);
            }
        }
    }

    private static void markHealthAndVideoApps(Map<String, Set<SplitTunnelingCategory>> detected,
            PackageManager packageManager, List<ApplicationInfo> selectableApps) {
        for (ApplicationInfo info : selectableApps) {
            try {
                final PackageInfo packageInfo = packageManager.getPackageInfo(info.packageName,
                        PackageManager.GET_PERMISSIONS | PackageManager.GET_ACTIVITIES);
                if (packageInfo.requestedPermissions != null) {
                    for (String permission : packageInfo.requestedPermissions) {
                        if (permission.startsWith(HEALTH_CONNECT_PERMISSION_PREFIX)) {
                            mark(detected, info.packageName, SplitTunnelingCategory.HEALTH);
                            break;
                        }
                    }
                }
                if (info.metaData != null && info.metaData.containsKey(CAST_OPTIONS_PROVIDER_METADATA)
                        && supportsPictureInPicture(packageInfo)) {
                    mark(detected, info.packageName, SplitTunnelingCategory.VIDEO);
                }
                final Set<String> permissions = new HashSet<>();
                if (packageInfo.requestedPermissions != null) {
                    permissions.addAll(Arrays.asList(packageInfo.requestedPermissions));
                }
                final String text = searchableText(packageManager, info);
                final boolean biometric = permissions.contains(Manifest.permission.USE_BIOMETRIC)
                        || permissions.contains(Manifest.permission.USE_FINGERPRINT);
                if (biometric && containsWord(text, BANKING_WORDS)) {
                    mark(detected, info.packageName, SplitTunnelingCategory.BANKING);
                }
                if ((biometric || permissions.contains(Manifest.permission.BLUETOOTH_CONNECT)
                        || permissions.contains(Manifest.permission.BLUETOOTH))
                        && containsWord(text, HEALTH_WORDS)) {
                    mark(detected, info.packageName, SplitTunnelingCategory.HEALTH);
                }
                if ((permissions.contains(Manifest.permission.ACCESS_FINE_LOCATION)
                        || permissions.contains(Manifest.permission.ACCESS_COARSE_LOCATION))
                        && containsWord(text, TRAVEL_WORDS)) {
                    mark(detected, info.packageName, SplitTunnelingCategory.TRAVEL);
                }
            } catch (PackageManager.NameNotFoundException ex) {
                Log.w(VpnSettings.LOG_TAG, "An installed app could not be checked for health or video", ex);
            }
        }
    }

    private static boolean supportsPictureInPicture(PackageInfo packageInfo) {
        if (packageInfo.activities == null) {
            return false;
        }
        for (ActivityInfo activity : packageInfo.activities) {
            if ((activity.flags & FLAG_SUPPORTS_PICTURE_IN_PICTURE) != 0) {
                return true;
            }
        }
        return false;
    }

    private static void markShoppingApps(Map<String, Set<SplitTunnelingCategory>> detected,
            PackageManager packageManager, List<ApplicationInfo> selectableApps) {
        for (ApplicationInfo info : selectableApps) {
            final boolean checkout = info.metaData != null
                    && info.metaData.getBoolean(GOOGLE_PAY_CHECKOUT_METADATA);
            final boolean retailWord = containsWord(searchableText(packageManager, info), SHOPPING_WORDS);
            if (((checkout && retailWord) || retailWord)
                    && !isKnownNonRetail(detected.get(info.packageName), info)) {
                mark(detected, info.packageName, SplitTunnelingCategory.SHOPPING);
            }
        }
    }

    private static String searchableText(PackageManager packageManager, ApplicationInfo info) {
        final StringBuilder text = new StringBuilder(info.packageName);
        try {
            final CharSequence label = info.loadLabel(packageManager);
            if (label != null) {
                text.append(' ').append(label);
            }
            final CharSequence description = info.loadDescription(packageManager);
            if (description != null) {
                text.append(' ').append(description);
            }
        } catch (RuntimeException ex) {
            Log.w(VpnSettings.LOG_TAG, "App label could not be read for " + info.packageName, ex);
        }
        return text.toString().toLowerCase(Locale.ROOT);
    }

    private static boolean containsWord(String text, String[] words) {
        for (String word : words) {
            if (text.contains(word)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isKnownNonRetail(Set<SplitTunnelingCategory> categories, ApplicationInfo info) {
        if (categories != null && (categories.contains(SplitTunnelingCategory.BROWSER)
                || categories.contains(SplitTunnelingCategory.EMAIL)
                || categories.contains(SplitTunnelingCategory.MESSAGING)
                || categories.contains(SplitTunnelingCategory.MAPS)
                || categories.contains(SplitTunnelingCategory.PAYMENTS)
                || categories.contains(SplitTunnelingCategory.BANKING)
                || categories.contains(SplitTunnelingCategory.HEALTH)
                || categories.contains(SplitTunnelingCategory.VIDEO)
                || categories.contains(SplitTunnelingCategory.TRAVEL))) {
            return true;
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return false;
        }
        switch (info.category) {
            case ApplicationInfo.CATEGORY_GAME:
            case ApplicationInfo.CATEGORY_AUDIO:
            case ApplicationInfo.CATEGORY_VIDEO:
            case ApplicationInfo.CATEGORY_IMAGE:
            case ApplicationInfo.CATEGORY_SOCIAL:
            case ApplicationInfo.CATEGORY_NEWS:
            case ApplicationInfo.CATEGORY_MAPS:
            case ApplicationInfo.CATEGORY_PRODUCTIVITY:
                return true;
            default:
                return false;
        }
    }


    private static void mark(Map<String, Set<SplitTunnelingCategory>> detected, String packageName,
            SplitTunnelingCategory category) {
        Set<SplitTunnelingCategory> categories = detected.get(packageName);
        if (categories == null) {
            categories = EnumSet.noneOf(SplitTunnelingCategory.class);
            detected.put(packageName, categories);
        }
        categories.add(category);
    }

}
