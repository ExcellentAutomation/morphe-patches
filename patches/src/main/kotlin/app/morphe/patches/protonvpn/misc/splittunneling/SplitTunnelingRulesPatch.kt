/*
 * Copyright © 2026 hxreborn
 * https://github.com/hxreborn/morphe-patches
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */
package app.morphe.patches.protonvpn.misc.splittunneling

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.patch.Patch
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.resource.ResourceType
import app.morphe.patcher.resource.resourceId
import app.morphe.patcher.util.getReference
import app.morphe.patches.protonvpn.misc.anchors.resourceFieldsPatch
import app.morphe.patches.protonvpn.misc.settings.patchesSettingsPatch
import app.morphe.patches.shared.compat.AppCompatibilities
import app.morphe.patches.shared.misc.extension.protonSplitTunnelingRulesExtensionPatch
import app.morphe.patches.shared.misc.proton.SettingsRowIcon
import app.morphe.patches.shared.misc.proton.SettingsRowSpec
import app.morphe.patches.shared.misc.proton.SettingsRowSummary
import app.morphe.patches.shared.misc.proton.VPN_SETTINGS_CLASS
import app.morphe.patches.shared.misc.proton.addSettingsRowMethod
import app.morphe.patches.shared.misc.proton.markPatchApplied
import app.morphe.patches.shared.misc.smali.forwardStub
import app.morphe.patches.shared.misc.smali.replaceStub
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.TypeReference
import java.util.logging.Logger

private const val SPLIT_TUNNELING_RULES = "Lapp/hxreborn/extension/protonvpn/splittunneling/SplitTunnelingRules;"
private const val SPLIT_TUNNELING_RULE_ROWS = "Lapp/hxreborn/extension/protonvpn/splittunneling/SplitTunnelingRuleRows;"
private const val SPLIT_TUNNELING_RECONNECT = "Lapp/hxreborn/extension/protonvpn/splittunneling/SplitTunnelingReconnect;"
private const val CAPTURE_RESULT_HANDLER = "$SPLIT_TUNNELING_RECONNECT->captureResultHandler(Ljava/lang/Object;)V"
private const val WITH_MATCHING_APPS =
    "${SPLIT_TUNNELING_RULES}->withMatchingApps(Ljava/util/List;)Ljava/util/List;"
private const val RULES_ROW_TITLE = "Rules"
private const val RULES_ROW_CLICK = "${SPLIT_TUNNELING_RULE_ROWS}->rulesRowOnClick(Ljava/lang/Class;)Ljava/lang/Object;"
private const val RULES_ROW_SUMMARY = "${SPLIT_TUNNELING_RULE_ROWS}->rulesRowSummary()Ljava/lang/String;"
private const val APPS_SUMMARY = "${SPLIT_TUNNELING_RULE_ROWS}->appsSummary(Ljava/lang/String;)Ljava/lang/String;"
private const val RULES_ROW_METHOD = "splitTunnelingRulesRow"

// TEMPORARY trial: rule-controlled apps greyed and tagged in Proton's apps list.
private const val RULE_DISPLAY = "Lapp/hxreborn/extension/protonvpn/splittunneling/SplitTunnelingRuleDisplay;"
private const val APPS_VIEW_MODEL_CLASS =
    "Lcom/protonvpn/android/ui/settings/SettingsSplitTunnelAppsViewModel;"
private const val LABELED_ITEM_ROW_CLASS = "Lcom/protonvpn/android/ui/settings/LabeledItemRowKt;"
private const val DISPLAY_SELECTED = "$RULE_DISPLAY->displaySelected(Ljava/util/Set;)Ljava/util/Set;"
private const val SAVE_SELECTED = "$RULE_DISPLAY->saveSelected(Ljava/util/List;)Ljava/util/List;"
private const val GUARD_REMOVE_ITEM = "$RULE_DISPLAY->guardRemoveItem(Ljava/lang/Object;)Ljava/lang/Object;"
private const val TAGGED_ITEM = "$RULE_DISPLAY->taggedItem(Ljava/lang/Object;)Ljava/lang/Object;"
private const val ROW_MODIFIER =
    "$RULE_DISPLAY->rowModifier(Ljava/lang/Object;Landroidx/compose/ui/Modifier;)Landroidx/compose/ui/Modifier;"
