/* Copyright (C) 2026 SFG545
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

pragma ComponentBehavior: Bound

import QtQuick
import QtQuick.Layouts
import "."
import "home"

Item {
    id: row

    required property var controller
    required property var modelData
    required property int index
    property Item artworkViewport: null

    height: 48
    readonly property bool highlighted: controller.showKeyboardHighlight
        ? index === controller.activeIndex : rowMouse.containsMouse

    RoundedSurfaceFrame {
        anchors.fill: parent
        radius: 10
        softGlow: row.highlighted
        showBorder: row.highlighted
        fillColor: !row.highlighted ? "transparent"
            : NumaAppearance.theme === "rose_pine_dawn" ? "#ede8e4"
            : NumaAppearance.rosePine
                ? Qt.rgba(NumaAppearance.textColor.r, NumaAppearance.textColor.g, NumaAppearance.textColor.b, 0.08)
                : "#16ffffff"
        Behavior on fillColor {
            enabled: NumaAppearance.theme !== "rose_pine_dawn"
            ColorAnimation { duration: 110 }
        }
        Behavior on border.color { ColorAnimation { duration: 110 } }
    }

    RowLayout {
        anchors.fill: parent
        anchors.leftMargin: 8
        anchors.rightMargin: 10
        spacing: 10

        Item {
            Layout.preferredWidth: 32
            Layout.preferredHeight: 32
            RoundedArtwork {
                anchors.fill: parent
                loadViewport: row.artworkViewport
                showLoadingSkeleton: true
                radius: 5
                source: row.modelData.artwork || ""
                visible: Boolean(row.modelData.artwork)
            }
            Rectangle {
                anchors.fill: parent
                radius: 5
                color: NumaAppearance.surfaceColor
                visible: !row.modelData.artwork
                LucideIcon {
                    anchors.centerIn: parent
                    width: 16
                    height: 16
                    name: "music-2"
                    color: NumaAppearance.mutedColor
                }
            }
        }

        ColumnLayout {
            Layout.fillWidth: true
            spacing: 2
            Text {
                Layout.fillWidth: true
                text: row.modelData.title || ""
                color: NumaAppearance.textColor
                font.family: "Inter"
                font.pixelSize: 13
                font.weight: Font.DemiBold
                elide: Text.ElideRight
            }
            Text {
                Layout.fillWidth: true
                text: row.modelData.subtitle || ""
                color: NumaAppearance.mutedColor
                font.family: "Inter"
                font.pixelSize: 11
                elide: Text.ElideRight
                visible: text.length > 0
            }
        }

        Text {
            text: String(row.modelData.index + 1)
            color: NumaAppearance.mutedColor
            font.family: "Inter"
            font.pixelSize: 11
            font.weight: Font.Medium
        }
    }

    MouseArea {
        id: rowMouse
        anchors.fill: parent
        hoverEnabled: true
        cursorShape: Qt.PointingHandCursor
        onPositionChanged: row.controller.showKeyboardHighlight = false
        onClicked: {
            row.controller.close();
            row.controller.trackSelected(row.modelData.track, row.modelData.index);
        }
    }
}
