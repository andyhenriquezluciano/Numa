import QtQuick
import QtQuick.Layouts
import ".."

RoundedSurfaceFrame {
    id: root

    property string title: qsTr("Why is this unavailable?")
    property string message
    property color accentColor: NumaAppearance.rosePine ? NumaAppearance.borderColor
        : (root.Window.window?.playbackAccentColor ?? NumaAppearance.accentColor)

    Layout.fillWidth: true
    implicitHeight: content.implicitHeight + 24
    radius: 12
    fillColor: Qt.rgba(accentColor.r, accentColor.g, accentColor.b, 0.09)

    RowLayout {
        id: content
        anchors.fill: parent
        anchors.margins: 12
        spacing: 10

        LucideIcon {
            Layout.preferredWidth: 18
            Layout.preferredHeight: 18
            Layout.alignment: Qt.AlignTop
            name: "info"
            color: root.accentColor
        }

        ColumnLayout {
            Layout.fillWidth: true
            spacing: 3

            Text {
                Layout.fillWidth: true
                text: root.title
                color: NumaAppearance.textColor
                font.family: "Inter"
                font.pixelSize: 13
                font.weight: Font.DemiBold
            }

            Text {
                Layout.fillWidth: true
                text: root.message
                color: NumaAppearance.mutedColor
                font.family: "Inter"
                font.pixelSize: 12
                wrapMode: Text.WordWrap
            }
        }
    }
}
