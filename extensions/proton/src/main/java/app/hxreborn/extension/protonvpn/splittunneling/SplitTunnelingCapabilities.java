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
import android.content.pm.ComponentInfo;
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

    private static final String TEL_PROBE_URL = "tel:+10000000000";

    private static final String IN_CALL_SERVICE_ACTION = "android.telecom.InCallService";

    private static final String CALL_SCREENING_SERVICE_ACTION = "android.telecom.CallScreeningService";

    private static final String CONNECTION_SERVICE_ACTION = "android.telecom.ConnectionService";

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

    private static final String CHROMIUM_PAYMENT_METADATA = "org.chromium.default_payment_method_name";

    // Play Billing is deliberately not a shopping signal: every
    // subscription app carries it, so it flooded both shopping lists.
    private static final String PLAY_BILLING_COMPONENT_PREFIX = "com.android.billingclient.";

    // Any checkout, not only Google Pay: payment SDKs and the big retailers'
    // own checkout components. Shopping still needs a shopping keyword as well,
    // and banking apps are excluded, so payment SDKs alone do not open it.
    private static final String[] CHECKOUT_SDK_PREFIXES = {
        "com.stripe.",
        "com.squareup.",
        "com.adyen.",
        "com.braintreepayments.",
        "com.paypal.",
        "com.checkout.",
        "com.klarna.",
        "com.affirm.",
        "com.afterpay.",
        "com.shopify."
    };

    private static final String[] SHOPPING_KEYWORDS = {
        "shop", "shopping", "store", "mart", "market", "marketplace", "cart", "buy",
        "delivery", "grocery", "groceries", "retail", "sale", "deals", "fashion",
        "clothing", "shoes", "pharmacy", "food", "restaurant", "eats", "menu",
        "pickup", "takeout", "tickets"
    };

    // Tight keywords for the v4/v5 comparison variants: loose words
    // (buy, sale, deals, food, eats, menu, tickets) removed.
    private static final String[] SHOPPING_KEYWORDS_TIGHT = {
        "shop", "shopping", "store", "mart", "market", "marketplace", "cart",
        "delivery", "grocery", "groceries", "retail", "fashion",
        "clothing", "shoes", "pharmacy", "restaurant", "pickup", "takeout"
    };

    private static final String ASSIST_ACTION = "android.intent.action.ASSIST";

    private static final String VOICE_COMMAND_ACTION = "android.intent.action.VOICE_COMMAND";

    private static final String VOICE_INTERACTION_SERVICE_ACTION =
            "android.service.voice.VoiceInteractionService";

    private static final String RECOGNITION_SERVICE_ACTION = "android.speech.RecognitionService";

    private static final String ENGAGE_SHOPPING_ACTION =
            "com.google.android.engage.action.shopping.PUBLISH_SHOPPING_CART";

    private static final String CHROMIUM_PAY_ACTION = "org.chromium.intent.action.PAY";

    private static final String[] COMMERCE_VOCAB = {
        "shop", "store", "cart", "order", "product", "buying", "wishlist",
        "marketplace", "storefront"
    };

    private static final String[] LABEL_PACKAGE_KEYWORDS = {
        "shop", "shopping", "store", "mart", "market", "cart"
    };

    private static final String HEALTH_CONNECT_PERMISSION_PREFIX = "android.permission.health.";

    private static final String[] FITNESS_HEALTH_PERMISSIONS = {
        "android.permission.health.READ_EXERCISE", "android.permission.health.WRITE_EXERCISE",
        "android.permission.health.READ_STEPS", "android.permission.health.WRITE_STEPS",
        "android.permission.health.READ_DISTANCE", "android.permission.health.WRITE_DISTANCE",
        "android.permission.health.READ_TOTAL_CALORIES_BURNED",
        "android.permission.health.WRITE_TOTAL_CALORIES_BURNED",
        "android.permission.health.READ_ACTIVE_CALORIES_BURNED",
        "android.permission.health.WRITE_ACTIVE_CALORIES_BURNED",
        "android.permission.ACTIVITY_RECOGNITION", "android.permission.BODY_SENSORS"
    };

    private static final String[] FITNESS_SDK_PREFIXES = {
        "com.google.android.gms.fitness.", "androidx.health.connect."
    };

    // ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH, API 34.
    private static final int FOREGROUND_SERVICE_TYPE_HEALTH = 0x100;

    private static final String CAST_OPTIONS_PROVIDER_METADATA =
            "com.google.android.gms.cast.framework.OPTIONS_PROVIDER_CLASS_NAME";

    private static final String[] AGGREGATOR_SDK_PREFIXES = {
        "com.plaid.link.",
        "com.yodlee.",
        "com.finicity.",
        "com.akoya.",
        "com.flinks."
    };

    private static final String[] FINANCE_SDK_PREFIXES = {
        "com.miteksystems.",
        "com.ensenta.",
        "com.alogent.",
        "com.vertifi.",
        "com.flinks.",
        "com.ondotsystems.",
        "com.zellepay.",
        "com.zerohash.",
        "xyz.connect.sdk.",
        "com.q2ebanking.",
        "com.alkami.",
        "com.fiserv.",
        "com.jackhenry.",
        "com.banno.",
        "com.narmi.",
        "com.apiture.",
        "com.lumin.",
        "com.bankjoy.",
        "com.tyfone.",
        "com.accesssoftek.",
        "com.backbase.",
        "com.temenos.",
        "com.finastra."
    };

    private static final int FLAG_SUPPORTS_PICTURE_IN_PICTURE = 0x400000;



    private static final Set<String> STOP_WORDS = new HashSet<>(Arrays.asList(
            "activity", "analytics", "android", "androidx", "app", "application", "com", "crashlytics",
            "firebase", "google", "gms", "internal", "kotlin", "main", "net", "org",
            "permission", "provider", "receiver", "service"));

    private SplitTunnelingCapabilities() {

    }



    static Map<String, Set<SplitTunnelingCategory>> read(PackageManager packageManager,
            List<ApplicationInfo> selectableApps) {
        return readDetection(packageManager, selectableApps).categories;
    }

    static Detection readDetection(PackageManager packageManager, List<ApplicationInfo> selectableApps) {
        return readDetection(packageManager, selectableApps, true);
    }

    // harvestWords false when cached keywords are current: word harvesting
    // is skipped, category detection still reads live package state.
    static Detection readDetection(PackageManager packageManager, List<ApplicationInfo> selectableApps,
            boolean harvestWords) {
        final Map<String, Set<SplitTunnelingCategory>> detected = new HashMap<>();
        final Map<String, Set<String>> words = new HashMap<>();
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
        markAssistantApps(detected, packageManager);
        markCallApps(detected, packageManager);
        markBankingApps(detected, packageManager, selectableApps);
        markHealthAndVideoApps(detected, words, packageManager, selectableApps,
                externalPaymentApps(packageManager), harvestWords);
        return new Detection(detected, words);
    }

    static void addWords(Set<String> words, String text) {
        if (text == null) {
            return;
        }
        final String spaced = text.replaceAll("(?<=[a-z0-9])(?=[A-Z])", " ")
                .replaceAll("(?<=[A-Z])(?=[A-Z][a-z])", " ");
        for (String word : spaced.toLowerCase(Locale.ROOT).split("[^a-z0-9]+")) {
            if (word.length() >= 3 && !STOP_WORDS.contains(word)) {
                words.add(word);
            }
        }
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

    // Assistant signal only, not generic AI: assist/voice-command handlers,
    // voice interaction and speech recognition services. Service component
    // names and bind permissions are checked in the per-app pass.
    // No keywords at all: no assistant/copilot/AI label or package word,
    // no ML Kit or TensorFlow alone.
    private static void markAssistantApps(Map<String, Set<SplitTunnelingCategory>> detected,
            PackageManager packageManager) {
        markOpeners(detected, packageManager, SplitTunnelingCategory.ASSISTANT,
                Arrays.asList(new Intent(ASSIST_ACTION), new Intent(VOICE_COMMAND_ACTION)));
        for (String action : Arrays.asList(VOICE_INTERACTION_SERVICE_ACTION, RECOGNITION_SERVICE_ACTION)) {
            for (ResolveInfo resolved : packageManager.queryIntentServices(new Intent(action),
                    PackageManager.MATCH_ALL)) {
                if (resolved.serviceInfo != null) {
                    mark(detected, resolved.serviceInfo.packageName, SplitTunnelingCategory.ASSISTANT);
                }
            }
        }
    }

    // Calls signal only, no keywords: tel link handlers (dialer and VoIP
    // apps registering tel:), in-call, call screening, and telecom
    // connection services. Service bind permissions are checked in the
    // per-app pass. Dialer role holders handle tel: links, so no
    // RoleManager read is needed.
    private static void markCallApps(Map<String, Set<SplitTunnelingCategory>> detected,
            PackageManager packageManager) {
        markOpeners(detected, packageManager, SplitTunnelingCategory.CALLS,
                Arrays.asList(new Intent(Intent.ACTION_DIAL, Uri.parse(TEL_PROBE_URL)),
                        new Intent(Intent.ACTION_VIEW, Uri.parse(TEL_PROBE_URL))));
        for (String action : Arrays.asList(IN_CALL_SERVICE_ACTION, CALL_SCREENING_SERVICE_ACTION,
                CONNECTION_SERVICE_ACTION)) {
            for (ResolveInfo resolved : packageManager.queryIntentServices(new Intent(action),
                    PackageManager.MATCH_ALL)) {
                if (resolved.serviceInfo != null) {
                    mark(detected, resolved.serviceInfo.packageName, SplitTunnelingCategory.CALLS);
                }
            }
        }
    }

    // External payment evidence readable on-device: apps handling the
    // engage shopping-cart or Chromium PAY actions. An app's own <queries>
    // declarations are not readable through PackageManager, so Afterpay/
    // Klarna-style query evidence cannot be used here.
    private static Set<String> externalPaymentApps(PackageManager packageManager) {
        final Set<String> packages = new HashSet<>();
        for (String action : Arrays.asList(ENGAGE_SHOPPING_ACTION, CHROMIUM_PAY_ACTION)) {
            for (ResolveInfo resolved : packageManager.queryIntentActivities(new Intent(action),
                    PackageManager.MATCH_ALL)) {
                if (resolved.activityInfo != null) {
                    packages.add(resolved.activityInfo.packageName);
                }
            }
            for (ResolveInfo resolved : packageManager.queryIntentServices(new Intent(action),
                    PackageManager.MATCH_ALL)) {
                if (resolved.serviceInfo != null) {
                    packages.add(resolved.serviceInfo.packageName);
                }
            }
        }
        return packages;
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
            Map<String, Set<String>> wordsByPackage, PackageManager packageManager,
            List<ApplicationInfo> selectableApps, Set<String> externalPaymentApps, boolean harvestWords) {
        for (ApplicationInfo info : selectableApps) {
            try {
                final PackageInfo packageInfo = packageManager.getPackageInfo(info.packageName,
                        PackageManager.GET_PERMISSIONS | PackageManager.GET_ACTIVITIES
                                | PackageManager.GET_SERVICES | PackageManager.GET_RECEIVERS
                                | PackageManager.GET_PROVIDERS
                                | PackageManager.GET_DISABLED_COMPONENTS);
                if (packageInfo.requestedPermissions != null) {
                    for (String permission : packageInfo.requestedPermissions) {
                        if (permission.startsWith(HEALTH_CONNECT_PERMISSION_PREFIX)) {
                            mark(detected, info.packageName, SplitTunnelingCategory.HEALTH_ONLY);
                            mark(detected, info.packageName, SplitTunnelingCategory.HEALTH);
                            break;
                        }
                    }
                }
                if (isFitnessApp(info, packageInfo)) {
                    mark(detected, info.packageName, SplitTunnelingCategory.FITNESS);
                    mark(detected, info.packageName, SplitTunnelingCategory.HEALTH);
                }
                if (info.metaData != null && info.metaData.containsKey(CAST_OPTIONS_PROVIDER_METADATA)
                        && supportsPictureInPicture(packageInfo)) {
                    mark(detected, info.packageName, SplitTunnelingCategory.VIDEO);
                }
                if ((info.flags & (ApplicationInfo.FLAG_SYSTEM
                        | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0) {
                    mark(detected, info.packageName, SplitTunnelingCategory.SYSTEM);
                }
                if (hasFinanceSdk(info, packageInfo)) {
                    mark(detected, info.packageName, SplitTunnelingCategory.BANKING);
                }
                if (isAssistantApp(packageInfo)) {
                    mark(detected, info.packageName, SplitTunnelingCategory.ASSISTANT);
                }
                if (isCallApp(packageInfo)) {
                    mark(detected, info.packageName, SplitTunnelingCategory.CALLS);
                }
                if (!isDetected(detected, info.packageName, SplitTunnelingCategory.BANKING)) {
                    markShoppingVariants(detected, info, packageInfo, packageManager,
                            externalPaymentApps.contains(info.packageName));
                }
                if (harvestWords) {
                    wordsByPackage.put(info.packageName, wordsOf(info, packageInfo));
                }
            } catch (PackageManager.NameNotFoundException ex) {
                Log.w(VpnSettings.LOG_TAG, "An installed app could not be checked for health or video", ex);
            }
        }
    }

    // Shopping plus five comparison variants (fork trial):
    // v1 current rule, v2 no billing-component signal, v3 v1 excluding
    // apps in any other category, v4 tight label/package keywords only,
    // v5 v2+v3+v4 combined. Existing Shopping/Shopping strict unchanged.
    private static void markShoppingVariants(Map<String, Set<SplitTunnelingCategory>> detected,
            ApplicationInfo info, PackageInfo packageInfo, PackageManager packageManager,
            boolean externalPaymentEvidence) {
        final boolean keyword = hasShoppingKeyword(info, packageInfo, packageManager,
                SHOPPING_KEYWORDS, true);
        final boolean tightKeyword = hasShoppingKeyword(info, packageInfo, packageManager,
                SHOPPING_KEYWORDS_TIGHT, false);
        final boolean checkout = hasCheckout(info, packageInfo, true, true);
        final boolean checkoutNoBilling = hasCheckout(info, packageInfo, true, false);
        final boolean otherCategory = inOtherCategory(detected, info);
        if (keyword && checkout) {
            mark(detected, info.packageName, SplitTunnelingCategory.SHOPPING);
            mark(detected, info.packageName, SplitTunnelingCategory.SHOPPING_V1);
            if (!otherCategory) {
                mark(detected, info.packageName, SplitTunnelingCategory.SHOPPING_V3);
            }
        }
        if (keyword && hasCheckout(info, packageInfo, false, true)) {
            mark(detected, info.packageName, SplitTunnelingCategory.SHOPPING_STRICT);
        }
        if (keyword && checkoutNoBilling) {
            mark(detected, info.packageName, SplitTunnelingCategory.SHOPPING_V2);
        }
        if (tightKeyword && checkout) {
            mark(detected, info.packageName, SplitTunnelingCategory.SHOPPING_V4);
        }
        if (tightKeyword && checkoutNoBilling && !otherCategory) {
            mark(detected, info.packageName, SplitTunnelingCategory.SHOPPING_V5);
        }
        // v6 from the seven-retailer manifest comparison: distinct payment
        // signal types plus commerce vocabulary in components, or strong
        // payment evidence plus external payment action handling.
        // Exclusion is narrow (manifest category, system, banking gated
        // by caller): broad other-category exclusion missed real retailers
        // that also declare e.g. Health Connect read permissions or handle
        // browser/email/map links, which says nothing about shopping.
        if (!excludedFromShoppingV6(info)) {
            final int paymentScore = paymentScore(info, packageInfo);
            if ((paymentScore >= 1 && hasCommerceVocab(info, packageInfo, packageManager))
                    || (paymentScore >= 2 && externalPaymentEvidence)) {
                mark(detected, info.packageName, SplitTunnelingCategory.SHOPPING_V6);
            }
            // No keyword/vocab leg, same payment evidence as v6 keywords
            // (any payment signal type: Google Pay, Chromium, payment
            // component, named payment SDK, wallet component), so this
            // list is a superset and the comparison isolates keywords.
            if (paymentScore >= 1) {
                mark(detected, info.packageName, SplitTunnelingCategory.SHOPPING_V6_NOKW);
            }
        }
    }

    // Fitness structural signals only, no keywords: Health Connect
    // exercise/steps/distance/calories permissions, activity recognition,
    // body sensors, health foreground service type, Fit/Health Connect SDKs.
    private static boolean isFitnessApp(ApplicationInfo info, PackageInfo packageInfo) {
        if (packageInfo.requestedPermissions != null) {
            for (String permission : packageInfo.requestedPermissions) {
                for (String fitnessPermission : FITNESS_HEALTH_PERMISSIONS) {
                    if (fitnessPermission.equals(permission)) {
                        return true;
                    }
                }
            }
        }
        if (matchesAnyPrefix(info, packageInfo, FITNESS_SDK_PREFIXES)) {
            return true;
        }
        if (Build.VERSION.SDK_INT >= 29 && packageInfo.services != null) {
            for (ServiceInfo service : packageInfo.services) {
                // getForegroundServiceType() is the public API 29 accessor;
                // the foregroundServiceType field itself is hidden.
                if ((service.getForegroundServiceType() & FOREGROUND_SERVICE_TYPE_HEALTH) != 0) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean isAssistantApp(PackageInfo packageInfo) {
        return hasComponentNameContaining(packageInfo.services, "voiceinteractionservice")
                || hasComponentNameContaining(packageInfo.services, "recognitionservice")
                || hasServicePermission(packageInfo.services,
                        "android.permission.BIND_VOICE_INTERACTION")
                || hasServicePermission(packageInfo.services,
                        "android.permission.BIND_SPEECH_RECOGNITION_SERVICE");
    }

    private static boolean isCallApp(PackageInfo packageInfo) {
        return hasComponentNameContaining(packageInfo.services, "incallservice")
                || hasComponentNameContaining(packageInfo.services, "callscreeningservice")
                || hasServicePermission(packageInfo.services,
                        "android.permission.BIND_INCALL_SERVICE")
                || hasServicePermission(packageInfo.services,
                        "android.permission.BIND_TELECOM_CONNECTION_SERVICE")
                || hasServicePermission(packageInfo.services,
                        "android.permission.BIND_SCREENING_SERVICE");
    }

    private static boolean hasComponentNameContaining(ComponentInfo[] components, String needle) {
        if (components != null) {
            for (ComponentInfo component : components) {
                if (component.name != null
                        && component.name.toLowerCase(Locale.ROOT).contains(needle)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean hasServicePermission(ServiceInfo[] services, String permission) {
        if (services != null) {
            for (ServiceInfo service : services) {
                if (permission.equals(service.permission)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static int paymentScore(ApplicationInfo info, PackageInfo packageInfo) {
        int score = 0;
        if (info.metaData != null && info.metaData.getBoolean(GOOGLE_PAY_CHECKOUT_METADATA)) {
            score++;
        }
        if (info.metaData != null && info.metaData.containsKey(CHROMIUM_PAYMENT_METADATA)) {
            score++;
        }
        if (hasPaymentComponent(packageInfo)) {
            score++;
        }
        if (matchesAnyPrefix(info, packageInfo, CHECKOUT_SDK_PREFIXES)) {
            score++;
        }
        if (hasComponentWord(packageInfo, "wallet")) {
            score++;
        }
        return score;
    }

    // Payment, checkout, or pay-word component, Play Billing excluded.
    private static boolean hasPaymentComponent(PackageInfo packageInfo) {
        return hasPaymentComponent(packageInfo.activities)
                || hasPaymentComponent(packageInfo.services)
                || hasPaymentComponent(packageInfo.receivers)
                || hasPaymentComponent(packageInfo.providers);
    }

    private static boolean hasPaymentComponent(ComponentInfo[] components) {
        if (components != null) {
            for (ComponentInfo component : components) {
                if (component.name != null
                        && !component.name.startsWith(PLAY_BILLING_COMPONENT_PREFIX)) {
                    final String name = component.name.toLowerCase(Locale.ROOT);
                    if (name.contains("payment") || name.contains("checkout")
                            || name.contains("tapandpay")) {
                        return true;
                    }
                    final Set<String> words = new HashSet<>();
                    addWords(words, component.name);
                    if (words.contains("pay") || words.contains("upi")) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean hasComponentWord(PackageInfo packageInfo, String word) {
        final Set<String> words = new HashSet<>();
        addComponentWords(words, packageInfo.activities);
        addComponentWords(words, packageInfo.services);
        addComponentWords(words, packageInfo.receivers);
        addComponentWords(words, packageInfo.providers);
        return words.contains(word);
    }

    private static boolean hasCommerceVocab(ApplicationInfo info, PackageInfo packageInfo,
            PackageManager packageManager) {
        final Set<String> componentWords = new HashSet<>();
        addComponentWords(componentWords, packageInfo.activities);
        addComponentWords(componentWords, packageInfo.services);
        addComponentWords(componentWords, packageInfo.receivers);
        addComponentWords(componentWords, packageInfo.providers);
        for (String vocab : COMMERCE_VOCAB) {
            if (componentWords.contains(vocab)) {
                return true;
            }
        }
        final Set<String> words = new HashSet<>();
        addWords(words, info.packageName);
        addWords(words, String.valueOf(info.loadLabel(packageManager)));
        for (String word : words) {
            if (word.contains("mart")) {
                return true;
            }
            for (String keyword : LABEL_PACKAGE_KEYWORDS) {
                if (word.startsWith(keyword)) {
                    return true;
                }
            }
        }
        return false;
    }

    // v6 exclusion only: a declared manifest category (game, video,
    // social, news, etc.) or a system app. Detected probe/health/etc.
    // categories do not exclude; large retailer apps routinely declare
    // unrelated permissions and link handlers.
    private static boolean excludedFromShoppingV6(ApplicationInfo info) {
        return (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                        && info.category != ApplicationInfo.CATEGORY_UNDEFINED)
                || (info.flags & (ApplicationInfo.FLAG_SYSTEM
                        | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0;
    }

    // Any manifest category, or a detected non-shopping category
    // (browsers, email, messaging, maps, NFC payments, banking,
    // health, cast/PiP video, system apps), counts as another category for v3/v5.
    private static boolean inOtherCategory(Map<String, Set<SplitTunnelingCategory>> detected,
            ApplicationInfo info) {
        if ((Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                        && info.category != ApplicationInfo.CATEGORY_UNDEFINED)
                || (info.flags & (ApplicationInfo.FLAG_SYSTEM
                        | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0) {
            return true;
        }
        final Set<SplitTunnelingCategory> categories = detected.get(info.packageName);
        if (categories != null) {
            for (SplitTunnelingCategory category : categories) {
                if (category != SplitTunnelingCategory.SHOPPING
                        && category != SplitTunnelingCategory.SHOPPING_STRICT
                        && category != SplitTunnelingCategory.SHOPPING_V1
                        && category != SplitTunnelingCategory.SHOPPING_V2
                        && category != SplitTunnelingCategory.SHOPPING_V3
                        && category != SplitTunnelingCategory.SHOPPING_V4
                        && category != SplitTunnelingCategory.SHOPPING_V5
                        && category != SplitTunnelingCategory.SHOPPING_V6
                        && category != SplitTunnelingCategory.SHOPPING_V6_NOKW) {
                    return true;
                }
            }
        }
        return false;
    }

    private static Set<String> wordsOf(ApplicationInfo info, PackageInfo packageInfo) {
        final Set<String> words = new HashSet<>();
        addWords(words, info.packageName);
        if (info.metaData != null) {
            for (String key : info.metaData.keySet()) {
                addWords(words, key);
            }
        }
        if (packageInfo.requestedPermissions != null) {
            for (String permission : packageInfo.requestedPermissions) {
                addWords(words, permission);
            }
        }
        addComponentWords(words, packageInfo.activities);
        addComponentWords(words, packageInfo.services);
        addComponentWords(words, packageInfo.receivers);
        addComponentWords(words, packageInfo.providers);
        return words;
    }

    private static void addComponentWords(Set<String> words, ComponentInfo[] components) {
        if (components != null) {
            for (ComponentInfo component : components) {
                addWords(words, component.name);
            }
        }
    }

    private static boolean hasFinanceSdk(ApplicationInfo info, PackageInfo packageInfo) {
        if (matchesAnyPrefix(info, packageInfo, FINANCE_SDK_PREFIXES)) {
            return true;
        }
        return matchesAnyPrefix(info, packageInfo, AGGREGATOR_SDK_PREFIXES)
                && hasBiometric(packageInfo);
    }

    private static boolean hasBiometric(PackageInfo packageInfo) {
        if (packageInfo.requestedPermissions != null) {
            for (String permission : packageInfo.requestedPermissions) {
                if ("android.permission.USE_BIOMETRIC".equals(permission)
                        || "android.permission.USE_FINGERPRINT".equals(permission)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean matchesAnyPrefix(ApplicationInfo info, PackageInfo packageInfo, String[] prefixes) {
        if (matchesPrefix(info.packageName, prefixes)) {
            return true;
        }
        if (info.metaData != null) {
            for (String key : info.metaData.keySet()) {
                if (matchesPrefix(key, prefixes)) {
                    return true;
                }
            }
        }
        if (packageInfo.requestedPermissions != null) {
            for (String permission : packageInfo.requestedPermissions) {
                if (matchesPrefix(permission, prefixes)) {
                    return true;
                }
            }
        }
        return hasComponent(packageInfo.activities, prefixes)
                || hasComponent(packageInfo.services, prefixes)
                || hasComponent(packageInfo.receivers, prefixes)
                || hasComponent(packageInfo.providers, prefixes);
    }

    private static boolean hasComponent(ComponentInfo[] components, String[] prefixes) {
        if (components != null) {
            for (ComponentInfo component : components) {
                if (component.name != null && matchesPrefix(component.name, prefixes)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean matchesPrefix(String value, String[] prefixes) {
        for (String prefix : prefixes) {
            if (value.startsWith(prefix)) {
                return true;
            }
        }
        return false;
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

    private static boolean isDetected(Map<String, Set<SplitTunnelingCategory>> detected, String packageName,
            SplitTunnelingCategory category) {
        final Set<SplitTunnelingCategory> categories = detected.get(packageName);
        return categories != null && categories.contains(category);
    }

    // Strict shopping excludes every named payment SDK: only the Google Pay
    // and Chromium payment flags and own checkout, payment, or billing
    // components count there.
    private static boolean hasCheckout(ApplicationInfo info, PackageInfo packageInfo, boolean namedSdks,
            boolean includeBilling) {
        if (info.metaData != null && (info.metaData.getBoolean(GOOGLE_PAY_CHECKOUT_METADATA)
                || info.metaData.containsKey(CHROMIUM_PAYMENT_METADATA))) {
            return true;
        }
        if (namedSdks && matchesAnyPrefix(info, packageInfo, CHECKOUT_SDK_PREFIXES)) {
            return true;
        }
        // Retailers with their own checkout name a component for it. Strict
        // shopping skips named SDK components, so a payment sheet from a
        // named SDK cannot count through the payment word.
        return hasCheckoutComponent(packageInfo.activities, namedSdks, includeBilling)
                || hasCheckoutComponent(packageInfo.services, namedSdks, includeBilling)
                || hasCheckoutComponent(packageInfo.receivers, namedSdks, includeBilling)
                || hasCheckoutComponent(packageInfo.providers, namedSdks, includeBilling);
    }

    private static boolean hasCheckoutComponent(ComponentInfo[] components, boolean namedSdks,
            boolean includeBilling) {
        if (components != null) {
            for (ComponentInfo component : components) {
                if (component.name != null
                        && !component.name.startsWith(PLAY_BILLING_COMPONENT_PREFIX)
                        && (namedSdks || !matchesPrefix(component.name, CHECKOUT_SDK_PREFIXES))) {
                    final String name = component.name.toLowerCase(Locale.ROOT);
                    if (name.contains("checkout") || name.contains("payment")
                            || (includeBilling && name.contains("billing"))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    // Keyword guard, generic only: a label or package word starting with a
    // shopping keyword (or containing "mart", as in a big-box name), or a
    // component word that is a shopping keyword. Checkout, payment, and
    // billing are not keywords, so a checkout component cannot supply its own keyword;
    // a cart, deals, grocery, pickup, or similar component can.
    private static boolean hasShoppingKeyword(ApplicationInfo info, PackageInfo packageInfo,
            PackageManager packageManager, String[] keywords, boolean componentKeywords) {
        final Set<String> words = new HashSet<>();
        addWords(words, info.packageName);
        addWords(words, String.valueOf(info.loadLabel(packageManager)));
        for (String word : words) {
            if (word.contains("mart")) {
                return true;
            }
            for (String keyword : keywords) {
                if (word.startsWith(keyword)) {
                    return true;
                }
            }
        }
        if (!componentKeywords) {
            return false;
        }
        final Set<String> componentWords = new HashSet<>();
        addComponentWords(componentWords, packageInfo.activities);
        addComponentWords(componentWords, packageInfo.services);
        addComponentWords(componentWords, packageInfo.receivers);
        addComponentWords(componentWords, packageInfo.providers);
        for (String keyword : keywords) {
            if (componentWords.contains(keyword)) {
                return true;
            }
        }
        return false;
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

    static final class Detection {

        final Map<String, Set<SplitTunnelingCategory>> categories;

        final Map<String, Set<String>> words;

        Detection(Map<String, Set<SplitTunnelingCategory>> categories, Map<String, Set<String>> words) {
            this.categories = categories;
            this.words = words;
        }
    }
}
