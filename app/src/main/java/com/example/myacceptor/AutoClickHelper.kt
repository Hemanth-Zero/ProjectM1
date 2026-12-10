package com.example.myacceptor

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import java.util.concurrent.ConcurrentHashMap
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo

object AutoClickHelper {

    private const val TAG = "AutoClickHelper"

    private val AMOUNT_PATTERNS = listOf(
        Regex("""(?:₹|Rs\.?|INR)\s*([\d,]+(?:\.\d{1,2})?)""", RegexOption.IGNORE_CASE),
        Regex("""([\d,]+(?:\.\d{1,2})?)\s*(?:₹|Rs\.?|INR)""", RegexOption.IGNORE_CASE)
    )

    data class ScanResult(
        val amount: Float?,
        val targetNode: AccessibilityNodeInfo?,
        val targetBounds: Rect?,
        val matchedKeyword: String?,
        val isSwipe: Boolean
    )

    /**
     * Extracts currency fare amounts (₹, Rs, INR) from a given string.
     * Supports formats like:
     * - ₹150, ₹ 150, ₹150.50, ₹ 1,250.00
     * - Rs. 200, Rs 200, Rs.200
     * - INR 350
     * - 200 Rs, 150 ₹
     */
    fun extractAmountFromText(rawText: String): Float? {
        val text = rawText.replace('\u00A0', ' ')
        if (text.isBlank()) return null
        for (pattern in AMOUNT_PATTERNS) {
            val match = pattern.find(text)
            if (match != null) {
                val rawNum = match.groupValues[1].replace(",", "").trim()
                val parsed = rawNum.toFloatOrNull()
                if (parsed != null && parsed > 0f) {
                    return parsed
                }
            }
        }
        return null
    }

    // Compiled whole-word patterns, cached per keyword (scanning runs every ~120ms).
    private val keywordPatternCache = ConcurrentHashMap<String, Regex>()

    private fun keywordPattern(keyword: String): Regex =
        keywordPatternCache.getOrPut(keyword) {
            // Match the keyword as a whole word so "Book" does not match "Booking",
            // "Accept" does not match "Accepted" and "Take" does not match "Mistake".
            Regex("""(?<![\p{L}\p{N}])${Regex.escape(keyword)}(?![\p{L}\p{N}])""", RegexOption.IGNORE_CASE)
        }

    /**
     * Checks if node text or contentDescription contains any of the target keywords as a whole word.
     * Returns the matched keyword, or null if no match.
     */
    fun matchesKeywords(text: String?, desc: String?, keywords: List<String>): String? {
        if (keywords.isEmpty()) return null
        val cleanText = text?.replace('\u00A0', ' ')?.trim()
        val cleanDesc = desc?.replace('\u00A0', ' ')?.trim()
        if (cleanText.isNullOrEmpty() && cleanDesc.isNullOrEmpty()) return null

        for (kw in keywords) {
            val cleanKw = kw.trim()
            if (cleanKw.isEmpty()) continue
            val pattern = keywordPattern(cleanKw)
            if (cleanText != null && pattern.containsMatchIn(cleanText)) return cleanKw
            if (cleanDesc != null && pattern.containsMatchIn(cleanDesc)) return cleanKw
        }
        return null
    }

    /**
     * Detects if the element indicates a swipe/slider action (e.g. "Swipe to Accept", "Slide to accept", "Roll").
     */
    fun isSwipeAction(text: String?, desc: String?, className: String? = null): Boolean {
        val combined = "${text ?: ""} ${desc ?: ""} ${className ?: ""}".lowercase()
        return combined.contains("swipe") ||
                combined.contains("slide") ||
                combined.contains("drag") ||
                combined.contains("seekbar") ||
                combined.contains("slider")
    }