private const val ROW_MODIFIER_PARAMETER = 4
private const val ICON_PARAMETER = 1
private const val TITLE_PARAMETER = 2
private const val SUMMARY_PARAMETER = 3
private const val ON_CLICK_PARAMETER = 8
private const val COMPOSER_PARAMETER = 9

private val logger = Logger.getLogger("app.morphe.patches.protonvpn.misc.splittunneling")

private fun addRulesRowAndSummary() {
    val match = IncludedAppsRowFingerprint.match()
    val (summaryCall, includedAppsIcon, rowCall) = match.instructionMatches
    val rowMethod = match.classDef.addSettingsRowMethod(
        match.method,
        rowCall.index,
        TITLE_PARAMETER,
        ON_CLICK_PARAMETER,
        SettingsRowIcon(ICON_PARAMETER, resourceId(ResourceType.DRAWABLE, "ic_proton_sliders")),
        COMPOSER_PARAMETER,
        SettingsRowSpec(
            title = RULES_ROW_TITLE,
            onClickCall = RULES_ROW_CLICK,
            methodName = RULES_ROW_METHOD,
            summary = SettingsRowSummary(SUMMARY_PARAMETER, RULES_ROW_SUMMARY),
            defaultModifier = true,
        ),
    )

    val row = match.method.getInstruction<RegisterRangeInstruction>(rowCall.index)
    val composer = row.startRegister + COMPOSER_PARAMETER
    match.method.addInstructions(rowCall.index + 1, "invoke-static { v$composer }, $rowMethod")

    val summary = match.method.getInstruction<OneRegisterInstruction>(summaryCall.index + 1).registerA
    match.method.addInstructions(
        summaryCall.index + 2,
        """
            invoke-static { v$summary }, $APPS_SUMMARY
            move-result-object v$summary
        """,
    )
}

private fun captureSplitTunnelingResultHandler() {
    val match = SplitTunnelingResultHandlerFingerprint.match()
    val ipsRead = match.instructionMatches.first().index
    val cast = match.method.getInstruction(ipsRead - 1)
    if (cast.opcode != Opcode.CHECK_CAST) {
        throw PatchException("No result handler cast before the read at $ipsRead in ${match.method}")
    }

    val handlerType = cast.getReference<TypeReference>()!!.type
    val handler = (cast as OneRegisterInstruction).registerA
    val handlerMethod = mutableClassDefBy(handlerType).methods.single().name
    mutableClassDefBy(SPLIT_TUNNELING_RECONNECT).replaceStub(
        "invokeResultHandler",
        2,
        """
            check-cast p0, $handlerType
            invoke-interface { p0, p1 }, $handlerType->$handlerMethod(Ljava/lang/Object;)Ljava/lang/Object;
            return-void
        """,
    )
    match.method.addInstructions(
        ipsRead,
        "invoke-static { v$handler }, $CAPTURE_RESULT_HANDLER",
    )
}


/**
 * TEMPORARY trial, revert with SplitTunnelingRuleDisplay: rule-controlled apps
 * appear in Proton's Selected list greyed and tagged, and cannot be removed
 * there. Each hook is fail-soft so the rest of the patch still applies.
 */
