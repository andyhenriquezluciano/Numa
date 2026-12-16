// SPDX-License-Identifier: AGPL-3.0-or-later

pragma ComponentBehavior: Bound

import Numa
import QtQuick

Loader {
    id: root

    property bool loading: false
    property bool lyrics: false
    property bool trackRows: false
    property bool showAlbum: false
    property bool immediate: false
    property int trackRowCount: 3
    property bool artwork: false
    property real artworkRadius: 10
    property real artworkBottomRadius: artworkRadius
    property string cardPresentation: ""
    property real cardWidth: 158
    property real cardHeight: 210
    property real cardColumnStep: cardWidth + 14
    property int cardRows: 1
    property int cardColumns: Math.ceil(width / Math.max(1, cardColumnStep))
    property int cardCount: cardColumns * cardRows
    property bool cardsByRow: false
    property real pageHeight: 0
    property int lyricPixelSize: 21
    readonly property color ink: NumaAppearance.textColor
    readonly property color fill: Qt.rgba(ink.r, ink.g, ink.b, NumaAppearance.rosePine ? 0.12 : 0.13)
    readonly property color detailFill: Qt.rgba(ink.r, ink.g, ink.b, NumaAppearance.rosePine ? 0.19 : 0.20)
    readonly property real contentHeight: cardPresentation ? cardHeight * cardRows
        : trackRows ? trackRowCount * 60 : lyrics ? pageHeight : 126
    property bool delayed: false

    active: loading && visible && (lyrics || immediate || delayed)
    height: active ? contentHeight : 0
    onLoadingChanged: delayed = false
    onVisibleChanged: if (!visible) delayed = false

    Timer {
        interval: 300
        running: root.loading && root.visible && !root.lyrics && !root.immediate && !root.delayed
        onTriggered: root.delayed = true
    }

    sourceComponent: artwork ? artworkLayout : cardPresentation ? cardLayout
        : lyrics ? lyricLayout : trackRows ? trackLayout : textLayout

    Component {
        id: artworkLayout
        Rectangle {
            radius: root.artworkRadius
            bottomLeftRadius: root.artworkBottomRadius
            bottomRightRadius: root.artworkBottomRadius
            antialiasing: true
            color: root.fill
        }
    }

    Component {
        id: cardLayout
        Item {
            clip: true

            Repeater {
                model: Math.max(0, Math.min(root.cardCount, root.cardColumns * root.cardRows))
                Item {
                    id: card
                    required property int index
                    objectName: "skeletonMediaCard"
                    readonly property bool song: root.cardPresentation === "songlist"
                    readonly property bool compact: root.cardPresentation === "compact"
                    readonly property bool landscape: root.cardPresentation === "landscape" || root.cardPresentation === "editorial"
                    readonly property bool rowCard: song || compact
                    x: (root.cardsByRow ? index % root.cardColumns : Math.floor(index / root.cardRows)) * root.cardColumnStep
                    y: (root.cardsByRow ? Math.floor(index / root.cardColumns) : index % root.cardRows) * root.cardHeight
                    width: root.cardWidth
                    height: root.cardHeight

                    Rectangle {
                        id: cover
                        x: card.song ? 4 : 0
                        y: card.song ? 8 : 0
                        width: card.song ? 44 : card.compact ? 64 : card.width
                        height: card.rowCard ? width : card.landscape ? card.height - 18
                            : root.cardPresentation === "video" ? Math.round(width * 9 / 16)
                            : root.cardPresentation === "playlist" ? 190 : width
                        radius: card.song ? 4 : root.cardPresentation === "artist" ? width / 2
                            : root.cardPresentation === "playlist" ? 16 : 10
                        color: root.fill
                    }
                    Column {
                        x: card.rowCard ? cover.x + cover.width + 12 : 0
                        y: card.song ? 20 : card.compact ? 16 : cover.height + 10
                        width: Math.max(0, card.width - x - 12)
                        spacing: 7
                        visible: !card.landscape
                        Rectangle {
                            width: card.song ? Math.min(parent.width * 0.76, 112 + (card.index % 4) * 24) : parent.width * 0.76
                            height: 10; radius: 4; color: root.detailFill
                        }
                        Rectangle {
                            width: card.song ? Math.min(parent.width * 0.52, 66 + (card.index % 3) * 17) : parent.width * 0.52
                            height: 7; radius: 3; color: root.fill
                        }
                    }
                }
            }
        }
    }

    Component {
        id: lyricLayout
        Item {
            id: page
            clip: true
            readonly property real rowHeight: Math.ceil(root.lyricPixelSize * 1.2) + 22
            readonly property var widths: [0.75, 0.92, 0.66, 0.83, 0.54]
            Repeater {
                model: Math.ceil(root.pageHeight * 0.66 / page.rowHeight)
                Rectangle {
                    required property int index
                    objectName: "skeletonLyricLine"
                    x: 0
                    y: root.pageHeight * 0.34 + index * page.rowHeight + 11 + root.lyricPixelSize * 0.19
                    width: root.width * page.widths[index % page.widths.length]
                    height: root.lyricPixelSize * 0.62
                    radius: 5
                    color: index === 0 ? root.detailFill : root.fill
                }
            }
        }
    }

    Component {
        id: trackLayout

        Column {
            Repeater {
                model: root.trackRowCount

                Item {
                    id: trackRow
                    objectName: "skeletonTrackRow"
                    required property int index
                    readonly property real titleFraction: [0.58, 0.74, 0.46][index % 3]
                    readonly property real albumWidth: root.showAlbum ? Math.round(width * 0.26) : 0
                    width: root.width
                    height: 60

                    Rectangle {
                        x: 23
                        anchors.verticalCenter: parent.verticalCenter
                        width: 10
                        height: 6
                        radius: 3
                        color: root.fill
                    }

                    Rectangle {
                        objectName: "skeletonTrackArtwork"
                        x: 58
                        anchors.verticalCenter: parent.verticalCenter
                        width: 44
                        height: 44
                        radius: 7
                        color: root.fill
                    }

                    Column {
                        id: titleBlock
                        x: 116
                        width: Math.max(0, trackRow.width - x - 108
                            - (root.showAlbum ? trackRow.albumWidth + 16 : 0))
                        anchors.verticalCenter: parent.verticalCenter
                        spacing: 6

                        Rectangle {
                            width: Math.min(310, titleBlock.width * trackRow.titleFraction)
                            height: 10
                            radius: 4
                            color: root.detailFill
                        }

                        Rectangle {
                            width: Math.min(180, titleBlock.width * trackRow.titleFraction * 0.59)
                            height: 7
                            radius: 3
                            color: root.fill
                        }
                    }

                    Rectangle {
                        x: trackRow.width - 108 - trackRow.albumWidth
                        anchors.verticalCenter: parent.verticalCenter
                        visible: root.showAlbum
                        width: Math.min(132, trackRow.albumWidth * 0.55)
                        height: 7
                        radius: 3
                        color: root.fill
                    }

                    Rectangle {
                        x: trackRow.width - 68
                        anchors.verticalCenter: parent.verticalCenter
                        width: 24
                        height: 7
                        radius: 3
                        color: root.fill
                    }
                }
            }
        }
    }

    Component {
        id: textLayout

        Column {
            spacing: 9

            Repeater {
                model: [0.60, 0.76, 0.50]

                Rectangle {
                    id: bar
                    required property real modelData
                    width: root.width
                    height: 36
                    radius: 9
                    color: root.fill

                    Rectangle {
                        x: 14
                        width: Math.max(0, (bar.width - 28) * bar.modelData)
                        height: 8
                        anchors.verticalCenter: parent.verticalCenter
                        radius: 3
                        color: root.detailFill
                    }
                }
            }
        }
    }
}
