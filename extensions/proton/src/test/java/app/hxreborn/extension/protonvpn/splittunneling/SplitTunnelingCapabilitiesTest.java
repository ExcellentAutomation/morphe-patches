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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import java.io.IOException;
import java.io.StringReader;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.util.Xml;

import app.hxreborn.extension.proton.PatchedBuild;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.shadows.ShadowPackageManager;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;

@RunWith(RobolectricTestRunner.class)
public final class SplitTunnelingCapabilitiesTest {

    private static final String MAIL_APP = "com.example.mail";

    private static final String MESSAGES_APP = "com.example.messages";

    private static final String MAPS_APP = "com.example.places";

    private static final String WALLET_APP = "com.example.wallet";

    private static final String BANK_APP = "com.example.bankapp";

    private static final String SHOP_APP = "com.example.shopapp";

    private static final String PLAIN_APP = "com.example.plain";

    private static final String HOST_APDU_ACTION = "android.nfc.cardemulation.action.HOST_APDU_SERVICE";

    private static final String BIND_NFC_SERVICE = "android.permission.BIND_NFC_SERVICE";

    private static final String PAYMENT_DESCRIPTION = "<host-apdu-service xmlns:android=\"http://schemas.android.com/apk/res/android\">"
            + "<aid-group android:category=\"payment\"><aid-filter android:name=\"A0000000041010\"/></aid-group>"
            + "</host-apdu-service>";

    private static final String OTHER_DESCRIPTION = "<host-apdu-service xmlns:android=\"http://schemas.android.com/apk/res/android\">"
            + "<aid-group android:category=\"other\"><aid-filter android:name=\"F0010203040506\"/></aid-group>"
            + "</host-apdu-service>";

    private static final String EMPTY_DESCRIPTION = "<host-apdu-service xmlns:android=\"http://schemas.android.com/apk/res/android\"/>";

    private ShadowPackageManager packages;

    private PackageManager packageManager;

    @Before
    public void installNothing() {
        final Context context = PatchedBuild.useApplicationContext();
        this.packageManager = context.getPackageManager();
        this.packages = shadowOf(this.packageManager);
    }

    private void installOpener(String packageName, String action, String scheme) {
        install(packageName);
        addOpener(packageName, action, scheme);
    }

    private void addOpener(String packageName, String action, String scheme) {
        final ComponentName activity = new ComponentName(packageName, packageName + ".Open");
        this.packages.addActivityIfNotPresent(activity);
        final IntentFilter filter = new IntentFilter(action);
        filter.addCategory(Intent.CATEGORY_DEFAULT);
        if (scheme != null) {
            filter.addDataScheme(scheme);
        }
        this.packages.addIntentFilterForActivity(activity, filter);
    }

    private void installCardService(String packageName, String permission) throws PackageManager.NameNotFoundException {
        install(packageName);
        final ServiceInfo service = new ServiceInfo();
        service.packageName = packageName;
        service.name = packageName + ".Card";
        service.permission = permission;
        service.applicationInfo = this.packageManager.getApplicationInfo(packageName, 0);
        this.packages.addOrUpdateService(service);
        this.packages.addIntentFilterForService(new ComponentName(packageName, service.name),
                new IntentFilter(HOST_APDU_ACTION));
    }

    private void installIssuerService(String packageName) throws PackageManager.NameNotFoundException {
        install(packageName);
        final ServiceInfo service = new ServiceInfo();
        service.packageName = packageName;
        service.name = packageName + ".Issuer";
        service.applicationInfo = this.packageManager.getApplicationInfo(packageName, 0);
        this.packages.addOrUpdateService(service);
        this.packages.addIntentFilterForService(new ComponentName(packageName, service.name),
                new IntentFilter("com.google.android.gms.tapandpay.issuer.GENERATE_PAYMENT_CREDENTIALS"));
    }

    private void installWithMetaData(String packageName, String key) {
        final PackageInfo info = new PackageInfo();
        info.packageName = packageName;
        info.applicationInfo = new android.content.pm.ApplicationInfo();
        info.applicationInfo.packageName = packageName;
        info.applicationInfo.metaData = new android.os.Bundle();
        info.applicationInfo.metaData.putString(key, "2.20");
        this.packages.installPackage(info);
    }

    private void installWithBooleanMetaData(String packageName, String key, boolean value) {
        final PackageInfo info = new PackageInfo();
        info.packageName = packageName;
        info.applicationInfo = new android.content.pm.ApplicationInfo();
        info.applicationInfo.packageName = packageName;
        info.applicationInfo.metaData = new android.os.Bundle();
        info.applicationInfo.metaData.putBoolean(key, value);
        this.packages.installPackage(info);
    }

    private void installCheckoutAppWithPermissions(String packageName, String... permissions) {
        final PackageInfo info = new PackageInfo();
        info.packageName = packageName;
        info.applicationInfo = new android.content.pm.ApplicationInfo();
        info.applicationInfo.packageName = packageName;
        info.applicationInfo.metaData = new android.os.Bundle();
        info.applicationInfo.metaData.putBoolean("com.google.android.gms.wallet.api.enabled", true);
        info.requestedPermissions = permissions;
        this.packages.installPackage(info);
    }

    private void installWithPermissions(String packageName, String... permissions) {
        final PackageInfo info = new PackageInfo();
        info.packageName = packageName;
        info.applicationInfo = new android.content.pm.ApplicationInfo();
        info.applicationInfo.packageName = packageName;
        info.requestedPermissions = permissions;
        this.packages.installPackage(info);
    }

