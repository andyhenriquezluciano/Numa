/* Copyright (C) 2026 SFG545
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

import Numa
import QtQuick

RoundedSurfaceFrame {
    id: root

    property bool current: false
    property bool hovered: false
    property bool focused: false
    property bool searchMatch: false
    property color accent: NumaAppearance.textColor
    property color accentSoft: accent
    property color idleFill: "transparent"
    property color hoverFill: NumaAppearance.rosePine
        ? (NumaAppearance.theme === "rose_pine_dawn" ? "#ede8e4" : tint(NumaAppearance.textColor, 0.08))
        : "#16ffffff"

    function tint(color, alpha) { return Qt.rgba(color.r, color.g, color.b, alpha); }

    radius: 10
    softGlow: current || hovered || searchMatch
    showBorder: softGlow || focused
    fillColor: NumaAppearance.rosePine && (current || searchMatch) ? NumaAppearance.highlightColor
        : searchMatch ? tint(accent, 0.30)
        : current ? tint(accent, hovered ? 0.22 : 0.14)
        : hovered ? hoverFill : idleFill
    border.color: NumaAppearance.rosePine ? (showBorder ? NumaAppearance.borderColor : "transparent")
        : searchMatch ? accent
        : focused ? accentSoft
        : current ? tint(accentSoft, hovered ? 0.52 : 0.34)
        : hovered ? outlineColor : "transparent"
    glowColor: current ? accentSoft : "#ffffff"

    Behavior on fillColor {
        enabled: NumaAppearance.theme !== "rose_pine_dawn"
        ColorAnimation { duration: 110 }
    }
    Behavior on border.color { ColorAnimation { duration: 110 } }
}
