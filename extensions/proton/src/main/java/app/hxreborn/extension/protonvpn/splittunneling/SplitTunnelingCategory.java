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

import android.content.pm.ApplicationInfo;

enum SplitTunnelingCategory {

    GAME("game", "Games", ApplicationInfo.CATEGORY_GAME),
    AUDIO("audio", "Music and audio", ApplicationInfo.CATEGORY_AUDIO),
    // Single Video category as before the split trial: manifest video
    // category OR Cast plus picture-in-picture. Original "video" id kept
    // so saved selections carry over; trial "video_only"/"streaming"
    // selections are dropped as unknown ids.
    VIDEO("video", "Video", ApplicationInfo.CATEGORY_VIDEO),
    IMAGE("image", "Photos and images", ApplicationInfo.CATEGORY_IMAGE),
    SOCIAL("social", "Social", ApplicationInfo.CATEGORY_SOCIAL),
    MESSAGING("messaging", "SMS and messaging", ApplicationInfo.CATEGORY_UNDEFINED),
    NEWS("news", "News", ApplicationInfo.CATEGORY_NEWS),
    MAPS("maps", "Maps and navigation", ApplicationInfo.CATEGORY_MAPS),
    PRODUCTIVITY("productivity", "Productivity", ApplicationInfo.CATEGORY_PRODUCTIVITY),
    EMAIL("email", "Email", ApplicationInfo.CATEGORY_UNDEFINED),
    UNCATEGORIZED("uncategorized", "No category", ApplicationInfo.CATEGORY_UNDEFINED),
    BROWSER("browser", "Browsers", ApplicationInfo.CATEGORY_UNDEFINED),
    PAYMENTS("payments", "NFC payments", ApplicationInfo.CATEGORY_UNDEFINED),
    BANKING("banking", "Banking and finance", ApplicationInfo.CATEGORY_UNDEFINED),
    SHOPPING("shopping", "Shopping", ApplicationInfo.CATEGORY_UNDEFINED),
    SHOPPING_STRICT("shopping_strict", "Shopping strict", ApplicationInfo.CATEGORY_UNDEFINED),
    // Comparison variants, fork trial: same detection, tighter layers,
    // so the lists can be compared in-app before choosing one rule.
    SHOPPING_V1("shopping_v1", "Shopping v1 current", ApplicationInfo.CATEGORY_UNDEFINED),
    SHOPPING_V2("shopping_v2", "Shopping v2 no billing", ApplicationInfo.CATEGORY_UNDEFINED),
    SHOPPING_V3("shopping_v3", "Shopping v3 exclude other cats", ApplicationInfo.CATEGORY_UNDEFINED),
    SHOPPING_V4("shopping_v4", "Shopping v4 tight keywords", ApplicationInfo.CATEGORY_UNDEFINED),
    SHOPPING_V5("shopping_v5", "Shopping v5 combined", ApplicationInfo.CATEGORY_UNDEFINED),
    SHOPPING_V6("shopping_v6", "Shopping v6 keywords", ApplicationInfo.CATEGORY_UNDEFINED),
    SHOPPING_V6_NOKW("shopping_v6_nokw", "Shopping v6 no keywords", ApplicationInfo.CATEGORY_UNDEFINED),
    ASSISTANT("assistant", "Assistant", ApplicationInfo.CATEGORY_UNDEFINED),
    CALLS("calls", "Calls", ApplicationInfo.CATEGORY_UNDEFINED),
    // Combined keeps the original "health" id so saved selections carry over.
    HEALTH("health", "Health and fitness", ApplicationInfo.CATEGORY_UNDEFINED),
    HEALTH_ONLY("health_only", "Health", ApplicationInfo.CATEGORY_UNDEFINED),
    FITNESS("fitness", "Fitness", ApplicationInfo.CATEGORY_UNDEFINED),
    SYSTEM("system", "System", ApplicationInfo.CATEGORY_UNDEFINED);

    final String id;

    final String label;

    private final int applicationCategory;

    SplitTunnelingCategory(String id, String label, int applicationCategory) {
        this.id = id;
        this.label = label;
        this.applicationCategory = applicationCategory;
    }

    boolean contains(SplitTunnelingApp app) {
        if (this == UNCATEGORIZED) {
            return !inAnotherCategory(app);
        }
        return app.detected.contains(this) || (this.applicationCategory != ApplicationInfo.CATEGORY_UNDEFINED
                && app.category == this.applicationCategory);
    }

    private boolean inAnotherCategory(SplitTunnelingApp app) {
        for (SplitTunnelingCategory category : values()) {
            if (category != this && category.contains(app)) {
                return true;
            }
        }
        return false;
    }

}
