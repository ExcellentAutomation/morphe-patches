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
import static org.junit.Assert.assertNull;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

import android.content.pm.ApplicationInfo;

import org.junit.Test;

public final class SplitTunnelingRuleDisplayTest {

    private static Set<String> set(String... values) {
        return new HashSet<>(Arrays.asList(values));
    }

    @Test
    public void displayAddsRuleAppsToStoredApps() {
        assertEquals(set("manual", "rule", "both"),
                SplitTunnelingRuleDisplay.displaySelected(set("manual", "both"), set("rule", "both")));
    }

    @Test
    public void saveDropsRuleOnlyAppsAndKeepsManualApps() {
        assertEquals(Arrays.asList("manual", "both", "added"),
                SplitTunnelingRuleDisplay.saveSelected(Arrays.asList("manual", "rule", "both", "added"),
                        set("manual", "both"), set("rule", "both")));
    }

    @Test
    public void saveKeepsRemovedManualAppsRemoved() {
        assertEquals(Collections.singletonList("added"),
                SplitTunnelingRuleDisplay.saveSelected(Arrays.asList("rule", "added"),
                        set("manual"), set("rule")));
    }

    @Test
    public void tagPrefersCategoryOverKeyword() {
        final SplitTunnelingApp app = new SplitTunnelingApp("com.example.bank", "Bank",
                ApplicationInfo.CATEGORY_UNDEFINED, EnumSet.of(SplitTunnelingCategory.BANKING),
                Collections.singleton("mitek"));
        assertEquals("Banking and finance", SplitTunnelingRuleDisplay.tagFor(app,
                EnumSet.of(SplitTunnelingCategory.BANKING), Collections.singletonList("mitek")));
    }

    @Test
    public void tagFallsBackToKeywordWord() {
        final SplitTunnelingApp app = new SplitTunnelingApp("com.etrade.mobilepro.activity", "E*TRADE",
                ApplicationInfo.CATEGORY_UNDEFINED, EnumSet.noneOf(SplitTunnelingCategory.class),
                Collections.singleton("mitek"));
        assertEquals("mitek", SplitTunnelingRuleDisplay.tagFor(app,
                EnumSet.noneOf(SplitTunnelingCategory.class), Collections.singletonList("mitek")));
        assertNull(SplitTunnelingRuleDisplay.tagFor(app,
                EnumSet.noneOf(SplitTunnelingCategory.class), Collections.singletonList("bank")));
    }

}
