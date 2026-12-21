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
import app.morphe.patches.protonvpn.misc.anchors.findPropertyField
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
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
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
private const val COMPOSE_MODIFIER = "Landroidx/compose/ui/Modifier;"
private const val DISPLAY_SELECTED = "$RULE_DISPLAY->displaySelected(Ljava/util/Set;)Ljava/util/Set;"
private const val SAVE_SELECTED = "$RULE_DISPLAY->saveSelected(Ljava/util/List;)Ljava/util/List;"
private const val GUARD_ROW_ACTION =
    "$RULE_DISPLAY->guardRowAction(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"
private const val TAGGED_ITEM = "$RULE_DISPLAY->taggedItem(Ljava/lang/Object;)Ljava/lang/Object;"
private const val TAGGED_LABEL =
    "$RULE_DISPLAY->taggedLabel(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;"
private const val GREY_ICON =
    "$RULE_DISPLAY->greyIcon(Ljava/lang/String;Ljava/lang/Object;)Ljava/lang/Object;"
private const val TAG_ITEM_IN_PLACE = "$RULE_DISPLAY->tagItemInPlace(Ljava/lang/Object;)V"
private const val TAG_ITEMS_IN_LIST = "$RULE_DISPLAY->tagItemsInList(Ljava/lang/Object;)I"
private const val SHOULD_BLOCK_ITEM_ACTION =
    "$RULE_DISPLAY->shouldBlockItemAction(Ljava/lang/Object;)Z"
private const val ROW_MODIFIER =
    "$RULE_DISPLAY->rowModifier(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"
private const val ROW_MODIFIER_PARAMETER = 4
private const val APPS_ACTIVITY_CLASS = "Lcom/protonvpn/android/ui/settings/SettingsSplitTunnelAppsActivity;"
private const val ACTIVITY_OPENED = "$RULE_DISPLAY->activityOpened(Ljava/lang/Object;)V"
private const val DISPLAY_INCLUDED_APPS = "$RULE_DISPLAY->displayIncludedApps(Ljava/util/List;)Ljava/util/List;"
private const val DISPLAY_EXCLUDED_APPS = "$RULE_DISPLAY->displayExcludedApps(Ljava/util/List;)Ljava/util/List;"
private const val SAVE_INCLUDED_APPS = "$RULE_DISPLAY->saveIncludedApps(Ljava/util/List;)Ljava/util/List;"
private const val SAVE_EXCLUDED_APPS = "$RULE_DISPLAY->saveExcludedApps(Ljava/util/List;)Ljava/util/List;"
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
 * there. Anchored by fingerprints, not class or method names, because release
 * builds obfuscate those. Each hook is fail-soft.
 */
