package com.umbraix.agent.agent

import android.accessibilityservice.AccessibilityService
import android.content.Context
import com.umbraix.agent.accessibility.AccessibilityActionEngine
import com.umbraix.agent.accessibility.AccessibilityBridge
import com.umbraix.agent.accessibility.ActionResult
import com.umbraix.agent.accessibility.AgentKillSwitch
import com.umbraix.agent.accessibility.ScrollDirection
import com.umbraix.agent.safety.ActionSafetyGate
import com.umbraix.agent.safety.RiskLevel
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

/**
 * Single source of truth for Android phone-control tool declarations and execution.
 * Shared by GeminiLiveClient, AutonomousAgentLoop, GeminiRepository, and UmbraixViewModel.
 */
object PhoneTools {
    const val INSPECT_TREE_MAX_CHARS = 9000

    private fun argString(args: JsonObject, key: String): String? =
        (args[key] as? JsonPrimitive)?.contentOrNull

    private fun argInt(args: JsonObject, key: String): Int? {
        val p = args[key] as? JsonPrimitive ?: return null
        return p.contentOrNull?.toIntOrNull() ?: p.intOrNull
    }

    private fun argFloat(args: JsonObject, key: String): Float? =
        (args[key] as? JsonPrimitive)?.contentOrNull?.toFloatOrNull()

    private fun argLong(args: JsonObject, key: String): Long? =
        (args[key] as? JsonPrimitive)?.contentOrNull?.toLongOrNull()

    private fun argBool(args: JsonObject, key: String): Boolean? =
        (args[key] as? JsonPrimitive)?.booleanOrNull

    private fun nodeContextForRisk(id: Int): String {
        val live = AccessibilityBridge.inspectNodeContext(id)
        val treeCtx = AccessibilityBridge.lastTreeSummary.value
        val line = treeCtx.lineSequence().firstOrNull { it.trimStart().startsWith("[$id]") }.orEmpty()
        return listOf(live, line).filter { it.isNotBlank() }.joinToString(" ").trim()
    }

