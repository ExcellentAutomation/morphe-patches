/*
 * Copyright (C) 2026 Hoo-dles
 * Copyright © 2026 hxreborn
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * Ported from hoo-dles/morphe-patches:
 * https://github.com/hoo-dles/morphe-patches/commit/3ad54cf13090739041b9f74c64c95e9994a0d980
 * Commit 3ad54cf13090739041b9f74c64c95e9994a0d980 (2026-07-27),
 * patches/src/main/kotlin/hoodles/morphe/patches/protonvpn/splittunneling/Fingerprints.kt
 */
package app.morphe.patches.protonvpn.misc.splittunneling

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.InstructionLocation.MatchAfterWithin
import app.morphe.patcher.StringComparisonType
import app.morphe.patcher.fieldAccess
import app.morphe.patcher.anyInstruction
import app.morphe.patcher.methodCall
import app.morphe.patcher.string
import app.morphe.patcher.resource.ResourceType
import app.morphe.patches.protonvpn.misc.anchors.ToStringFingerprint
import app.morphe.patches.protonvpn.misc.anchors.propertyRead
import app.morphe.patches.protonvpn.misc.anchors.resourceField
import app.morphe.patches.protonvpn.misc.restrictions.restrictionGuardFingerprint
import com.android.tools.smali.dexlib2.Opcode

internal object SplitTunnelingViewStateFingerprint : Fingerprint(
    name = "<init>",
    filters = listOf(resourceField(ResourceType.STRING, "settings_split_tunneling_title")),
)

internal fun splitTunnelingRestrictionFingerprint() = restrictionGuardFingerprint("getSplitTunneling")

internal object SplitTunnelingSettingsToStringFingerprint : ToStringFingerprint("SplitTunnelingSettings(isEnabled=")

internal fun appsSplitTunnelingFingerprint() = Fingerprint(
    returnType = "V",
    parameters = listOf(
        "L",
        "L",
        "Ljava/lang/String;",
        SplitTunnelingSettingsToStringFingerprint.originalClassDef.type,
        "Z",
    ),
    filters = listOf(
        // Field reads, not getter calls: Proton 5.22.3.0 release builds
        // inline the included/excluded getters and remove the methods, so
        // requiring a getter failed the whole rules patch. The fields are
        // identified structurally from the toString labels, not by name.
        propertyRead(SplitTunnelingSettingsToStringFingerprint, "includedApps"),
        propertyRead(SplitTunnelingSettingsToStringFingerprint, "excludedApps"),
    ),
)

private const val SPLIT_TUNNEL_IPS_ACTIVITY = "Lcom/protonvpn/android/ui/settings/SettingsSplitTunnelIpsActivity;"
private const val SPLIT_TUNNEL_APPS_ACTIVITY = "Lcom/protonvpn/android/ui/settings/SettingsSplitTunnelAppsActivity;"
private const val IPS_TO_APPS_ACTIVITY_DISTANCE = 30

internal object SplitTunnelingResultHandlerFingerprint : Fingerprint(
    returnType = "V",
    filters = listOf(
        fieldAccess(definingClass = SPLIT_TUNNEL_IPS_ACTIVITY, opcode = Opcode.SGET_OBJECT),
        fieldAccess(
            definingClass = SPLIT_TUNNEL_APPS_ACTIVITY,
            opcode = Opcode.SGET_OBJECT,
            location = MatchAfterWithin(IPS_TO_APPS_ACTIVITY_DISTANCE),
        ),
    ),
)

private const val SUMMARY_TO_ICON_DISTANCE = 30
private const val SETTINGS_ITEM_CALL_DISTANCE = 8

internal object IncludedAppsRowFingerprint : Fingerprint(
    returnType = "Ljava/lang/Object;",
    filters = listOf(
        methodCall(
            opcode = Opcode.INVOKE_STATIC,
            returnType = "Ljava/lang/String;",
            parameters = listOf("Ljava/util/List;", "L"),
        ),
        resourceField(
            ResourceType.DRAWABLE,
            "ic_proton_mobile",
            location = MatchAfterWithin(SUMMARY_TO_ICON_DISTANCE),
        ),
        methodCall(
            opcode = Opcode.INVOKE_STATIC_RANGE,
            returnType = "V",
            parameters = listOf("L", "I", "Ljava/lang/String;", "L", "L", "Z", "Z", "Z", "L", "L", "I", "I"),
            location = MatchAfterWithin(SETTINGS_ITEM_CALL_DISTANCE),
        ),
    ),
)

// TEMPORARY trial anchors. Release builds obfuscate the apps view model and
// row composable names, so identify them by what they read and render.