    /**
     * Retrieves valid, non-empty screen coordinates for an AccessibilityNodeInfo.
     * If the node itself has empty bounds, checks its children or parent chain.
     */
    fun getValidScreenBounds(node: AccessibilityNodeInfo): Rect {
        val rect = Rect()
        node.getBoundsInScreen(rect)
        if (!rect.isEmpty && rect.width() > 0 && rect.height() > 0) {
            return rect
        }

        // Check immediate children
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val childRect = Rect()
            child.getBoundsInScreen(childRect)
            if (!childRect.isEmpty && childRect.width() > 0 && childRect.height() > 0) {
                return childRect
            }
        }

        // Check parent chain
        var parent = node.parent
        while (parent != null) {
            val parentRect = Rect()
            parent.getBoundsInScreen(parentRect)
            if (!parentRect.isEmpty && parentRect.width() > 0 && parentRect.height() > 0) {
                return parentRect
            }
            parent = parent.parent
        }

        return rect
    }

    /**
     * Scans multiple candidate root nodes (from all interactive windows and active window).
     * This avoids missing popups, dialogs, and bottom sheets that do not have active window focus!
     */
    fun scanCandidateRoots(
        roots: List<AccessibilityNodeInfo>,
        keywords: List<String>,
        isMoneyFilterOn: Boolean
    ): ScanResult {
        var foundAmount: Float? = null
        var foundTarget: AccessibilityNodeInfo? = null
        var foundBounds: Rect? = null
        var matchedKeyword: String? = null
        var isSwipe = false

        for (root in roots) {
            val queue = ArrayDeque<AccessibilityNodeInfo>()
            queue.addLast(root)
            var lastCurrencySymbolSeen = false

            while (queue.isNotEmpty()) {
                val node = queue.removeFirst()

                val nodeText = node.text?.toString()
                val nodeDesc = node.contentDescription?.toString()
                val nodeClass = node.className?.toString()

                // 1. Amount Detection
                if (foundAmount == null) {
                    val amountFromText = nodeText?.let { extractAmountFromText(it) }
                    val amountFromDesc = nodeDesc?.let { extractAmountFromText(it) }
                    val detected = amountFromText ?: amountFromDesc

                    if (detected != null) {
                        foundAmount = detected
                        lastCurrencySymbolSeen = false
                    } else if (lastCurrencySymbolSeen && !nodeText.isNullOrBlank()) {
                        val num = nodeText.trim().replace(",", "").replace(" ", "").toFloatOrNull()
                        if (num != null && num > 0f) {
                            foundAmount = num
                            lastCurrencySymbolSeen = false
                        }
                    } else {
                        val t = nodeText?.trim()?.replace('\u00A0', ' ')
                        if (t == "₹" || t.equals("Rs", ignoreCase = true) ||
                            t.equals("Rs.", ignoreCase = true) ||
                            t.equals("INR", ignoreCase = true)
                        ) {
                            lastCurrencySymbolSeen = true
                        }
                    }
                }

                // 2. Button / Target Detection
                if (foundTarget == null) {
                    val match = matchesKeywords(nodeText, nodeDesc, keywords)
                    if (match != null) {
                        matchedKeyword = match
                        isSwipe = isSwipeAction(nodeText, nodeDesc, nodeClass)

                        var clickableNode: AccessibilityNodeInfo? = null
                        if (node.isClickable) {
                            clickableNode = node
                        } else {
                            var parent = node.parent
                            while (parent != null) {
                                if (isSwipeAction(
                                        parent.text?.toString(),
                                        parent.contentDescription?.toString(),
                                        parent.className?.toString()
                                    )
                                ) {
                                    isSwipe = true
                                }
                                if (parent.isClickable) {
                                    clickableNode = parent
                                    break
                                }
                                parent = parent.parent
                            }
                        }

                        val chosenNode = clickableNode ?: node
                        val nodeBounds = getValidScreenBounds(node)
                        val chosenBounds = getValidScreenBounds(chosenNode)

                        foundTarget = chosenNode
                        foundBounds = if (!nodeBounds.isEmpty && nodeBounds.width() > 0) nodeBounds else chosenBounds
                    }
                }

                // Optimization: stop early if we found both target and (if needed) amount
                if (!isMoneyFilterOn && foundTarget != null) {
                    break
                }
                if (foundAmount != null && foundTarget != null) {
                    break
                }

                for (i in 0 until node.childCount) {
                    node.getChild(i)?.let { queue.addLast(it) }
                }
            }

            if (foundTarget != null && (!isMoneyFilterOn || foundAmount != null)) {
                break
            }
        }

        return ScanResult(foundAmount, foundTarget, foundBounds, matchedKeyword, isSwipe)
    }

    /**
     * Legacy single-root scanner wrapper.
     */
    fun scanScreen(
        root: AccessibilityNodeInfo,
        keywords: List<String>,
        isMoneyFilterOn: Boolean
    ): ScanResult {
        return scanCandidateRoots(listOf(root), keywords, isMoneyFilterOn)
    }

    /**
     * Executes the acceptance action automatically:
     * - If it's a swipe action: dispatches hardware swipe gesture across the button coordinates.
     * - If it's a click action:
     *   1. Dispatches simulated hardware tap gesture at the exact center (x, y) of the button.
     *      This guarantees custom views, Flutter, Jetpack Compose, and React Native apps receive
     *      a real physical touch event without requiring the user to touch the screen!
     *   2. Also triggers direct Accessibility ACTION_CLICK on targetNode and clickable parents
     *      to cover standard Android views.
     */
    fun executeAction(
        service: AccessibilityService,
        targetNode: AccessibilityNodeInfo,
        targetBounds: Rect?,
        isSwipe: Boolean
    ): Boolean {
        val bounds = if (targetBounds != null && !targetBounds.isEmpty && targetBounds.width() > 0) {
            targetBounds
        } else {
            getValidScreenBounds(targetNode)
        }

        if (isSwipe) {
            val swiped = performSwipeGesture(service, bounds)
            if (swiped) {
                Log.d(TAG, "Successfully dispatched swipe gesture on bounds: $bounds")
                return true
            }
            // Fallback: Try accessibility click if swipe failed
            if (targetNode.isClickable && targetNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return true
            }
        }

        // Click Action:
        // 1. Dispatch simulated hardware tap gesture (indistinguishable from user touching the screen)
        if (!bounds.isEmpty && bounds.width() > 0 && bounds.height() > 0) {
            if (performTapGesture(service, bounds)) {
                Log.d(TAG, "Dispatched physical tap gesture at (${bounds.centerX()}, ${bounds.centerY()})")
                // Do NOT also send ACTION_CLICK: a second click lands after the screen has
                // changed and can hit whatever replaced the accept button (or the whole card).
                return true
            }
        }

        // 2. Fallback: accessibility ACTION_CLICK on the nearest clickable node (itself or one ancestor)
        var node: AccessibilityNodeInfo? = targetNode
        while (node != null) {
            if (node.isClickable) {
                val clicked = node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                Log.d(TAG, "ACTION_CLICK fallback: $clicked")
                return clicked
            }
            node = node.parent
        }

        return false
    }

    /**
     * Backward-compatible overload without explicit bounds.
     */
    fun executeAction(
        service: AccessibilityService,
        targetNode: AccessibilityNodeInfo,
        isSwipe: Boolean
    ): Boolean {
        return executeAction(service, targetNode, null, isSwipe)
    }

    private fun performTapGesture(service: AccessibilityService, rect: Rect): Boolean {
        val x = rect.centerX().toFloat()
        val y = rect.centerY().toFloat()
        if (x <= 0 || y <= 0) return false

        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0, 60)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return service.dispatchGesture(gesture, null, null)
    }

    private fun performSwipeGesture(service: AccessibilityService, rect: Rect): Boolean {
        val width = rect.width()
        val startX = if (width > 60) (rect.left + width * 0.12f) else rect.left.toFloat()
        val endX = if (width > 60) (rect.right - width * 0.08f) else rect.right.toFloat()
        val y = rect.centerY().toFloat()
        if (startX >= endX || y <= 0) return false

        val path = Path().apply {
            moveTo(startX, y)
            lineTo(endX, y)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0, 320)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return service.dispatchGesture(gesture, null, null)
    }
}