    private void installFullApp(String packageName, String metaDataKey,
            String[] permissions, String... activityNames) {
        final PackageInfo info = new PackageInfo();
        info.packageName = packageName;
        info.applicationInfo = new android.content.pm.ApplicationInfo();
        info.applicationInfo.packageName = packageName;
        if (metaDataKey != null) {
            info.applicationInfo.metaData = new android.os.Bundle();
            info.applicationInfo.metaData.putString(metaDataKey, "test");
        }
        info.requestedPermissions = permissions;
        info.activities = new android.content.pm.ActivityInfo[activityNames.length];
        for (int index = 0; index < activityNames.length; index++) {
            final android.content.pm.ActivityInfo activity = new android.content.pm.ActivityInfo();
            activity.packageName = packageName;
            activity.name = activityNames[index];
            info.activities[index] = activity;
        }
        this.packages.installPackage(info);
    }

    private void installStreamingApp(String packageName, boolean cast, boolean pictureInPicture) {
        final PackageInfo info = new PackageInfo();
        info.packageName = packageName;
        info.applicationInfo = new android.content.pm.ApplicationInfo();
        info.applicationInfo.packageName = packageName;
        if (cast) {
            info.applicationInfo.metaData = new android.os.Bundle();
            info.applicationInfo.metaData.putString(
                    "com.google.android.gms.cast.framework.OPTIONS_PROVIDER_CLASS_NAME",
                    "com.example.CastOptionsProvider");
        }
        final android.content.pm.ActivityInfo activity = new android.content.pm.ActivityInfo();
        activity.packageName = packageName;
        activity.name = packageName + ".PlayerActivity";
        if (pictureInPicture) {
            activity.flags = 0x400000;
        }
        info.activities = new android.content.pm.ActivityInfo[] {activity};
        this.packages.installPackage(info);
    }

    private void installPlaidApp(String packageName, boolean activity, boolean metaData, String... permissions) {
        final PackageInfo info = new PackageInfo();
        info.packageName = packageName;
        info.applicationInfo = new android.content.pm.ApplicationInfo();
        info.applicationInfo.packageName = packageName;
        if (metaData) {
            info.applicationInfo.metaData = new android.os.Bundle();
            info.applicationInfo.metaData.putString("com.plaid.link.public_key", "test");
        }
        info.requestedPermissions = permissions;
        if (activity) {
            final android.content.pm.ActivityInfo plaidActivity = new android.content.pm.ActivityInfo();
            plaidActivity.packageName = packageName;
            plaidActivity.name = "com.plaid.link.LinkActivity";
            info.activities = new android.content.pm.ActivityInfo[] {plaidActivity};
        }
        this.packages.installPackage(info);
    }

    private void installFinanceSdkApp(String packageName, String activityName) {
        final PackageInfo info = new PackageInfo();
        info.packageName = packageName;
        info.applicationInfo = new android.content.pm.ApplicationInfo();
        info.applicationInfo.packageName = packageName;
        final android.content.pm.ActivityInfo activity = new android.content.pm.ActivityInfo();
        activity.packageName = packageName;
        activity.name = activityName;
        info.activities = new android.content.pm.ActivityInfo[] {activity};
        this.packages.installPackage(info);
    }

    private void install(String packageName) {
        final PackageInfo info = new PackageInfo();
        info.packageName = packageName;
        info.applicationInfo = new android.content.pm.ApplicationInfo();
        info.applicationInfo.packageName = packageName;
        this.packages.installPackage(info);
    }