private fun addRuleDisplayTrial() {
    val viewModelTypes = mutableListOf<String>()
    // Anchor that cannot miss: the apps activity class name is retained in
    // the manifest and onCreate is a framework override. Toast A proves the
    // patched bundle is running and the list was opened.
    try {
        val activity = mutableClassDefBy(APPS_ACTIVITY_CLASS)
        val onCreate = activity.methods.single { method ->
            method.name == "onCreate" &&
                method.parameterTypes.map(CharSequence::toString) == listOf("Landroid/os/Bundle;")
        }
        onCreate.addInstructions(0, "invoke-static { p0 }, $ACTIVITY_OPENED")
        logger.info("Rule display trial activity hook in $APPS_ACTIVITY_CLASS")
    } catch (ex: Exception) {
        logger.warning("Skipped the rule display trial activity hook: ${ex.message}")
    }

    // Anchor that cannot miss: SplitTunnelingSettings is already identified
    // by its toString for the VPN config union. Union rule matches into its
    // included/excluded getters, so every reader (apps list stored read,
    // summary, unsaved check, VPN config) sees rule apps as selected. The
    // stored fields stay manual-only because copy and serialization read
    // fields, not getters. Toast B reports the union counts.
    try {
        val settingsType = SplitTunnelingSettingsToStringFingerprint.originalClassDef.type
        val settings = mutableClassDefBy(settingsType)
        listOf(
            "includedApps" to DISPLAY_INCLUDED_APPS,
            "excludedApps" to DISPLAY_EXCLUDED_APPS,
        ).forEach { (property, display) ->
            val field = findPropertyField(SplitTunnelingSettingsToStringFingerprint, property)
            val getters = settings.methods.filter { method ->
                method.parameterTypes.isEmpty() && method.returnType == "Ljava/util/List;" &&
                    method.implementation?.instructions?.any { instruction ->
                        instruction.getReference<com.android.tools.smali.dexlib2.iface.reference.FieldReference>() == field
                    } == true
            }
            // No getter method is expected when R8 inlined every call site
            // to a field read. The stored-apps hook unions the display set
            // in that case, so log and continue to the copy save guard.
            if (getters.isEmpty()) {
                logger.warning("No $property getter in $settingsType, readers use field reads")
            }
            getters.forEach { getter ->
                val instructions = getter.implementation!!.instructions.toList()
                val last = instructions.lastIndex
                if (getter.getInstruction(last).opcode != Opcode.RETURN_OBJECT) {
                    throw PatchException("No return-object at end of $property getter")
                }
                val result = getter.getInstruction<OneRegisterInstruction>(last).registerA
                getter.addInstructions(
                    last,
                    """
                        invoke-static { v$result }, $display
                        move-result-object v$result
                    """,
                )
                logger.info("Rule display trial $property getter hook in $settingsType ${getter.name}")
            }
        }

        // Save guard: the data-class copy is how updateSplitTunnelApps and
        // every other settings update persist. Strip rule-only apps from
        // the excluded (p4) and included (p6) lists before they are stored,
        // keeping apps that were manually selected.
        val copies = settings.methods.filter { method ->
            method.returnType == settingsType && method.parameterTypes.size == 6 &&
                method.parameterTypes[0].toString() == "Z" &&
                method.parameterTypes.drop(2).all { it.toString() == "Ljava/util/List;" }
        }
        if (copies.isEmpty()) throw PatchException("No copy method in $settingsType")
        copies.forEach { copy ->
            copy.addInstructions(
                0,
                """
                    invoke-static { p4 }, $SAVE_EXCLUDED_APPS
                    move-result-object p4
                    invoke-static { p6 }, $SAVE_INCLUDED_APPS
                    move-result-object p6
                """,
            )
            logger.info("Rule display trial copy save guard in $settingsType ${copy.name}")
        }
    } catch (ex: Exception) {
        logger.warning("Skipped the rule display trial settings hooks: ${ex.message}")
    }

    try {
        // Hook every candidate read, not just a unique match: displaySelected
        // is idempotent, and a second candidate (for example the TV read)
        // must not make the fingerprint ambiguous and skip the phone list.
        val storedMatches = splitTunnelAppsStoredFingerprint().matchAll()
        if (storedMatches.isEmpty()) throw PatchException("No stored-apps read matched")
        storedMatches.forEach { stored ->
            viewModelTypes += stored.classDef.type
            val conversion = stored.instructionMatches.last().index
            val next = stored.method.getInstruction(conversion + 1)
            if (next.opcode == Opcode.MOVE_RESULT_OBJECT) {
                val set = stored.method.getInstruction<OneRegisterInstruction>(conversion + 1).registerA
                stored.method.addInstructions(
                    conversion + 2,
                    """
                        invoke-static { v$set }, $DISPLAY_SELECTED
                        move-result-object v$set
                    """,
                )
            } else {
                // Inlined HashSet constructor: the set is the constructor
                // receiver register, already holding the stored apps.
                val receiver = stored.method.getInstruction<RegisterRangeInstruction>(conversion).startRegister
                stored.method.addInstructions(
                    conversion + 1,
                    """
                        invoke-static { v$receiver }, $DISPLAY_SELECTED
                        move-result-object v$receiver
                    """,
                )
            }
            logger.info("Rule display trial stored-apps hook in ${stored.classDef.type} ${stored.method.name}")
        }
    } catch (ex: Exception) {
        logger.warning("Skipped the rule display trial stored-apps hook: ${ex.message}")
    }

    // Save runs in a coroutine lambda created by the view model's save method,
    // the one logging the change with the "settings" source string. Strip
    // rule-only apps from the list that lambda hands to the settings manager.
    var saveHooked = false
    viewModelTypes.distinct().forEach { viewModelType ->
        try {
            val viewModel = mutableClassDefBy(viewModelType)
            val save = viewModel.methods.single { method ->
                method.returnType == "V" && method.parameterTypes.isEmpty() &&
                    method.implementation?.instructions?.any { instruction ->
                        instruction.getReference<com.android.tools.smali.dexlib2.iface.reference.StringReference>()
                            ?.string == "settings"
                    } == true
            }
            val lambdaTypes = save.implementation!!.instructions.mapNotNull { instruction ->
                if (instruction.opcode == Opcode.NEW_INSTANCE) {
                    instruction.getReference<TypeReference>()?.type
                } else {
                    null
                }
            }.distinct()
            var hooked = false
            lambdaTypes.forEach { lambdaType ->
                val lambdaClass = try {
                    mutableClassDefBy(lambdaType)
                } catch (ex: Exception) {
                    logger.warning("Skipped save lambda candidate $lambdaType: ${ex.message}")
                    return@forEach
                }
                lambdaClass.methods.forEach { method ->
                    val conversions = method.implementation?.instructions?.withIndex()?.filter { (_, instruction) ->
                        instruction.getReference<MethodReference>()?.let { reference ->
                            reference.returnType == "Ljava/util/List;" &&
                                reference.parameterTypes.map(CharSequence::toString) == listOf("Ljava/util/Set;")
                        } == true
                    }?.map { it.index }.orEmpty()
                    conversions.asReversed().forEach { conversion ->
                        if (method.getInstruction(conversion + 1).opcode == Opcode.MOVE_RESULT_OBJECT) {
                            val list = method.getInstruction<OneRegisterInstruction>(conversion + 1).registerA
                            method.addInstructions(
                                conversion + 2,
                                """
                                    invoke-static { v$list }, $SAVE_SELECTED
                                    move-result-object v$list
                                """,
                            )
                            hooked = true
                        }
                    }
                }
            }
            if (!hooked) throw PatchException("No set-to-list conversion in the save lambda of $viewModelType")
            saveHooked = true
        } catch (ex: Exception) {
            logger.warning("Skipped the rule display trial save hook for $viewModelType: ${ex.message}")
        }
    }
    if (!saveHooked) logger.warning("Skipped the rule display trial save hook: no candidate class hooked")

    // Row hook, anchored on the row composable itself by its unique log
    // string. The wrapper/resource anchor is kept as a fallback: wrappers
    // may inline into the lazy list, and their resource constants may not
    // survive, which is how the row hook missed while the union worked.
    try {
        var rowHooked = false
        LabeledItemRowFingerprint.matchAll().forEach { match ->
            val parameters = match.method.parameterTypes.map(CharSequence::toString)
            val modifierParameter = parameters.indexOf(COMPOSE_MODIFIER)
            if (parameters.size < 3 || modifierParameter < 2) {
                logger.warning(
                    "Skipped row candidate ${match.classDef.type} ${match.method.name} $parameters",
                )
                return@forEach
            }
            match.method.addInstructions(
                0,
                """
                    invoke-static { p0, p1 }, $GUARD_ROW_ACTION
                    move-result-object p1
                    invoke-static { p0 }, $TAGGED_ITEM
                    move-result-object p0
                    invoke-static { p0, p$modifierParameter }, $ROW_MODIFIER
                    move-result-object p$modifierParameter
                """,
            )
            rowHooked = true
            logger.info(
                "Rule display trial row hook in ${match.classDef.type} ${match.method.name} " +
                    "modifier parameter $modifierParameter",
            )
        }
        if (!rowHooked) {
            val rowReferences = (LabeledItemRemoveRowFingerprint.matchAll() +
                LabeledItemAddRowFingerprint.matchAll())
                .flatMap { match ->
                    match.method.implementation!!.instructions.mapNotNull {
                        it.getReference<MethodReference>()
                    }
                }
                .filter { reference ->
                    val parameters = reference.parameterTypes.map(CharSequence::toString)
                    parameters.size > ROW_MODIFIER_PARAMETER &&
                        parameters[2] == "I" && parameters[3] == "I" &&
                        parameters[ROW_MODIFIER_PARAMETER] == COMPOSE_MODIFIER
                }
                .distinctBy { "${it.definingClass}->${it.name}${it.parameterTypes}" }
            if (rowReferences.isEmpty()) throw PatchException("No labeled item row anchor matched")
            rowReferences.forEach { reference ->
                val row = mutableClassDefBy(reference.definingClass).methods.single { method ->
                    method.name == reference.name &&
                        method.parameterTypes.map(CharSequence::toString) ==
                        reference.parameterTypes.map(CharSequence::toString)
                }
                row.addInstructions(
                    0,
                    """
                        invoke-static { p0, p1 }, $GUARD_ROW_ACTION
                        move-result-object p1
                        invoke-static { p0 }, $TAGGED_ITEM
                        move-result-object p0
                        invoke-static { p0, p$ROW_MODIFIER_PARAMETER }, $ROW_MODIFIER
                        move-result-object p$ROW_MODIFIER_PARAMETER
                    """,
                )
                logger.info("Rule display trial row hook via wrapper in ${reference.definingClass}")
            }
        }
    } catch (ex: Exception) {
        logger.warning("Skipped the rule display trial row hook: ${ex.message}")
    }

    // Data-level tag and faded icon in the labeled item constructor. This
    // does not depend on the row composable, its log string, or the alpha
    // modifier class, all of which may miss in release builds. Toast D
    // proves a rule item was constructed and tagged.
    try {
        val constructors = LabeledItemConstructorFingerprint.matchAll()
        if (constructors.isEmpty()) throw PatchException("No labeled item constructor matched")
        // Every constructor of each candidate class, primary and synthetic
        // defaults alike: the first two parameters are id and label in both.
        constructors.map { it.classDef.type }.distinct().forEach { type ->
            mutableClassDefBy(type).methods.filter { method ->
                method.name == "<init>" &&
                    method.parameterTypes.map(CharSequence::toString).take(2) ==
                    listOf("Ljava/lang/String;", "Ljava/lang/String;")
            }.forEach { constructor ->
                val parameters = constructor.parameterTypes.map(CharSequence::toString)
                val grey = if (parameters.getOrNull(3) == "Landroid/graphics/drawable/Drawable;") {
                    """
                    invoke-static { p1, p4 }, $GREY_ICON
                    move-result-object p4
                    check-cast p4, Landroid/graphics/drawable/Drawable;
                    """
                } else {
                    ""
                }
                constructor.addInstructions(
                    0,
                    """
                    invoke-static { p1, p2 }, $TAGGED_LABEL
                    move-result-object p2
                    $grey
                    """,
                )
                logger.info("Rule display trial item constructor hook in $type $parameters")
            }
        }
    } catch (ex: Exception) {
        logger.warning("Skipped the rule display trial item constructor hook: ${ex.message}")
    }

    // Construction sites: tag each item in place right after it is created.
    // This still runs if the constructor is inlined into the call site or
    // its shape anchor misses, as long as the creation call itself remains.
    try {
        var sites = 0
        (LabeledItemConstructionFingerprint.matchAll() +
            LabeledItemDefaultConstructionFingerprint.matchAll())
            .distinctBy { "${it.classDef.type}->${it.method.name}${it.method.parameterTypes}" }
            .forEach { match ->
                val calls = match.method.implementation!!.instructions.withIndex()
                    .filter { (_, instruction) ->
                        val reference = instruction.getReference<MethodReference>()
                        instruction.opcode == Opcode.INVOKE_DIRECT &&
                            reference?.name == "<init>" &&
                            reference.parameterTypes.map(CharSequence::toString).take(2) ==
                            listOf("Ljava/lang/String;", "Ljava/lang/String;") &&
                            reference.parameterTypes.getOrNull(3)?.toString() ==
                            "Landroid/graphics/drawable/Drawable;"
                    }
                    .map { it.index }
                calls.asReversed().forEach { call ->
                    val instruction = match.method.getInstruction(call)
                    val receiver = when (instruction) {
                        is FiveRegisterInstruction -> instruction.registerC
                        is RegisterRangeInstruction -> instruction.startRegister
                        else -> return@forEach
                    }
                    match.method.addInstructions(
                        call + 1,
                        "invoke-static { v$receiver }, $TAG_ITEM_IN_PLACE",
                    )
                    sites++
                }
                if (calls.isNotEmpty()) {
                    logger.info(
                        "Rule display trial item construction sites in " +
                            "${match.classDef.type} ${match.method.name}: ${calls.size}",
                    )
                }
            }
        if (sites == 0) throw PatchException("No labeled item construction site matched")
    } catch (ex: Exception) {
        logger.warning("Skipped the rule display trial construction site hook: ${ex.message}")
    }

    // State-level tag: the view-state content lists are the exact items the
    // lazy list renders. Tagging them at state construction survives the
    // item constructor and row composable being inlined away, which is how
    // v1.120.2 showed rule apps selected but untagged. Construction sites
    // of the exact state classes are hooked too, in case those constructors
    // inline into the combine lambda instead.
    try {
        var stateHooks = 0
        listOf(
            SplitTunnelViewStateContentToStringFingerprint to 2,
            SplitTunnelSystemAppsContentToStringFingerprint to 1,
        ).forEach { (fingerprint, listParameters) ->
            val type = fingerprint.originalClassDef.type
            mutableClassDefBy(type).methods.filter { method ->
                method.name == "<init>" &&
                    method.parameterTypes.map(CharSequence::toString)
                        .take(listParameters).all { it == "Ljava/util/List;" }
            }.forEach { constructor ->
                val calls = (1..listParameters).joinToString("\n") { parameter ->
                    "invoke-static { p$parameter }, $TAG_ITEMS_IN_LIST"
                }
                constructor.addInstructions(0, calls)
                stateHooks++
                logger.info("Rule display trial state constructor hook in $type")
            }
            constructionSitesFingerprint(type).matchAll()
                .distinctBy { "${it.classDef.type}->${it.method.name}${it.method.parameterTypes}" }
                .forEach { match ->
                    val calls = match.method.implementation!!.instructions.withIndex()
                        .filter { (_, instruction) ->
                            val reference = instruction.getReference<MethodReference>()
                            instruction.opcode == Opcode.INVOKE_DIRECT &&
                                reference?.definingClass == type && reference.name == "<init>"
                        }
                    calls.asReversed().forEach { (call, instruction) ->
                        val registers = when (instruction) {
                            is FiveRegisterInstruction -> listOf(
                                instruction.registerC, instruction.registerD, instruction.registerE,
                                instruction.registerF, instruction.registerG,
                            )
                            is RegisterRangeInstruction ->
                                (0 until instruction.registerCount)
                                    .map { instruction.startRegister + it }
                            else -> return@forEach
                        }
                        // Receiver first, then the list arguments.
                        val tagCalls = registers.drop(1).take(listParameters)
                            .joinToString("\n") { register ->
                                "invoke-static { v$register }, $TAG_ITEMS_IN_LIST"
                            }
                        if (tagCalls.isNotEmpty()) {
                            match.method.addInstructions(call, tagCalls)
                            stateHooks++
                        }
                    }
                }
        }
        if (stateHooks == 0) throw PatchException("No view-state content hook matched")
        logger.info("Rule display trial state hooks: $stateHooks")
    } catch (ex: Exception) {
        logger.warning("Skipped the rule display trial state hooks: ${ex.message}")
    }

    // Exact labeled item class: every constructor and copy variant, plus
    // list returns of methods constructing it (the loadApps path), plus the
    // view model add/remove guard so minus does nothing even if the row
    // hook misses.
    try {
        val itemType = LabeledItemToStringFingerprint.originalClassDef.type
        mutableClassDefBy(itemType).methods.filter { method ->
            method.parameterTypes.map(CharSequence::toString).take(2) ==
                listOf("Ljava/lang/String;", "Ljava/lang/String;") &&
                (method.name == "<init>" || method.returnType == itemType)
        }.forEach { method ->
            val parameters = method.parameterTypes.map(CharSequence::toString)
            // Static copy helpers shift parameters by one.
            val isStatic = com.android.tools.smali.dexlib2.AccessFlags.STATIC
                .isSet(method.accessFlags)
            val idRegister = if (isStatic) 0 else 1
            val labelRegister = idRegister + 1
            val iconRegister = idRegister + 3
            val greyCall = if (parameters.getOrNull(3) == "Landroid/graphics/drawable/Drawable;") {
                """
                invoke-static { p$idRegister, p$iconRegister }, $GREY_ICON
                move-result-object p$iconRegister
                check-cast p$iconRegister, Landroid/graphics/drawable/Drawable;
                """
            } else {
                ""
            }
            method.addInstructions(
                0,
                """
                invoke-static { p$idRegister, p$labelRegister }, $TAGGED_LABEL
                move-result-object p$labelRegister
                $greyCall
                """,
            )
            logger.info("Rule display trial exact item hook in $itemType ${method.name} $parameters")
        }

        var listReturns = 0
        constructionSitesFingerprint(itemType).matchAll()
            .distinctBy { "${it.classDef.type}->${it.method.name}${it.method.parameterTypes}" }
            .forEach { match ->
                if (match.method.returnType != "Ljava/util/List;" &&
                    match.method.returnType != "Ljava/lang/Object;"
                ) {
                    return@forEach
                }
                val returns = match.method.implementation!!.instructions.withIndex()
                    .filter { (_, instruction) -> instruction.opcode == Opcode.RETURN_OBJECT }
                    .map { it.index }
                returns.asReversed().forEach { index ->
                    val result = match.method
                        .getInstruction<OneRegisterInstruction>(index).registerA
                    match.method.addInstructions(
                        index,
                        "invoke-static { v$result }, $TAG_ITEMS_IN_LIST",
                    )
                    listReturns++
                }
            }
        logger.info("Rule display trial item list-return hooks: $listReturns")

        viewModelTypes.distinct().forEach { viewModelType ->
            mutableClassDefBy(viewModelType).methods.filter { method ->
                method.returnType == "V" &&
                    // v0 must be a local, not p0, for the guard result.
                    (method.implementation?.registerCount ?: 0) > 2 &&
                    method.parameterTypes.map(CharSequence::toString) == listOf(itemType)
            }.forEach { method ->
                method.addInstructions(
                    0,
                    """
                    invoke-static { p1 }, $SHOULD_BLOCK_ITEM_ACTION
                    move-result v0
                    if-eqz v0, :rule_display_continue
                    return-void
                    :rule_display_continue
                    nop
                    """,
                )
                logger.info(
                    "Rule display trial add/remove guard in $viewModelType ${method.name}",
                )
            }
        }
    } catch (ex: Exception) {
        logger.warning("Skipped the rule display trial exact item hooks: ${ex.message}")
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

        try {
            captureSplitTunnelingResultHandler()
        } catch (ex: Exception) {
            logger.warning("Skipped the split tunneling result handler capture: ${ex.message}")
        }

        addRuleDisplayTrial()

        // Core union: rule matches join the included/excluded list the VPN
        // config reads. The reads may be getter calls or, when R8 inlined
        // the getters, direct field reads whose destination register holds
        // the list with no move-result after it. Handle both, and never let
        // this anchor fail the whole patch.
        try {
            val appsSplitTunneling = appsSplitTunnelingFingerprint().match()
            appsSplitTunneling.method.apply {
                appsSplitTunneling.instructionMatches.map { it.index }.asReversed().forEach { read ->
                    val instruction = getInstruction(read)
                    val list: Int
                    val insertAt: Int
                    if (instruction.opcode == Opcode.IGET_OBJECT) {
                        list = (instruction as OneRegisterInstruction).registerA
                        insertAt = read + 1
                    } else {
                        if (getInstruction(read + 1).opcode != Opcode.MOVE_RESULT_OBJECT) {
                            throw PatchException("No result move after the read at $read in $this")
                        }
                        list = getInstruction<OneRegisterInstruction>(read + 1).registerA
                        insertAt = read + 2
                    }
                    addInstructions(
                        insertAt,
                        """
                            invoke-static { v$list }, $WITH_MATCHING_APPS
                            move-result-object v$list
                        """,
                    )
                }
            }
            logger.info(
                "Split tunneling rules union hook in ${appsSplitTunneling.classDef.type} " +
                    appsSplitTunneling.method.name,
            )
        } catch (ex: Exception) {
            logger.warning("Skipped the split tunneling rules union hook: ${ex.message}")
        }
    }
}
