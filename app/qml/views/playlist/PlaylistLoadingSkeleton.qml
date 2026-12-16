// SPDX-License-Identifier: AGPL-3.0-or-later

import QtQuick
import "../../components"

Item {
    id: page
    property real bottomInset: 0
    clip: true

    // Match the stacked and side-by-side layouts in PlaylistView.
    readonly property bool compact: width < 760
    readonly property int pageInset: width < 600 ? 14 : 24
    readonly property int sideWidth: 300
    readonly property real coverSize: compact ? Math.min(side.width, 240) : side.width - 16

    component Block: Rectangle {
        radius: 5
        color: tracks.fill
    }

    Column {
        id: side
        x: page.pageInset
        y: page.compact ? 14 : 28
        width: page.compact ? page.width - 2 * page.pageInset : page.sideWidth
        spacing: 14

        Block { width: 108; height: 34; radius: 10 }
        Column {
            width: parent.width
            Block {
                objectName: "playlistSkeletonCover"
                x: (parent.width - width) / 2
                width: page.coverSize
                height: width
                radius: 20
            }
            Item { width: 1; height: 22 }
            Block { width: parent.width * 0.74; height: 28; color: tracks.detailFill }
            Item { width: 1; height: 10 }
            Block { width: parent.width * 0.37; height: 14 }
            Item { width: 1; height: 4 }
            Block { width: parent.width * 0.45; height: 12 }
            Item { width: 1; height: 20 }
            Row {
                spacing: 6
                Block { width: 92; height: 40; radius: 10 }
                Repeater {
                    model: 3
                    Block { width: 36; height: 40; radius: 10 }
                }
            }
        }
    }

    Column {
        x: page.compact ? page.pageInset : page.pageInset + page.sideWidth + 40
        y: page.compact ? side.y + side.height + 14 : 14
        width: Math.max(0, page.width - x - page.pageInset - 18)
        spacing: 6

        Item {
            width: parent.width
            height: 40
            Block { x: 23; anchors.verticalCenter: parent.verticalCenter; width: 10; height: 8 }
            Block { x: 116; anchors.verticalCenter: parent.verticalCenter; width: 44; height: 8 }
            Block {
                x: parent.width - 108 - Math.round(parent.width * 0.26)
                anchors.verticalCenter: parent.verticalCenter
                width: 44
                height: 8
                visible: tracks.showAlbum
            }
            Block { x: parent.width - 68; anchors.verticalCenter: parent.verticalCenter; width: 18; height: 8 }
            Block { x: parent.width - 33; anchors.verticalCenter: parent.verticalCenter; width: 14; height: 12 }
        }

        LoadingSkeleton {
            id: tracks
            objectName: "playlistSkeletonTracks"
            width: parent.width
            loading: true
            immediate: true
            trackRows: true
            showAlbum: !page.compact && width + 18 >= 580
            trackRowCount: Math.max(0, Math.ceil((page.height - page.bottomInset - parent.y - y) / 60))
        }
    }
}
