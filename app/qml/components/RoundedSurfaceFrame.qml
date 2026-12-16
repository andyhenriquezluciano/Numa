/* Copyright (C) 2026 SFG545
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

import QtQuick

Rectangle {
    id: frameRoot

    property color fillColor: "transparent"
    property color glowColor: "#ffffff"
    property bool softGlow: true
    property bool showBorder: true
    property int outlineWidth: NumaAppearance.controlBorderWidth
    readonly property color outlineColor: NumaAppearance.rosePine ? NumaAppearance.borderColor : "#30ffffff"
    readonly property bool hasEdgeGlow: softGlow && showBorder && border.width > 0
        && border.color.a > 0 && !NumaAppearance.rosePine

    radius: 20
    color: frameRoot.fillColor
    border.color: frameRoot.showBorder ? frameRoot.outlineColor : "transparent"
    border.width: frameRoot.showBorder && NumaAppearance.bordersEnabled ? frameRoot.outlineWidth : 0
    antialiasing: true

    Rectangle {
        anchors.fill: parent
        anchors.margins: 1
        radius: Math.max(0, frameRoot.radius - 1)
        color: "transparent"
        border.color: Qt.rgba(frameRoot.glowColor.r, frameRoot.glowColor.g, frameRoot.glowColor.b, 0.1)
        border.width: 1
        antialiasing: true
        visible: frameRoot.hasEdgeGlow
    }

    Rectangle {
        anchors.fill: parent
        anchors.margins: 2
        radius: Math.max(0, frameRoot.radius - 2)
        color: "transparent"
        border.color: Qt.rgba(frameRoot.glowColor.r, frameRoot.glowColor.g, frameRoot.glowColor.b, 0.04)
        border.width: 1
        antialiasing: true
        visible: frameRoot.hasEdgeGlow
    }

    Rectangle {
        anchors.top: parent.top
        anchors.left: parent.left
        anchors.right: parent.right
        height: frameRoot.height < 80 ? frameRoot.height : Math.min(parent.height * 0.35, 120)
        radius: frameRoot.radius
        color: "transparent"
        visible: frameRoot.hasEdgeGlow
        gradient: Gradient {
            GradientStop { position: 0.0; color: Qt.rgba(frameRoot.glowColor.r, frameRoot.glowColor.g, frameRoot.glowColor.b, 0.06) }
            GradientStop { position: frameRoot.height < 80 ? 0.5 : 1.0; color: "transparent" }
        }
    }
}

