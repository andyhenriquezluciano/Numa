/*
 * Copyright (C) 2026 SFG545
 *
 * This file is part of Numa.
 *
 * Numa is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free
 * Software Foundation, either version 3 of the License, or (at your option) any
 * later version.
 *
 * Numa is distributed in the hope that it will be useful, but WITHOUT ANY
 * WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A
 * PARTICULAR PURPOSE. See the GNU Affero General Public License for more
 * details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with Numa. If not, see <https://www.gnu.org/licenses/>.
 */

import QtQuick
import QtQuick.Controls
import QtQuick.Window
import ".."

// Shared modal for settings explanations and confirmations.
Popup {
    id: root

    property string title
    property string message
    property string confirmText: qsTr("Confirm")
    property bool destructive: false
    property bool informational: false
    property Item opener

    signal accepted

    parent: Overlay.overlay
    anchors.centerIn: parent
    width: Math.min(460, parent.width - 48)
    padding: 24
    modal: true
    focus: true
    closePolicy: Popup.CloseOnEscape | Popup.CloseOnPressOutside

    Overlay.modal: Rectangle {
        color: "#18000000"
    }

    enter: Transition {
        NumberAnimation { property: "opacity"; from: 0.0; to: 1.0; duration: 160; easing.type: Easing.OutCubic }
    }

    exit: Transition {
        NumberAnimation { property: "opacity"; from: 1.0; to: 0.0; duration: 120; easing.type: Easing.InCubic }
    }

    background: PopupBloomSurface {
        id: surface
        radius: 20
        backdrop: {
            const overlay = root.parent;
            if (!overlay)
                return surface.sceneBackdrop;
            let layer = root.opener;
            while (layer && layer.parent !== overlay)
                layer = layer.parent;
            const underlyingPopup = layer ?? surface.backdropBehind(overlay, surface.parent, surface.sceneBackdrop);
            return underlyingPopup?.contentItem ?? underlyingPopup;
        }
        readonly property color playbackAccent: surface.Window.window?.playbackAccentColor ?? NumaAppearance.accentColor
        backdropOpacity: 0.76
        backdropBlurRadius: 24
        refractionEnabled: false
        neutralTintColor: {
            const brightest = Math.max(playbackAccent.r, playbackAccent.g, playbackAccent.b);
            return Qt.darker(playbackAccent, Math.max(1, brightest / 0.55));
        }
        tintOpacity: 0.82
    }

    contentItem: ConfirmDialogBody {
        id: dialogBody
        title: root.title
        message: root.message
        confirmText: root.confirmText
        cancelButton.visible: !root.informational
        confirmButton.prominent: root.destructive
        cancelButton.onClicked: root.close()
        confirmButton.onClicked: {
            root.close();
            if (!root.informational)
                root.accepted();
        }
    }

    Binding {
        target: dialogBody.confirmButton
        property: "buttonColor"
        when: root.destructive && !NumaAppearance.performanceMode
        value: {
            const accent = surface.playbackAccent;
            const button = dialogBody.confirmButton;
            return Qt.rgba(accent.r, accent.g, accent.b, button.down ? 0.48 : button.hovered ? 0.38 : 0.26);
        }
    }

    onOpened: (informational ? dialogBody.confirmButton : dialogBody.cancelButton).forceActiveFocus()
}