private fun addRuleDisplayTrial() {
    try {
        val viewModel = mutableClassDefBy(APPS_VIEW_MODEL_CLASS)

        val removeApp = viewModel.methods.single { it.name == "removeApp" }
        removeApp.addInstructions(
            0,
            """
                invoke-static { p1 }, $GUARD_REMOVE_ITEM
                move-result-object p1
            """,
        )

        val valueInSettings = viewModel.methods.single { it.name == "valueInSettings" }
        val toHashSet = valueInSettings.implementation!!.instructions.withIndex()
            .single { (_, instruction) -> instruction.getReference<MethodReference>()?.name == "toHashSet" }.index
        if (valueInSettings.getInstruction(toHashSet + 1).opcode != Opcode.MOVE_RESULT_OBJECT) {
            throw PatchException("No result move after toHashSet in valueInSettings")
        }
        val stored = valueInSettings.getInstruction<OneRegisterInstruction>(toHashSet + 1).registerA
        valueInSettings.addInstructions(
            toHashSet + 2,
            """
                invoke-static { v$stored }, $DISPLAY_SELECTED
                move-result-object v$stored
            """,
        )

        val saveChanges = viewModel.methods.single { it.name == "saveChanges" }
        val toList = saveChanges.implementation!!.instructions.withIndex()
            .single { (_, instruction) -> instruction.getReference<MethodReference>()?.name == "toList" }.index
        if (saveChanges.getInstruction(toList + 1).opcode != Opcode.MOVE_RESULT_OBJECT) {
            throw PatchException("No result move after toList in saveChanges")
        }
        val current = saveChanges.getInstruction<OneRegisterInstruction>(toList + 1).registerA
        saveChanges.addInstructions(
            toList + 2,
            """
                invoke-static { v$current }, $SAVE_SELECTED
                move-result-object v$current
            """,
        )
    } catch (ex: Exception) {
        logger.warning("Skipped the rule display trial in the apps view model: ${ex.message}")
    }

    try {
        val row = mutableClassDefBy(LABELED_ITEM_ROW_CLASS).methods.single { it.name == "LabeledItemRow" }
        if (row.parameterTypes.getOrNull(ROW_MODIFIER_PARAMETER) != "Landroidx/compose/ui/Modifier;") {
            throw PatchException("LabeledItemRow modifier is not parameter $ROW_MODIFIER_PARAMETER")
        }
        row.addInstructions(
            0,
            """
                invoke-static { p0 }, $TAGGED_ITEM
                move-result-object p0
                invoke-static { p0, p$ROW_MODIFIER_PARAMETER }, $ROW_MODIFIER
                move-result-object p$ROW_MODIFIER_PARAMETER
            """,
        )
    } catch (ex: Exception) {
        logger.warning("Skipped the rule display trial in the labeled item row: ${ex.message}")
    }
}

@Suppress("unused")
val splitTunnelingRulesPatch: Patch = patch(
    name = "Split tunneling rules",
    description = "Adds category and keyword rules that include or exclude matching apps in split tunneling, " +
        "new installs included. Reconnect to apply a change.",
) {
    compatibleWith(AppCompatibilities.PROTON_VPN, AppCompatibilities.PROTON_VPN_FDROID)
    dependsOn(
        patchesSettingsPatch,
        unlockSplitTunnelingPatch,
        resourceFieldsPatch,
        protonSplitTunnelingRulesExtensionPatch,
    )

    execute {
        markPatchApplied(VPN_SETTINGS_CLASS, "splitTunnelingRules", splitTunnelingRulesPatch)
        forwardStub(VPN_SETTINGS_CLASS, "addSplitTunnelingRuleRows", SPLIT_TUNNELING_RULE_ROWS)

        try {
            addRulesRowAndSummary()
        } catch (ex: PatchException) {
            logger.warning("Skipped the rules row on the split tunneling screen: ${ex.message}")
        }

        captureSplitTunnelingResultHandler()

        addRuleDisplayTrial()

        val appsSplitTunneling = appsSplitTunnelingFingerprint().match()
        val appListGetters = appsSplitTunneling.instructionMatches.map { it.methodReference.name }.toSet()
        appsSplitTunneling.method.apply {
            val reads = implementation!!.instructions.withIndex().filter { (_, instruction) ->
                instruction.getReference<MethodReference>()?.name in appListGetters
            }.map { it.index }

            reads.asReversed().forEach { read ->
                if (getInstruction(read + 1).opcode != Opcode.MOVE_RESULT_OBJECT) {
                    throw PatchException("No result move after the read at $read in $this")
                }
                val list = getInstruction<OneRegisterInstruction>(read + 1).registerA
                addInstructions(
                    read + 2,
                    """
                        invoke-static { v$list }, $WITH_MATCHING_APPS
                        move-result-object v$list
                    """,
                )
            }
        }
    }
}
