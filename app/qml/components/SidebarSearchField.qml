// SPDX-License-Identifier: AGPL-3.0-or-later
pragma ComponentBehavior: Bound

import Numa
import QtQuick
import QtQuick.Controls
import QtQuick.Layouts

RoundedSurfaceFrame {
    id: root

    property alias placeholderText: search.placeholderText
    property alias text: search.text
    signal edited(string value)
    signal accepted()

    function focusSearch() { search.forceActiveFocus(); }

    Layout.fillWidth: true
    Layout.leftMargin: 20
    Layout.rightMargin: 16
    Layout.preferredHeight: 40
    radius: 10
    fillColor: NumaAppearance.rosePine
        ? (search.activeFocus ? NumaAppearance.highlightColor : NumaAppearance.overlayColor)
        : (search.activeFocus ? "#1affffff" : "#10ffffff")
    border.color: search.activeFocus || clearButton.visualFocus ? NumaAppearance.accentColor : outlineColor
    Behavior on fillColor { ColorAnimation { duration: Motion.fast } }
    Behavior on border.color { ColorAnimation { duration: Motion.fast } }

    LucideIcon {
        x: 13
        anchors.verticalCenter: parent.verticalCenter
        width: 15
        height: 15
        name: "search"
        color: NumaAppearance.mutedColor
    }

    TextField {
        id: search
        objectName: "sidebarSearchInput"
        anchors.fill: parent
        leftPadding: 38
        rightPadding: clearButton.visible ? 36 : 10
        placeholderTextColor: NumaAppearance.mutedColor
        color: NumaAppearance.textColor
        font.family: "Inter"
        font.pixelSize: 13
        background: Item {}
        Accessible.name: placeholderText
        onTextEdited: root.edited(text)
        onAccepted: root.accepted()
    }

    Button {
        id: clearButton
        objectName: "sidebarSearchClear"
        anchors.right: parent.right
        anchors.verticalCenter: parent.verticalCenter
        anchors.rightMargin: 5
        width: 28
        height: 28
        visible: search.text.length > 0
        hoverEnabled: true
        Accessible.name: qsTr("Clear search")
        onClicked: {
            search.clear();
            root.edited("");
            root.focusSearch();
        }
        contentItem: LucideIcon {
            name: "x"
            color: NumaAppearance.textColor
        }
        background: Rectangle {
            radius: 8
            color: NumaAppearance.rosePine && (clearButton.down || clearButton.hovered || clearButton.visualFocus)
                ? NumaAppearance.surfaceColor : clearButton.down ? "#30ffffff"
                : clearButton.hovered || clearButton.visualFocus ? "#20ffffff" : "transparent"
        }
    }
}
