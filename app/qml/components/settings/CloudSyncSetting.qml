import QtQuick
import QtQuick.Controls
import QtQuick.Layouts

GridLayout {
    id: root
    readonly property bool signedIn: typeof NumaAccount !== "undefined" && NumaAccount.isSignedIn
    readonly property var sync: typeof NumaSync === "undefined" ? null : NumaSync
    Layout.fillWidth: true
    visible: !!sync
    columns: width >= actions.implicitWidth + columnSpacing + 200 ? 2 : 1
    columnSpacing: 24
    rowSpacing: 8

    Item {
        id: copySlot
        Layout.fillWidth: true
        implicitHeight: copy.implicitHeight

        ColumnLayout {
            id: copy
            width: Math.min(copySlot.width, 420)
            spacing: 6

            Text {
                Layout.fillWidth: true
                text: root.sync ? root.sync.status : ""
                color: NumaAppearance.textColor
                font.family: "Inter"; font.pixelSize: 12
                wrapMode: Text.Wrap
            }
            Text {
                objectName: "syncDescription"
                Layout.fillWidth: true
                text: qsTr("Your NÜMA account saves favorites, artists, albums, playlists, artwork and listening metrics. Audio files stay on each device.")
                color: "#a4aaa1"; font.pixelSize: 11; wrapMode: Text.Wrap
            }
            Text {
                Layout.fillWidth: true
                visible: root.signedIn && Boolean(root.sync?.lastSynced) && !root.sync.canResetMetrics
                text: qsTr("The sync service does not support resetting listening stats yet.")
                color: NumaAppearance.mutedColor
                font.pixelSize: 11
                wrapMode: Text.Wrap
            }
        }
    }
    ColumnLayout {
        id: actions
        Layout.alignment: Qt.AlignRight | Qt.AlignVCenter
        spacing: 14

        RowLayout {
            Layout.alignment: Qt.AlignRight
            BusyIndicator { running: root.sync ? root.sync.busy : false; visible: running; implicitWidth: 24; implicitHeight: 24 }
            SettingsButton {
                prominent: true
                objectName: "syncLibraryNow"
                text: root.sync && root.sync.busy ? qsTr("Syncing…") : qsTr("Sync now")
                enabled: root.signedIn && root.sync && !root.sync.busy
                opacity: enabled ? 1 : 0.45
                onClicked: root.sync.syncNow()
            }
        }

        SettingsButton {
            objectName: "resetListeningStats"
            Layout.alignment: Qt.AlignRight
            text: root.signedIn && root.sync?.metricsResetPending
                ? qsTr("Stats reset pending…") : qsTr("Reset listening stats")
            enabled: root.signedIn && !!root.sync?.canResetMetrics && !root.sync.metricsResetPending
            opacity: enabled ? 1 : 0.45
            onClicked: {
                resetWarning.accountId = NumaAccount.userId;
                resetWarning.open();
            }
        }
    }

    ConfirmDialog {
        id: resetWarning
        objectName: "resetListeningStatsConfirmation"
        opener: root
        property string accountId: ""
        title: qsTr("Reset listening stats?")
        message: qsTr("This clears play counts, listening time and rankings on all devices using this NÜMA account. Your library and downloads are kept.")
        confirmText: qsTr("Reset stats")
        destructive: true
        onAccepted: if (root.signedIn && accountId === NumaAccount.userId) root.sync.resetMetrics()
    }
}