/**
 * The view model's stored-apps read: included or excluded list converted to a
 * set. Suspend, so it returns Object and takes the continuation. The TV view
 * model reads excluded first and never converts to a set.
 */
internal fun splitTunnelAppsStoredFingerprint() = Fingerprint(
    returnType = "Ljava/lang/Object;",
    parameters = listOf("L"),
    filters = listOf(
        // R8 inlines the trivial included/excluded getters to field reads in
        // release builds, so accept either form. The set conversion may also
        // be inlined to a HashSet constructor or a plain toSet call.
        propertyRead(SplitTunnelingSettingsToStringFingerprint, "includedApps"),
        propertyRead(SplitTunnelingSettingsToStringFingerprint, "excludedApps"),
        anyInstruction(
            methodCall(
                returnType = "Ljava/util/HashSet;",
                parameters = listOf("Ljava/util/Iterable;"),
            ),
            methodCall(
                returnType = "Ljava/util/Set;",
                parameters = listOf("Ljava/util/Iterable;"),
            ),
            methodCall(
                definingClass = "Ljava/util/HashSet;",
                name = "<init>",
                returnType = "V",
                parameters = listOf("Ljava/util/Collection;"),
            ),
        ),
    ),
)

/** Row wrapper rendering the remove action, or its inlined call site. */
internal object LabeledItemRemoveRowFingerprint : Fingerprint(
    filters = listOf(
        resourceField(ResourceType.STRING, "remove"),
        resourceField(ResourceType.DRAWABLE, "ic_proton_minus_circle_filled"),
    ),
)

/** Row wrapper rendering the add action, or its inlined call site. */
internal object LabeledItemAddRowFingerprint : Fingerprint(
    filters = listOf(
        resourceField(ResourceType.STRING, "add"),
        resourceField(ResourceType.DRAWABLE, "ic_proton_plus_circle"),
    ),
)

/**
 * The row composable itself, by the log line only it contains. The action
 * wrappers may inline into the lazy list or lose their resource constants,
 * but this string stays in the row body however it is reached.
 */
internal object LabeledItemRowFingerprint : Fingerprint(
    returnType = "V",
    strings = listOf(string("Icon drawable type:", StringComparisonType.STARTS_WITH)),
)

/**
 * The labeled item data class constructor, by shape: id, label, icon
 * resource, icon drawable. Tagging here is data-level, so the tag and faded
 * icon show even if the row composable is inlined or its log string is
 * stripped. Other classes with the same constructor shape are harmless:
 * the extension only tags ids that are rule-controlled packages.
 */
internal object LabeledItemConstructorFingerprint : Fingerprint(
    name = "<init>",
    returnType = "V",
    parameters = listOf(
        "Ljava/lang/String;",
        "Ljava/lang/String;",
        "I",
        "Landroid/graphics/drawable/Drawable;",
    ),
)

/** Call sites constructing a labeled item, primary constructor. */
internal object LabeledItemConstructionFingerprint : Fingerprint(
    filters = listOf(
        methodCall(
            opcode = Opcode.INVOKE_DIRECT,
            name = "<init>",
            returnType = "V",
            parameters = listOf(
                "Ljava/lang/String;",
                "Ljava/lang/String;",
                "I",
                "Landroid/graphics/drawable/Drawable;",
            ),
        ),
    ),
)

/** Call sites constructing a labeled item, synthetic defaults constructor. */
internal object LabeledItemDefaultConstructionFingerprint : Fingerprint(
    filters = listOf(
        methodCall(
            opcode = Opcode.INVOKE_DIRECT,
            name = "<init>",
            returnType = "V",
            parameters = listOf(
                "Ljava/lang/String;",
                "Ljava/lang/String;",
                "I",
                "Landroid/graphics/drawable/Drawable;",
                "I",
                "L",
            ),
        ),
    ),
)

/** The labeled item class itself, by its data-class toString. */
internal object LabeledItemToStringFingerprint : ToStringFingerprint("LabeledItem(id=")

/** View-state content carrying selected and available app lists. */
internal object SplitTunnelViewStateContentToStringFingerprint :
    ToStringFingerprint("Content(selectedApps=")

/** System-apps content carrying one app list. */
internal object SplitTunnelSystemAppsContentToStringFingerprint :
    ToStringFingerprint("Content(apps=")

/** Construction sites of an exact class, for when its constructor inlines. */
internal fun constructionSitesFingerprint(type: String) = Fingerprint(
    filters = listOf(
        methodCall(
            opcode = Opcode.INVOKE_DIRECT,
            definingClass = type,
            name = "<init>",
            returnType = "V",
        ),
    ),
)
