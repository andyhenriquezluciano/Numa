/* Copyright (C) 2026 SFG545. SPDX-License-Identifier: AGPL-3.0-or-later */

import QtQuick
import Numa

Item {
    id: root

    required property Item backdrop
    required property color accent
    required property color ink
    property real radius: 18
    property bool backdropLive: false
    property bool softGlow: true

    function refresh() { glass.refresh(); }

    Glass {
        id: glass
        anchors.fill: parent
        backdrop: root.backdrop
        radius: root.radius
        live: root.backdropLive
        shadowOpacity: 0
        bevelDepth: 0
        refraction: 0
        chromaticAberration: 0
        edgeHighlight: 0
    }

    Rectangle {
        anchors.fill: parent
        radius: root.radius
        color: NumaAppearance.theme === "rose_pine_dawn" ? NumaAppearance.overlayColor
            : NumaAppearance.rosePine ? NumaAppearance.surfaceColor
            : Qt.rgba(root.ink.r, root.ink.g, root.ink.b, 0.52)
    }

    Rectangle {
        anchors.fill: parent
        radius: root.radius
        visible: !NumaAppearance.rosePine
        gradient: Gradient {
            orientation: Gradient.Horizontal
            GradientStop { position: 0.0; color: Qt.rgba(root.accent.r, root.accent.g, root.accent.b, 0.26) }
            GradientStop { position: 0.45; color: Qt.rgba(root.accent.r, root.accent.g, root.accent.b, 0.14) }
            GradientStop { position: 1.0; color: Qt.rgba(root.accent.r, root.accent.g, root.accent.b, 0.08) }
        }
    }

    RoundedSurfaceFrame {
        anchors.fill: parent
        radius: root.radius
        softGlow: root.softGlow
        outlineWidth: NumaAppearance.borderWidth
    }
}