    private static XmlPullParser parser(String xml) throws XmlPullParserException {
        final XmlPullParser parser = Xml.newPullParser();
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true);
        parser.setInput(new StringReader(xml));
        return parser;
    }

    @Test
    public void detectsAnEmailAppByItsMailtoHandler() {
        installOpener(MAIL_APP, Intent.ACTION_SENDTO, "mailto");
        installOpener(PLAIN_APP, Intent.ACTION_SENDTO, "tel");

        final Map<String, Set<SplitTunnelingCategory>> detected = SplitTunnelingCapabilities.read(this.packageManager, this.packageManager.getInstalledApplications(0));

        assertEquals(EnumSet.of(SplitTunnelingCategory.EMAIL), detected.get(MAIL_APP));
        assertNull(detected.get(PLAIN_APP));
    }

    @Test
    public void detectsAMessagingAppByItsSmsAndSmstoHandlers() {
        installOpener(MESSAGES_APP, Intent.ACTION_SENDTO, "smsto");
        installOpener("com.example.dialer", Intent.ACTION_VIEW, "sms");
        installOpener(MAIL_APP, Intent.ACTION_SENDTO, "mailto");

        final Map<String, Set<SplitTunnelingCategory>> detected = SplitTunnelingCapabilities.read(this.packageManager, this.packageManager.getInstalledApplications(0));

        assertEquals(EnumSet.of(SplitTunnelingCategory.MESSAGING), detected.get(MESSAGES_APP));
        assertEquals(EnumSet.of(SplitTunnelingCategory.MESSAGING), detected.get("com.example.dialer"));
        assertFalse(detected.get(MAIL_APP).contains(SplitTunnelingCategory.MESSAGING));
    }

    @Test
    public void detectsACallsAppByItsTelHandler() {
        installOpener("com.example.dialer", Intent.ACTION_DIAL, "tel");
        installOpener("com.example.voip", Intent.ACTION_VIEW, "tel");
        install(PLAIN_APP);

        final Map<String, Set<SplitTunnelingCategory>> detected = SplitTunnelingCapabilities
            .read(this.packageManager, this.packageManager.getInstalledApplications(0));

        assertEquals(EnumSet.of(SplitTunnelingCategory.CALLS), detected.get("com.example.dialer"));
        assertEquals(EnumSet.of(SplitTunnelingCategory.CALLS), detected.get("com.example.voip"));
        assertNull(detected.get(PLAIN_APP));
    }

    @Test
    public void detectsACallsAppByItsTelecomService() throws PackageManager.NameNotFoundException {
        install("com.example.screening");
        final ServiceInfo service = new ServiceInfo();
        service.packageName = "com.example.screening";
        service.name = "com.example.screening.CallScreeningService";
        service.permission = "android.permission.BIND_SCREENING_SERVICE";
        service.applicationInfo = this.packageManager.getApplicationInfo("com.example.screening", 0);
        this.packages.addOrUpdateService(service);
        this.packages.addIntentFilterForService(
                new ComponentName("com.example.screening", service.name),
                new IntentFilter("android.telecom.CallScreeningService"));
        install(PLAIN_APP);

        final Map<String, Set<SplitTunnelingCategory>> detected = SplitTunnelingCapabilities
            .read(this.packageManager, this.packageManager.getInstalledApplications(0));

        assertEquals(EnumSet.of(SplitTunnelingCategory.CALLS), detected.get("com.example.screening"));
        assertNull(detected.get(PLAIN_APP));
    }

    @Test
    public void detectsAMapsAppByItsGeoHandler() {
        installOpener(MAPS_APP, Intent.ACTION_VIEW, "geo");

        final Map<String, Set<SplitTunnelingCategory>> detected = SplitTunnelingCapabilities.read(this.packageManager, this.packageManager.getInstalledApplications(0));

        assertEquals(EnumSet.of(SplitTunnelingCategory.MAPS), detected.get(MAPS_APP));
    }

    @Test
    public void keepsEveryCategoryOfAnAppThatOpensSeveralLinkTypes() {
        installOpener(MAIL_APP, Intent.ACTION_SENDTO, "mailto");
        addOpener(MAIL_APP, Intent.ACTION_SENDTO, "smsto");

        final Map<String, Set<SplitTunnelingCategory>> detected = SplitTunnelingCapabilities.read(this.packageManager, this.packageManager.getInstalledApplications(0));

        assertEquals(EnumSet.of(SplitTunnelingCategory.EMAIL, SplitTunnelingCategory.MESSAGING),
                detected.get(MAIL_APP));
    }

    @Test
    public void ignoresACardServiceThatDoesNotRequireTheNfcBindPermission()
            throws PackageManager.NameNotFoundException {
        installCardService(WALLET_APP, null);

        // Not NFC payments; the wallet word in its component name still
        // matches Shopping v6 no keywords.
        assertEquals(EnumSet.of(SplitTunnelingCategory.SHOPPING_V6_NOKW),
                SplitTunnelingCapabilities.read(this.packageManager,
                        this.packageManager.getInstalledApplications(0)).get(WALLET_APP));
    }

    @Test
    public void ignoresACardServiceWithoutADescription() throws PackageManager.NameNotFoundException {
        installCardService(WALLET_APP, BIND_NFC_SERVICE);

        assertEquals(EnumSet.of(SplitTunnelingCategory.SHOPPING_V6_NOKW),
                SplitTunnelingCapabilities.read(this.packageManager,
                        this.packageManager.getInstalledApplications(0)).get(WALLET_APP));
    }

    @Test
    public void acceptsAServiceDescriptionWithAPaymentAidGroup() throws XmlPullParserException, IOException {
        assertTrue(SplitTunnelingCapabilities.registersPaymentGroup(parser(PAYMENT_DESCRIPTION)));
    }

    @Test
    public void rejectsAServiceDescriptionWithOnlyAnotherAidGroup() throws XmlPullParserException, IOException {
        assertFalse(SplitTunnelingCapabilities.registersPaymentGroup(parser(OTHER_DESCRIPTION)));
    }

    @Test
    public void rejectsAServiceDescriptionWithoutAidGroups() throws XmlPullParserException, IOException {
        assertFalse(SplitTunnelingCapabilities.registersPaymentGroup(parser(EMPTY_DESCRIPTION)));
    }


    @Test
    public void detectsABankingAppByItsTapAndPayIssuerService() throws PackageManager.NameNotFoundException {
        installIssuerService(BANK_APP);
        install(PLAIN_APP);

        final Map<String, Set<SplitTunnelingCategory>> detected = SplitTunnelingCapabilities
            .read(this.packageManager, this.packageManager.getInstalledApplications(0));

        assertEquals(EnumSet.of(SplitTunnelingCategory.BANKING), detected.get(BANK_APP));
        assertNull(detected.get(PLAIN_APP));
    }

    @Test
    public void detectsABankingAppByItsSamsungPayIssuerMetaData() {
        installWithMetaData(BANK_APP, "spay_sdk_api_level");

        final Map<String, Set<SplitTunnelingCategory>> detected = SplitTunnelingCapabilities
            .read(this.packageManager, this.packageManager
                .getInstalledApplications(PackageManager.GET_META_DATA));

        assertEquals(EnumSet.of(SplitTunnelingCategory.BANKING), detected.get(BANK_APP));
    }

    @Test
    public void detectsABankingAppByItsMfoundryPackagePrefix() {
        install("com.mfoundry.mb.android.mb_447_1");
        install(PLAIN_APP);

        final Map<String, Set<SplitTunnelingCategory>> detected = SplitTunnelingCapabilities
            .read(this.packageManager, this.packageManager.getInstalledApplications(0));

        assertEquals(EnumSet.of(SplitTunnelingCategory.BANKING),
                detected.get("com.mfoundry.mb.android.mb_447_1"));
        assertNull(detected.get(PLAIN_APP));
    }


    private void installCheckoutSdkApp(String packageName, String... activityNames) {
        final PackageInfo info = new PackageInfo();
        info.packageName = packageName;
        info.applicationInfo = new android.content.pm.ApplicationInfo();
        info.applicationInfo.packageName = packageName;
        info.activities = new android.content.pm.ActivityInfo[activityNames.length];
        for (int index = 0; index < activityNames.length; index++) {
            final android.content.pm.ActivityInfo activity = new android.content.pm.ActivityInfo();
            activity.packageName = packageName;
            activity.name = activityNames[index];
            info.activities[index] = activity;
        }
        this.packages.installPackage(info);
    }

    @Test
    public void detectsAShoppingAppByCheckoutFlagOnly() {
        installCheckoutAppWithPermissions(SHOP_APP);
        installWithBooleanMetaData(PLAIN_APP, "com.google.android.gms.wallet.api.enabled", false);

        final Map<String, Set<SplitTunnelingCategory>> detected = SplitTunnelingCapabilities
            .read(this.packageManager, this.packageManager
                .getInstalledApplications(PackageManager.GET_META_DATA));

        assertEquals(EnumSet.of(SplitTunnelingCategory.SHOPPING, SplitTunnelingCategory.SHOPPING_STRICT,
                        SplitTunnelingCategory.SHOPPING_V1, SplitTunnelingCategory.SHOPPING_V2,
                        SplitTunnelingCategory.SHOPPING_V3, SplitTunnelingCategory.SHOPPING_V4,
                        SplitTunnelingCategory.SHOPPING_V5, SplitTunnelingCategory.SHOPPING_V6,
                        SplitTunnelingCategory.SHOPPING_V6_NOKW),
                detected.get(SHOP_APP));
        assertNull(detected.get(PLAIN_APP));
    }

    @Test
    public void shoppingNeedsAnyCheckoutAndAKeyword() {
        // Any checkout SDK counts, not only Google Pay, with a keyword.
        installCheckoutSdkApp("com.example.foodeats", "com.stripe.android.PaymentSheetActivity");
        installCheckoutSdkApp("com.example.grocerystore", "com.example.CheckoutActivity");
        // Checkout without a shopping keyword counts only for the
        // no-keywords v6 comparison category.
        installCheckoutSdkApp(PLAIN_APP, "com.stripe.android.PaymentSheetActivity");
        // A shopping keyword without any checkout does not count.
        install("com.example.shoponly");

        final Map<String, Set<SplitTunnelingCategory>> detected = SplitTunnelingCapabilities
            .read(this.packageManager, this.packageManager
                .getInstalledApplications(PackageManager.GET_META_DATA));

        // Loose food/eats keyword: v1/v2/v3 only, not tight v4/v5.
        assertEquals(EnumSet.of(SplitTunnelingCategory.SHOPPING, SplitTunnelingCategory.SHOPPING_V1,
                        SplitTunnelingCategory.SHOPPING_V2, SplitTunnelingCategory.SHOPPING_V3,
                        SplitTunnelingCategory.SHOPPING_V6_NOKW),
                detected.get("com.example.foodeats"));
        // Grocery keyword is not v6 commerce vocab (no shop/store/cart/
        // order/product component or label/package word), so v6 keywords
        // misses it; v6 no-keywords catches the checkout component.
        assertEquals(EnumSet.of(SplitTunnelingCategory.SHOPPING, SplitTunnelingCategory.SHOPPING_STRICT,
                        SplitTunnelingCategory.SHOPPING_V1, SplitTunnelingCategory.SHOPPING_V2,
                        SplitTunnelingCategory.SHOPPING_V3, SplitTunnelingCategory.SHOPPING_V4,
                        SplitTunnelingCategory.SHOPPING_V5,
                        SplitTunnelingCategory.SHOPPING_V6_NOKW),
                detected.get("com.example.grocerystore"));
        assertEquals(EnumSet.of(SplitTunnelingCategory.SHOPPING_V6_NOKW),
                detected.get(PLAIN_APP));
        assertNull(detected.get("com.example.shoponly"));
    }

    @Test
    public void shoppingCapturesBigRetailersByGenericSignals() {
        // Package carries a shopping word, own checkout component.
        installCheckoutSdkApp("com.example.mshop.shopping", "com.example.checkout.CheckoutActivity");
        // Big-box name containing "mart", own payment component.
        installCheckoutSdkApp("com.example.bigboxmart", "com.example.payments.PaymentActivity");
        // No shopping word in name or package: cart and deals components
        // supply the keyword, checkout component supplies the checkout.
        installCheckoutSdkApp("com.example.bullseye", "com.example.checkout.CheckoutActivity",
                "com.example.cart.CartActivity", "com.example.deals.DealsActivity");

        final Map<String, Set<SplitTunnelingCategory>> detected = SplitTunnelingCapabilities
            .read(this.packageManager, this.packageManager
                .getInstalledApplications(PackageManager.GET_META_DATA));

        assertEquals(EnumSet.of(SplitTunnelingCategory.SHOPPING, SplitTunnelingCategory.SHOPPING_STRICT,
                        SplitTunnelingCategory.SHOPPING_V1, SplitTunnelingCategory.SHOPPING_V2,
                        SplitTunnelingCategory.SHOPPING_V3, SplitTunnelingCategory.SHOPPING_V4,
                        SplitTunnelingCategory.SHOPPING_V5, SplitTunnelingCategory.SHOPPING_V6,
                        SplitTunnelingCategory.SHOPPING_V6_NOKW),
                detected.get("com.example.mshop.shopping"));
        assertEquals(EnumSet.of(SplitTunnelingCategory.SHOPPING, SplitTunnelingCategory.SHOPPING_STRICT,
                        SplitTunnelingCategory.SHOPPING_V1, SplitTunnelingCategory.SHOPPING_V2,
                        SplitTunnelingCategory.SHOPPING_V3, SplitTunnelingCategory.SHOPPING_V4,
                        SplitTunnelingCategory.SHOPPING_V5, SplitTunnelingCategory.SHOPPING_V6,
                        SplitTunnelingCategory.SHOPPING_V6_NOKW),
                detected.get("com.example.bigboxmart"));
        // Component-only keyword: not tight v4/v5.
        assertEquals(EnumSet.of(SplitTunnelingCategory.SHOPPING, SplitTunnelingCategory.SHOPPING_STRICT,
                        SplitTunnelingCategory.SHOPPING_V1, SplitTunnelingCategory.SHOPPING_V2,
                        SplitTunnelingCategory.SHOPPING_V3, SplitTunnelingCategory.SHOPPING_V6,
                        SplitTunnelingCategory.SHOPPING_V6_NOKW),
                detected.get("com.example.bullseye"));
    }

    @Test
    public void shoppingExcludesBankingApps() {
        installCheckoutSdkApp("com.example.shopbank", "com.miteksystems.misnap.workflow.MiSnapWorkflowActivity",
                "com.stripe.android.PaymentSheetActivity");

        final Map<String, Set<SplitTunnelingCategory>> detected = SplitTunnelingCapabilities
            .read(this.packageManager, this.packageManager
                .getInstalledApplications(PackageManager.GET_META_DATA));

        assertEquals(EnumSet.of(SplitTunnelingCategory.BANKING), detected.get("com.example.shopbank"));
    }

    @Test
    public void shoppingByChromiumPaymentAndOwnBillingSignals() {
        // Each new checkout signal captures with a shopping keyword.
        installWithMetaData("com.example.shopchrome", "org.chromium.default_payment_method_name");
        installCheckoutSdkApp("com.example.storebilling", "com.example.billing.ProxyBillingActivity");
        installWithPermissions("com.example.shopplay", "com.android.vending.BILLING");
        installWithMetaData("com.example.shopmeta", "com.google.android.play.billingclient.version");
        // Play Billing proxy component with a keyword does not count either.
        installCheckoutSdkApp("com.example.shopproxy",
                "com.android.billingclient.api.ProxyBillingActivity");
        // The same signals without a shopping keyword do not count.
        installWithMetaData("com.example.plainchromium", "org.chromium.default_payment_method_name");
        installCheckoutSdkApp("com.example.plainbilling", "com.example.billing.ProxyBillingActivity");
        installWithPermissions("com.example.plainplay", "com.android.vending.BILLING");
        installWithMetaData("com.example.plainmeta", "com.google.android.play.billingclient.version");
        // Banking apps stay out even with a billing component and keyword.
        installCheckoutSdkApp("com.example.shopbankbilling",
                "com.miteksystems.misnap.workflow.MiSnapWorkflowActivity",
                "com.example.billing.ProxyBillingActivity");

        final Map<String, Set<SplitTunnelingCategory>> detected = SplitTunnelingCapabilities
            .read(this.packageManager, this.packageManager
                .getInstalledApplications(PackageManager.GET_META_DATA));

        assertEquals(EnumSet.of(SplitTunnelingCategory.SHOPPING, SplitTunnelingCategory.SHOPPING_STRICT,
                        SplitTunnelingCategory.SHOPPING_V1, SplitTunnelingCategory.SHOPPING_V2,
                        SplitTunnelingCategory.SHOPPING_V3, SplitTunnelingCategory.SHOPPING_V4,
                        SplitTunnelingCategory.SHOPPING_V5, SplitTunnelingCategory.SHOPPING_V6,
                        SplitTunnelingCategory.SHOPPING_V6_NOKW),
                detected.get("com.example.shopchrome"));
        // Billing-only signal: not no-billing v2/v5.
        assertEquals(EnumSet.of(SplitTunnelingCategory.SHOPPING, SplitTunnelingCategory.SHOPPING_STRICT,
                        SplitTunnelingCategory.SHOPPING_V1, SplitTunnelingCategory.SHOPPING_V3,
                        SplitTunnelingCategory.SHOPPING_V4),
                detected.get("com.example.storebilling"));
        // Play Billing permission and meta-data no longer count, even
        // with a shopping keyword.
        assertNull(detected.get("com.example.shopplay"));
        assertNull(detected.get("com.example.shopmeta"));
        assertNull(detected.get("com.example.shopproxy"));
        assertEquals(EnumSet.of(SplitTunnelingCategory.SHOPPING_V6_NOKW),
                detected.get("com.example.plainchromium"));
        assertNull(detected.get("com.example.plainbilling"));
        assertNull(detected.get("com.example.plainplay"));
        assertNull(detected.get("com.example.plainmeta"));
        assertEquals(EnumSet.of(SplitTunnelingCategory.BANKING),
                detected.get("com.example.shopbankbilling"));
    }


    @Test
    public void shoppingVariantsCompareTighterRules() {
        // Amazon-like: payment component plus shopping keyword, all variants.
        installCheckoutSdkApp("com.example.mshop.shopping",
                "com.example.payments.tapandpay.SdkActivity");
        // Billing-only plus keyword: v1, not v2/v5.
        installCheckoutSdkApp("com.example.storebilling", "com.example.billing.ProxyBillingActivity");
        // Game manifest category plus payment and store keyword: v1, not v3/v5.
        installCategorisedCheckoutApp("com.example.game.store",
                android.content.pm.ApplicationInfo.CATEGORY_GAME,
                "com.example.payments.PaymentActivity");
        // Loose sale keyword plus checkout: v1, not v4/v5.
        installCheckoutSdkApp("com.example.saleapp", "com.example.checkout.CheckoutActivity");
        // Component-only cart keyword plus checkout: v1, not v4/v5.
        installCheckoutSdkApp("com.example.bullseye", "com.example.checkout.CheckoutActivity",
                "com.example.cart.CartActivity");

        final Map<String, Set<SplitTunnelingCategory>> detected = SplitTunnelingCapabilities
            .read(this.packageManager, this.packageManager
                .getInstalledApplications(PackageManager.GET_META_DATA));

        assertTrue(detected.get("com.example.mshop.shopping")
                .containsAll(EnumSet.of(SplitTunnelingCategory.SHOPPING_V1,
                        SplitTunnelingCategory.SHOPPING_V2, SplitTunnelingCategory.SHOPPING_V3,
                        SplitTunnelingCategory.SHOPPING_V4, SplitTunnelingCategory.SHOPPING_V5)));
        assertTrue(detected.get("com.example.storebilling")
                .contains(SplitTunnelingCategory.SHOPPING_V1));
        assertFalse(detected.get("com.example.storebilling")
                .contains(SplitTunnelingCategory.SHOPPING_V2));
        assertFalse(detected.get("com.example.storebilling")
                .contains(SplitTunnelingCategory.SHOPPING_V5));
        assertTrue(detected.get("com.example.game.store")
                .contains(SplitTunnelingCategory.SHOPPING_V1));
        assertFalse(detected.get("com.example.game.store")
                .contains(SplitTunnelingCategory.SHOPPING_V3));
        assertFalse(detected.get("com.example.game.store")
                .contains(SplitTunnelingCategory.SHOPPING_V5));
        assertTrue(detected.get("com.example.saleapp")
                .contains(SplitTunnelingCategory.SHOPPING_V1));
        assertFalse(detected.get("com.example.saleapp")
                .contains(SplitTunnelingCategory.SHOPPING_V4));
        assertFalse(detected.get("com.example.saleapp")
                .contains(SplitTunnelingCategory.SHOPPING_V5));
        assertTrue(detected.get("com.example.bullseye")
                .contains(SplitTunnelingCategory.SHOPPING_V1));
        assertFalse(detected.get("com.example.bullseye")
                .contains(SplitTunnelingCategory.SHOPPING_V4));
        assertFalse(detected.get("com.example.bullseye")
                .contains(SplitTunnelingCategory.SHOPPING_V5));
    }

    private void installCategorisedCheckoutApp(String packageName, int category,
            String... activityNames) {
        final PackageInfo info = new PackageInfo();
        info.packageName = packageName;
        info.applicationInfo = new android.content.pm.ApplicationInfo();
        info.applicationInfo.packageName = packageName;
        info.applicationInfo.category = category;
        info.activities = new android.content.pm.ActivityInfo[activityNames.length];
        for (int index = 0; index < activityNames.length; index++) {
            final android.content.pm.ActivityInfo activity = new android.content.pm.ActivityInfo();
            activity.packageName = packageName;
            activity.name = activityNames[index];
            info.activities[index] = activity;
        }
        this.packages.installPackage(info);
    }


    @Test
    public void detectsSystemAppsAndExcludesThemFromShoppingV3AndV5() {
        installSystemApp("com.example.camera", android.content.pm.ApplicationInfo.FLAG_SYSTEM);
        installSystemApp("com.example.updated",
                android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP);
        install("com.example.userapp");
        // System app with shopping keyword and checkout: v1 yes, v3/v5 no.
        installSystemCheckoutApp("com.example.system.store",
                android.content.pm.ApplicationInfo.FLAG_SYSTEM,
                "com.example.payments.PaymentActivity");

        final Map<String, Set<SplitTunnelingCategory>> detected = SplitTunnelingCapabilities
            .read(this.packageManager, this.packageManager
                .getInstalledApplications(PackageManager.GET_META_DATA));

        assertEquals(EnumSet.of(SplitTunnelingCategory.SYSTEM), detected.get("com.example.camera"));
        assertEquals(EnumSet.of(SplitTunnelingCategory.SYSTEM), detected.get("com.example.updated"));
        assertNull(detected.get("com.example.userapp"));
        assertTrue(detected.get("com.example.system.store")
                .containsAll(EnumSet.of(SplitTunnelingCategory.SYSTEM,
                        SplitTunnelingCategory.SHOPPING_V1)));
        assertFalse(detected.get("com.example.system.store")
                .contains(SplitTunnelingCategory.SHOPPING_V3));
        assertFalse(detected.get("com.example.system.store")
                .contains(SplitTunnelingCategory.SHOPPING_V5));
    }

    private void installSystemApp(String packageName, int flags) {
        final PackageInfo info = new PackageInfo();
        info.packageName = packageName;
        info.applicationInfo = new android.content.pm.ApplicationInfo();
        info.applicationInfo.packageName = packageName;
        info.applicationInfo.flags = flags;
        this.packages.installPackage(info);
    }

    private void installSystemCheckoutApp(String packageName, int flags, String... activityNames) {
        final PackageInfo info = new PackageInfo();
        info.packageName = packageName;
        info.applicationInfo = new android.content.pm.ApplicationInfo();
        info.applicationInfo.packageName = packageName;
        info.applicationInfo.flags = flags;
        info.activities = new android.content.pm.ActivityInfo[activityNames.length];
        for (int index = 0; index < activityNames.length; index++) {
            final android.content.pm.ActivityInfo activity = new android.content.pm.ActivityInfo();
            activity.packageName = packageName;
            activity.name = activityNames[index];
            info.activities[index] = activity;
        }
        this.packages.installPackage(info);
    }

    @Test
    public void shoppingV6KeywordsVersusNoKeywords() {
        // Retailer-like: payment component plus cart/order vocab, both v6.
        installCheckoutSdkApp("com.example.retailer", "com.example.payments.PaymentActivity",
                "com.example.cart.CartActivity", "com.example.order.OrderActivity");
        // Temu-like minimal: Google Pay plus named SDK payment, no vocab.
        // No-keywords yes, keywords no without external payment evidence.
        installCheckoutSdkApp("com.example.minimal", "com.braintreepayments.api.PaymentActivity");
        // Payment only, no vocab: flood list yes, keywords no.
        installCheckoutSdkApp("com.example.payonly", "com.example.payments.PaymentActivity");
        // Vocab only, no payment: neither.
        installCheckoutSdkApp("com.example.cartonly", "com.example.cart.CartActivity");
        // Named payment SDK plus commerce vocab, no payment/checkout
        // component (1Weather-like): both v6, no-keywords is a superset.
        installCheckoutSdkApp("com.example.weatherapp",
                "com.klarna.android.KlarnaActivity",
                "com.example.product.ProductActivity");
        // Wallet component only plus vocab: both v6 as well.
        installCheckoutSdkApp("com.example.walletweather",
                "com.example.wallet.WalletActivity",
                "com.example.order.OrderActivity");
        // Game category retailer: excluded from both v6.
        installCategorisedCheckoutApp("com.example.game.store",
                android.content.pm.ApplicationInfo.CATEGORY_GAME,
                "com.example.payments.PaymentActivity");

        final Map<String, Set<SplitTunnelingCategory>> detected = SplitTunnelingCapabilities
            .read(this.packageManager, this.packageManager
                .getInstalledApplications(PackageManager.GET_META_DATA));

        assertTrue(detected.get("com.example.retailer")
                .containsAll(EnumSet.of(SplitTunnelingCategory.SHOPPING_V6,
                        SplitTunnelingCategory.SHOPPING_V6_NOKW)));
        assertTrue(detected.get("com.example.minimal")
                .contains(SplitTunnelingCategory.SHOPPING_V6_NOKW));
        assertFalse(detected.get("com.example.minimal")
                .contains(SplitTunnelingCategory.SHOPPING_V6));
        assertEquals(EnumSet.of(SplitTunnelingCategory.SHOPPING_V6_NOKW),
                detected.get("com.example.payonly"));
        assertNull(detected.get("com.example.cartonly"));
        assertFalse(detected.get("com.example.game.store")
                .contains(SplitTunnelingCategory.SHOPPING_V6));
        assertFalse(detected.get("com.example.game.store")
                .contains(SplitTunnelingCategory.SHOPPING_V6_NOKW));
        assertTrue(detected.get("com.example.weatherapp")
                .containsAll(EnumSet.of(SplitTunnelingCategory.SHOPPING_V6,
                        SplitTunnelingCategory.SHOPPING_V6_NOKW)));
        assertTrue(detected.get("com.example.walletweather")
                .containsAll(EnumSet.of(SplitTunnelingCategory.SHOPPING_V6,
                        SplitTunnelingCategory.SHOPPING_V6_NOKW)));
    }

    @Test
    public void shoppingV6CapturesRetailerWithUnrelatedHealthPermission() {
        // Amazon-like: shopping package, tapandpay and UPI payment
        // components, Chromium payment meta-data, no Google Pay, and
        // unrelated Health Connect read permissions. Health detection
        // must not exclude it from either v6 variant.
        installFullApp("com.example.mshop.android.shopping",
                "org.chromium.default_payment_method_name",
                new String[] {"android.permission.health.READ_STEPS",
                        "android.permission.NFC"},
                "com.example.payments.tapandpay.SdkActivity",
                "com.example.UPIIntentHandler",
                "com.example.storefront.StorefrontActivity");
        install(PLAIN_APP);

        final Map<String, Set<SplitTunnelingCategory>> detected = SplitTunnelingCapabilities
            .read(this.packageManager, this.packageManager
                .getInstalledApplications(PackageManager.GET_META_DATA));

        assertTrue(detected.get("com.example.mshop.android.shopping")
                .containsAll(EnumSet.of(SplitTunnelingCategory.SHOPPING_V6,
                        SplitTunnelingCategory.SHOPPING_V6_NOKW,
                        SplitTunnelingCategory.HEALTH)));
        assertNull(detected.get(PLAIN_APP));
    }

    @Test
    public void detectsAssistantBySignalNotAiKeyword() {
        installOpener("com.example.helper", "android.intent.action.ASSIST", null);
        install("com.example.copilotapp");
        install("com.example.aiapp");
        install(PLAIN_APP);

        final Map<String, Set<SplitTunnelingCategory>> detected = SplitTunnelingCapabilities
            .read(this.packageManager, this.packageManager
                .getInstalledApplications(PackageManager.GET_META_DATA));

        assertTrue(detected.get("com.example.helper")
                .contains(SplitTunnelingCategory.ASSISTANT));
        // No keywords for Assistant: copilot/assistant names alone do not count.
        assertNull(detected.get("com.example.copilotapp"));
        assertNull(detected.get("com.example.aiapp"));
        assertNull(detected.get(PLAIN_APP));
    }

    @Test
    public void detectsAHealthAppByItsHealthConnectPermission() {
        installWithPermissions("com.example.healthapp", "android.permission.health.READ_STEPS");
        installWithPermissions(PLAIN_APP, "android.permission.INTERNET");

        final Map<String, Set<SplitTunnelingCategory>> detected = SplitTunnelingCapabilities
            .read(this.packageManager, this.packageManager.getInstalledApplications(0));

        // READ_STEPS is both Health Connect and a fitness permission:
        // Health, Fitness, and combined all contain it.
        assertEquals(EnumSet.of(SplitTunnelingCategory.HEALTH_ONLY,
                        SplitTunnelingCategory.FITNESS, SplitTunnelingCategory.HEALTH),
                detected.get("com.example.healthapp"));
        assertNull(detected.get(PLAIN_APP));
    }

    @Test
    public void healthFitnessAndCombinedSplit() {
        // Health Connect only, non-fitness permission: Health + combined.
        installWithPermissions("com.example.healthonly",
                "android.permission.health.READ_HEART_RATE");
        // Fitness only, no Health Connect: Fitness + combined.
        installWithPermissions("com.example.fitnessonly",
                "android.permission.ACTIVITY_RECOGNITION");
        installWithPermissions("com.example.bodyfitness", "android.permission.BODY_SENSORS");
        install(PLAIN_APP);

        final Map<String, Set<SplitTunnelingCategory>> detected = SplitTunnelingCapabilities
            .read(this.packageManager, this.packageManager
                .getInstalledApplications(PackageManager.GET_META_DATA));

        assertEquals(EnumSet.of(SplitTunnelingCategory.HEALTH_ONLY,
                        SplitTunnelingCategory.HEALTH),
                detected.get("com.example.healthonly"));
        assertEquals(EnumSet.of(SplitTunnelingCategory.FITNESS,
                        SplitTunnelingCategory.HEALTH),
                detected.get("com.example.fitnessonly"));
        assertEquals(EnumSet.of(SplitTunnelingCategory.FITNESS,
                        SplitTunnelingCategory.HEALTH),
                detected.get("com.example.bodyfitness"));
        assertNull(detected.get(PLAIN_APP));
    }

    @Test
    public void detectsABankingAppByItsPlaidLinkSdk() {
        installPlaidApp("com.example.plaidactivity", true, false, "android.permission.USE_BIOMETRIC");
        installPlaidApp("com.example.plaidmetadata", false, true, "android.permission.USE_FINGERPRINT");
        installPlaidApp("com.example.plaidplain", true, false, "android.permission.CAMERA");
        install(PLAIN_APP);

        final Map<String, Set<SplitTunnelingCategory>> detected = SplitTunnelingCapabilities
            .read(this.packageManager, this.packageManager
                .getInstalledApplications(PackageManager.GET_META_DATA));

        assertEquals(EnumSet.of(SplitTunnelingCategory.BANKING), detected.get("com.example.plaidactivity"));
        assertEquals(EnumSet.of(SplitTunnelingCategory.BANKING), detected.get("com.example.plaidmetadata"));
        assertNull(detected.get("com.example.plaidplain"));
        assertNull(detected.get(PLAIN_APP));
    }

    @Test
    public void detectsBankingAppsByFinanceSdkPrefixes() {
        installFinanceSdkApp("com.example.mitekapp",
                "com.miteksystems.misnap.workflow.MiSnapWorkflowActivity");
        installFinanceSdkApp("com.example.zerohashapp", "xyz.connect.sdk.CoinbaseLoginActivity");
        install("com.zellepay.zelle");
        install(PLAIN_APP);

        final Map<String, Set<SplitTunnelingCategory>> detected = SplitTunnelingCapabilities
            .read(this.packageManager, this.packageManager
                .getInstalledApplications(PackageManager.GET_META_DATA));

        assertEquals(EnumSet.of(SplitTunnelingCategory.BANKING), detected.get("com.example.mitekapp"));
        assertEquals(EnumSet.of(SplitTunnelingCategory.BANKING),
                detected.get("com.example.zerohashapp"));
        assertEquals(EnumSet.of(SplitTunnelingCategory.BANKING), detected.get("com.zellepay.zelle"));
        assertNull(detected.get(PLAIN_APP));
    }

    @Test
    public void detectsAVideoAppByCastAndPictureInPicture() {
        installStreamingApp("com.example.streamingapp", true, true);
        installStreamingApp("com.example.castapp", true, false);
        installStreamingApp("com.example.pipapp", false, true);
        installStreamingApp(PLAIN_APP, false, false);

        final Map<String, Set<SplitTunnelingCategory>> detected = SplitTunnelingCapabilities
            .read(this.packageManager, this.packageManager
                .getInstalledApplications(PackageManager.GET_META_DATA));

        // Single Video category: Cast+PiP alone qualifies.
        assertEquals(EnumSet.of(SplitTunnelingCategory.VIDEO),
                detected.get("com.example.streamingapp"));
        assertNull(detected.get("com.example.castapp"));
        assertNull(detected.get("com.example.pipapp"));
        assertNull(detected.get(PLAIN_APP));
    }

    @Test
    public void manifestVideoIsInSingleVideoCategory() {
        installCategorisedCheckoutApp("com.example.manifestvideo",
                android.content.pm.ApplicationInfo.CATEGORY_VIDEO,
                "com.example.PlayerActivity");

        final Map<String, Set<SplitTunnelingCategory>> detected = SplitTunnelingCapabilities
            .read(this.packageManager, this.packageManager
                .getInstalledApplications(PackageManager.GET_META_DATA));

        // Manifest category is read through category contains(), not detected.
        final SplitTunnelingApp app = new SplitTunnelingApp("com.example.manifestvideo",
                "Manifest Video", android.content.pm.ApplicationInfo.CATEGORY_VIDEO,
                detected.containsKey("com.example.manifestvideo")
                        ? detected.get("com.example.manifestvideo")
                        : java.util.Collections.<SplitTunnelingCategory>emptySet(),
                java.util.Collections.emptySet());
        assertTrue(SplitTunnelingCategory.VIDEO.contains(app));
    }
}