    suspend fun execute(
        context: Context?,
        name: String,
        args: JsonObject
    ): ActionResult {
        if (AgentKillSwitch.isAborted()) {
            return ActionResult(false, "ABORTED_BY_KILL_SWITCH")
        }
        return when (name) {
            "open_app" -> {
                val appName = argString(args, "app_name").orEmpty()
                AccessibilityBridge.openApp(appName, fallbackContext = context)
            }
            "open_dialer" -> {
                val number = argString(args, "number")
                val risk = ActionSafetyGate.classifyRisk("open_dialer", number.orEmpty())
                if (risk.level != RiskLevel.SAFE) {
                    val approved = ActionSafetyGate.requestApproval(
                        "open_dialer",
                        "Open dialer ${number.orEmpty().take(40)}",
                        risk
                    )
                    if (!approved) return ActionResult(false, "Action cancelled by user safety gate.")
                }
                val ctx = context ?: AccessibilityBridge.getService()
                    ?: return ActionResult(false, "No context available to open dialer")
                AccessibilityActionEngine.openDialer(ctx, number)
            }
            "youtube_search" -> {
                val query = argString(args, "query").orEmpty()
                val ctx = context ?: AccessibilityBridge.getService()
                    ?: return ActionResult(false, "No context available to search YouTube")
                AccessibilityActionEngine.youtubeSearch(ctx, query)
            }
            "open_url" -> {
                val url = argString(args, "url").orEmpty()
                val risk = ActionSafetyGate.classifyRisk("open_url", url)
                if (risk.level != RiskLevel.SAFE) {
                    val approved = ActionSafetyGate.requestApproval(
                        "open_url",
                        "Open URL ${url.take(80)}",
                        risk
                    )
                    if (!approved) return ActionResult(false, "Action cancelled by user safety gate.")
                }
                val ctx = context ?: AccessibilityBridge.getService()
                    ?: return ActionResult(false, "No context available to open URL")
                AccessibilityActionEngine.openUrl(ctx, url)
            }
            "inspect_screen" -> {
                AccessibilityBridge.captureScreenTree().fold(
                    onSuccess = { ActionResult(true, it.take(INSPECT_TREE_MAX_CHARS)) },
                    onFailure = { ActionResult(false, "Accessibility not connected: ${it.message}") }
                )
            }
            "tap_node" -> {
                val id = argInt(args, "node_id")
                    ?: return ActionResult(false, "Missing node_id")
                val nodeCtx = nodeContextForRisk(id)
                val risk = ActionSafetyGate.classifyRisk("tap_node", "node $id", nodeCtx)
                if (risk.level != RiskLevel.SAFE) {
                    val approved = ActionSafetyGate.requestApproval(
                        "tap_node",
                        "Tap node #$id ${nodeCtx.take(80)}",
                        risk
                    )
                    if (!approved) return ActionResult(false, "Action cancelled by user safety gate.")
                }
                AccessibilityBridge.tapNode(id)
            }
            "long_press_node" -> {
                val id = argInt(args, "node_id")
                    ?: return ActionResult(false, "Missing node_id")
                val nodeCtx = nodeContextForRisk(id)
                val risk = ActionSafetyGate.classifyRisk("long_press_node", "node $id", nodeCtx)
                if (risk.level != RiskLevel.SAFE) {
                    val approved = ActionSafetyGate.requestApproval(
                        "long_press_node",
                        "Long-press node #$id ${nodeCtx.take(80)}",
                        risk
                    )
                    if (!approved) return ActionResult(false, "Action cancelled by user safety gate.")
                }
                AccessibilityBridge.longPressNode(id)
            }
            "tap_coordinates" -> {
                val x = argFloat(args, "x")
                val y = argFloat(args, "y")
                if (x == null || y == null || !x.isFinite() || !y.isFinite() || x < 0f || y < 0f) {
                    return ActionResult(false, "Invalid or missing x/y coordinates")
                }
                val pointCtx = AccessibilityBridge.inspectPointContext(x, y)
                val risk = ActionSafetyGate.classifyRisk(
                    "tap_coordinates",
                    "(${x.toInt()}, ${y.toInt()})",
                    pointCtx
                )
                if (risk.level != RiskLevel.SAFE) {
                    val approved = ActionSafetyGate.requestApproval(
                        "tap_coordinates",
                        "Tap (${x.toInt()}, ${y.toInt()}) ${pointCtx.take(60)}",
                        risk
                    )
                    if (!approved) return ActionResult(false, "Action cancelled by user safety gate.")
                }
                AccessibilityBridge.tapAt(x, y)
            }
            "type_text" -> {
                val id = argInt(args, "node_id")
                    ?: return ActionResult(false, "Missing node_id")
                val text = argString(args, "text").orEmpty()
                val submit = argBool(args, "submit") ?: false
                if (submit) {
                    val nodeCtx = nodeContextForRisk(id)
                    val focusedCtx = AccessibilityBridge.inspectFocusedContext()
                    val risk = ActionSafetyGate.classifyRisk(
                        "type_text",
                        "node $id submit=true",
                        "$nodeCtx $focusedCtx $text"
                    )
                    if (risk.level != RiskLevel.SAFE) {
                        val approved = ActionSafetyGate.requestApproval(
                            "type_text",
                            "Type & submit into node #$id ${nodeCtx.take(60)}",
                            risk
                        )
                        if (!approved) return ActionResult(false, "Action cancelled by user safety gate.")
                    }
                }
                AccessibilityBridge.typeIntoNode(id, text, submit)
            }
            "press_enter" -> {
                val focusedCtx = AccessibilityBridge.inspectFocusedContext()
                val risk = ActionSafetyGate.classifyRisk("press_enter", "focused input", focusedCtx)
                if (risk.level != RiskLevel.SAFE) {
                    val approved = ActionSafetyGate.requestApproval(
                        "press_enter",
                        "Press Enter on ${focusedCtx.take(60).ifBlank { "focused field" }}",
                        risk
                    )
                    if (!approved) return ActionResult(false, "Action cancelled by user safety gate.")
                }
                AccessibilityBridge.pressEnter()
            }
            "scroll_screen" -> {
                val dir = when (argString(args, "direction")?.lowercase()) {
                    "up" -> ScrollDirection.UP
                    "left" -> ScrollDirection.LEFT
                    "right" -> ScrollDirection.RIGHT
                    else -> ScrollDirection.DOWN
                }
                AccessibilityBridge.scroll(dir)
            }
            "press_global" -> {
                when (argString(args, "action")?.lowercase()) {
                    "home" -> AccessibilityBridge.performGlobal(AccessibilityService.GLOBAL_ACTION_HOME, "Home")
                    "back" -> AccessibilityBridge.performGlobal(AccessibilityService.GLOBAL_ACTION_BACK, "Back")
                    "recents" -> AccessibilityBridge.performGlobal(AccessibilityService.GLOBAL_ACTION_RECENTS, "Recents")
                    "notifications" -> AccessibilityBridge.performGlobal(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS, "Notifications")
                    else -> ActionResult(false, "Unknown global action")
                }
            }
            "wait_ms" -> {
                val ms = (argLong(args, "ms") ?: 600L).coerceIn(150L, 3000L)
                delay(ms)
                ActionResult(true, "Waited ${ms}ms")
            }
            else -> ActionResult(false, "Unknown tool: $name")
        }
    }

