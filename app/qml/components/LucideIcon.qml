/* Lucide icon wrapper. See assets/lucide/LICENSE.txt. */

import QtQuick
import QtQuick.Controls.impl as ControlsImpl

Item {
    id: root

    property string name: ""
    property color color: NumaAppearance.textColor

    implicitWidth: 20
    implicitHeight: 20

    // Tint the SVG once at its target size, including on the software backend.
    ControlsImpl.IconImage {
        anchors.fill: parent
        source: root.name ? ("../assets/lucide/" + root.name + ".svg") : ""
        sourceSize: Qt.size(root.width, root.height)
        // IconImage treats a transparent tint as a request for the original SVG.
        color: Qt.rgba(root.color.r, root.color.g, root.color.b, 1)
        opacity: root.color.a
        fillMode: Image.PreserveAspectFit
        smooth: true
        mipmap: true
    }
}
