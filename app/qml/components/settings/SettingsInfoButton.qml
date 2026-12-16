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
import ".."

Button {
    HandCursor {}
    id: root
    property string heading
    property string message
    implicitWidth: 24
    implicitHeight: 24
    padding: 4
    hoverEnabled: true
    Accessible.name: qsTr("About %1").arg(heading)
    onClicked: information.open()
    contentItem: LucideIcon { name: "info"; color: NumaAppearance.mutedColor }
    background: Rectangle { radius: 12; color: root.hovered ? "#20ffffff" : "transparent" }
    GlassToolTip { control: root; text: root.Accessible.name }
    ConfirmDialog {
        id: information
        objectName: "settingsInformationPopup"
        opener: root
        informational: true
        title: root.heading
        message: root.message
        confirmText: qsTr("Close")
    }
}