    fun buildDeclarations(): JsonArray = buildJsonArray {
        add(buildJsonObject {
            put("name", "open_app")
            put(
                "description",
                "Opens an installed Android app by friendly name, alias, or package name (e.g., YouTube, Phone, Dialer, WhatsApp, Settings, Chrome)."
            )
            put("parameters", buildJsonObject {
                put("type", "OBJECT")
                put("properties", buildJsonObject {
                    put("app_name", buildJsonObject {
                        put("type", "STRING")
                        put("description", "App name or package name")
                    })
                })
                put("required", buildJsonArray { add(JsonPrimitive("app_name")) })
            })
        })
        add(buildJsonObject {
            put("name", "youtube_search")
            put("description", "Directly opens YouTube and searches for a video query (faster and more reliable than clicking search).")
            put("parameters", buildJsonObject {
                put("type", "OBJECT")
                put("properties", buildJsonObject {
                    put("query", buildJsonObject {
                        put("type", "STRING")
                        put("description", "Search query, e.g. MrBeast challenge")
                    })
                })
                put("required", buildJsonArray { add(JsonPrimitive("query")) })
            })
        })
        add(buildJsonObject {
            put("name", "open_dialer")
            put("description", "Opens the Android Phone dialer app (optionally pre-filling a phone number).")
            put("parameters", buildJsonObject {
                put("type", "OBJECT")
                put("properties", buildJsonObject {
                    put("number", buildJsonObject {
                        put("type", "STRING")
                        put("description", "Optional phone number to pre-fill")
                    })
                })
            })
        })
        add(buildJsonObject {
            put("name", "open_url")
            put("description", "Opens a website URL in the default Android browser.")
            put("parameters", buildJsonObject {
                put("type", "OBJECT")
                put("properties", buildJsonObject {
                    put("url", buildJsonObject { put("type", "STRING") })
                })
                put("required", buildJsonArray { add(JsonPrimitive("url")) })
            })
        })
        add(buildJsonObject {
            put("name", "inspect_screen")
            put("description", "Reads the current Android screen's interactive UI tree (node IDs, labels, hints, bounds).")
            put("parameters", buildJsonObject {
                put("type", "OBJECT")
                put("properties", buildJsonObject {})
            })
        })
        add(buildJsonObject {
            put("name", "tap_node")
            put("description", "Taps a specific UI node by its integer node_id obtained from inspect_screen.")
            put("parameters", buildJsonObject {
                put("type", "OBJECT")
                put("properties", buildJsonObject {
                    put("node_id", buildJsonObject { put("type", "INTEGER") })
                })
                put("required", buildJsonArray { add(JsonPrimitive("node_id")) })
            })
        })
        add(buildJsonObject {
            put("name", "long_press_node")
            put("description", "Long-presses a UI node by node_id.")
            put("parameters", buildJsonObject {
                put("type", "OBJECT")
                put("properties", buildJsonObject {
                    put("node_id", buildJsonObject { put("type", "INTEGER") })
                })
                put("required", buildJsonArray { add(JsonPrimitive("node_id")) })
            })
        })
        add(buildJsonObject {
            put("name", "tap_coordinates")
            put("description", "Taps raw screen coordinates (x, y) when a node has no reliable ID.")
            put("parameters", buildJsonObject {
                put("type", "OBJECT")
                put("properties", buildJsonObject {
                    put("x", buildJsonObject { put("type", "NUMBER") })
                    put("y", buildJsonObject { put("type", "NUMBER") })
                })
                put("required", buildJsonArray {
                    add(JsonPrimitive("x"))
                    add(JsonPrimitive("y"))
                })
            })
        })
        add(buildJsonObject {
            put("name", "type_text")
            put("description", "Types text into a non-sensitive input field identified by node_id. Set submit=true to press Search/Enter after typing.")
            put("parameters", buildJsonObject {
                put("type", "OBJECT")
                put("properties", buildJsonObject {
                    put("node_id", buildJsonObject { put("type", "INTEGER") })
                    put("text", buildJsonObject { put("type", "STRING") })
                    put("submit", buildJsonObject { put("type", "BOOLEAN") })
                })
                put("required", buildJsonArray {
                    add(JsonPrimitive("node_id"))
                    add(JsonPrimitive("text"))
                })
            })
        })
        add(buildJsonObject {
            put("name", "press_enter")
            put("description", "Presses the keyboard Enter/Search button on the currently focused input field.")
            put("parameters", buildJsonObject {
                put("type", "OBJECT")
                put("properties", buildJsonObject {})
            })
        })
        add(buildJsonObject {
            put("name", "scroll_screen")
            put("description", "Scrolls the current Android screen up, down, left, or right.")
            put("parameters", buildJsonObject {
                put("type", "OBJECT")
                put("properties", buildJsonObject {
                    put("direction", buildJsonObject {
                        put("type", "STRING")
                        put("description", "One of: down, up, left, right")
                    })
                })
                put("required", buildJsonArray { add(JsonPrimitive("direction")) })
            })
        })
        add(buildJsonObject {
            put("name", "press_global")
            put("description", "Performs a global Android navigation action: home, back, recents, or notifications.")
            put("parameters", buildJsonObject {
                put("type", "OBJECT")
                put("properties", buildJsonObject {
                    put("action", buildJsonObject {
                        put("type", "STRING")
                        put("description", "One of: home, back, recents, notifications")
                    })
                })
                put("required", buildJsonArray { add(JsonPrimitive("action")) })
            })
        })
        add(buildJsonObject {
            put("name", "wait_ms")
            put("description", "Waits briefly (150–3000ms) for an app or animation to finish loading.")
            put("parameters", buildJsonObject {
                put("type", "OBJECT")
                put("properties", buildJsonObject {
                    put("ms", buildJsonObject { put("type", "INTEGER") })
                })
            })
        })
    }
}
