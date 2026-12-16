/* Copyright (C) 2026 SFG545. SPDX-License-Identifier: AGPL-3.0-or-later */

import QtQuick
import QtQuick.Controls
import QtQuick.Layouts
import QtQuick.Window
import Numa
import "home"

Item {
    id: root

    required property var downloads
    property color accent: NumaAppearance.accentColor
    property color ink: "#0b0d0a"
    property Item contentBackdrop: null
    width: 48
    height: 48
    visible: downloads.pending > 0
    onVisibleChanged: if (!visible) panel.close()

    component DownloadActionBackground: Rectangle {
        required property Button control
        radius: 8
        color: {
            if (!control.down && !control.hovered && !control.visualFocus)
                return "transparent";
            if (NumaAppearance.rosePine)
                return NumaAppearance.highlightColor;
            return control.down ? "#26ffffff" : "#1affffff";
        }
    }

    ListModel { id: songs }

    function refreshSongs() {
        if (!panel.visible)
            return;
        const pending = downloads.pendingTracks;
        for (let i = 0; i < pending.length; i++) {
            const row = pending[i];
            const track = row.track;
            let existing = i;
            while (existing < songs.count && songs.get(existing).trackId !== track.id)
                existing++;
            const values = {
                trackId: track.id, title: track.title || "",
                artwork: track.thumbnail || track.artworkUrl || track.coverUrl || "",
                queued: row.queued, fraction: Math.max(0, Math.min(1, row.progress))
            };
            if (existing >= songs.count)
                songs.insert(i, values);
            else {
                if (existing !== i) songs.move(existing, i, 1);
                songs.set(i, values);
            }
        }
        if (songs.count > pending.length)
            songs.remove(pending.length, songs.count - pending.length);
    }

    Connections {
        target: root.downloads
        function onActivityChanged() { if (panel.visible) Qt.callLater(root.refreshSongs); }
    }

    Button {
        id: toggle
        anchors.fill: parent
        Accessible.name: qsTr("Downloads")
        onClicked: panel.visible ? panel.close() : panel.open()
        background: Loader {
            sourceComponent: NumaAppearance.rosePine ? themedButton : crystalButton
        }
        contentItem: Item {
            LucideIcon { anchors.centerIn: parent; width: 24; height: 24; name: "cloud-download-filled" }
        }
    }

    Popup {
        id: panel
        objectName: "downloadProgressPopup"
        x: -width - 8
        y: (root.height - height) / 2
        width: Math.min(288, Math.max(156, (root.Window.window?.width ?? 360) - 76))
        padding: 14
        focus: true
        closePolicy: Popup.CloseOnEscape | Popup.CloseOnPressOutsideParent
        onAboutToShow: Qt.callLater(root.refreshSongs)
        onClosed: songs.clear()
        background: Loader {
            sourceComponent: NumaAppearance.rosePine ? themedPanel : crystalPanel
        }
        contentItem: ColumnLayout {
            spacing: 8

            RowLayout {
                Layout.fillWidth: true
                spacing: 6
                Button {
                    id: pause
                    objectName: "downloadPauseAction"
                    Layout.preferredHeight: 48
                    flat: true
                    hoverEnabled: true
                    text: root.downloads.paused ? qsTr("Resume") : qsTr("Pause")
                    onClicked: root.downloads.setPaused(!root.downloads.paused)
                    background: DownloadActionBackground { control: pause }
                    contentItem: RowLayout {
                        spacing: 5
                        LucideIcon {
                            name: root.downloads.paused ? "play" : "pause"
                            color: root.accent
                            implicitWidth: 16
                            implicitHeight: 16
                        }
                        Text { text: pause.text; color: NumaAppearance.textColor; font.pixelSize: 13 }
                    }
                }
                Item { Layout.fillWidth: true }
                Button {
                    id: stop
                    objectName: "downloadStopAction"
                    Layout.preferredHeight: 48
                    flat: true
                    hoverEnabled: true
                    text: qsTr("Stop")
                    onClicked: root.downloads.cancelPending()
                    background: DownloadActionBackground { control: stop }
                    contentItem: RowLayout {
                        spacing: 5
                        Rectangle { implicitWidth: 10; implicitHeight: 10; radius: 1.5; color: root.accent }
                        Text { text: stop.text; color: NumaAppearance.textColor; font.pixelSize: 13 }
                    }
                }
            }

            ListView {
                objectName: "downloadProgressSongs"
                Layout.fillWidth: true
                Layout.preferredHeight: Math.min(Math.max(0, songs.count * 46 - spacing), 276,
                    Math.max(42, (root.Window.window?.height ?? 480) - 104))
                model: songs
                spacing: 10
                clip: true
                boundsBehavior: Flickable.StopAtBounds
                ScrollBar.vertical: ScrollBar {
                    policy: ScrollBar.AsNeeded
                    width: 4
                    padding: 0
                    minimumSize: 0.12
                    contentItem: Rectangle { radius: 2; color: root.accent }
                }
                delegate: RowLayout {
                    id: row
                    required property string title
                    required property string artwork
                    required property bool queued
                    required property real fraction
                    readonly property real itemHeight: 36
                    width: ListView.view.width - (ListView.view.contentHeight > ListView.view.height ? 8 : 0)
                    height: itemHeight
                    spacing: 10

                    RoundedArtwork {
                        Layout.preferredWidth: row.itemHeight
                        Layout.preferredHeight: row.itemHeight
                        radius: 10
                        source: row.artwork
                    }
                    ArtworkPalette { id: palette; source: row.queued ? "" : row.artwork }
                    ColumnLayout {
                        Layout.fillWidth: true
                        spacing: 2
                        Text {
                            Layout.fillWidth: true
                            text: row.title
                            elide: Text.ElideRight
                            color: NumaAppearance.textColor
                            font.pixelSize: 14
                        }
                        Text {
                            Layout.fillWidth: true
                            visible: text.length > 0
                            text: row.queued ? (root.downloads.paused ? qsTr("Paused") : qsTr("Queued"))
                                             : row.fraction > 0 ? Math.round(row.fraction * 100) + "%" : ""
                            color: NumaAppearance.mutedColor
                            font.pixelSize: 12
                        }
                        Rectangle {
                            id: bar
                            Layout.fillWidth: true
                            Layout.preferredHeight: 3
                            visible: !row.queued
                            radius: 1.5
                            readonly property color accent: {
                                const value = palette.palette.accent;
                                return palette.ready && value && value.length >= 3
                                    ? Qt.rgba(value[0] / 255, value[1] / 255, value[2] / 255, 1)
                                    : root.accent;
                            }
                            color: Qt.rgba(accent.r, accent.g, accent.b, 0.24)
                            Rectangle {
                                width: parent.width * row.fraction
                                height: parent.height
                                radius: parent.radius
                                color: bar.accent
                            }
                        }
                    }
                }
            }
        }
    }

    Component {
        id: crystalButton
        PlayerGlassSurface {
            backdrop: root.contentBackdrop
            backdropLive: visible && !NumaWindowState.backgroundIdle
            accent: root.accent
            ink: root.ink
            radius: 14
        }
    }
    Component {
        id: crystalPanel
        PlayerGlassSurface {
            backdrop: root.contentBackdrop
            backdropLive: panel.visible && !NumaWindowState.backgroundIdle
            accent: root.accent
            ink: root.ink
            radius: 20
        }
    }
    Component {
        id: themedButton
        PopupBloomSurface {
            backdrop: root.contentBackdrop
            radius: 14
            neutral: false
            accentColor: root.accent
            performanceColor: toggle.hovered || panel.visible ? NumaAppearance.overlayColor : NumaAppearance.surfaceColor
            outlineWidth: NumaAppearance.borderWidth
        }
    }
    Component {
        id: themedPanel
        PopupBloomSurface {
            radius: 20
            neutral: false
            accentColor: root.accent
            performanceColor: NumaAppearance.overlayColor
            outlineWidth: NumaAppearance.borderWidth
        }
    }
}
