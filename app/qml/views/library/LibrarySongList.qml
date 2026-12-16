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

pragma ComponentBehavior: Bound

import "../../components"
import "../../components/detail"
import QtQuick

// Saved songs as a sortable table inside a translucent panel.
Item {
    id: root
    property alias navigationScroll: list

    property var tracks: []
    property bool loading: false
    property string sortKey
    property bool sortDescending: false
    property string emptyText
    property color emptyColor: "#a4adb1"

    signal trackRequested(var track, int index)
    signal sortRequested(string key, bool descending)
    signal albumRequested(var album)
    signal artistRequested(var artist)
    signal playlistRequested(var playlist)

    function positionViewAtBeginning() {
        list.positionViewAtBeginning();
    }

    // Same recipe as the settings panels, so every glass surface agrees.
    RoundedSurfaceFrame {
        anchors.fill: parent
        radius: 16
        fillColor: "#0affffff"
    }

    CollectionTrackHeader {
        id: head
        x: 8
        y: 4
        width: parent.width - 16
        showArtwork: true
        showAlbum: true
        activeColor: NumaAppearance.textColor
        sortable: true
        sortKey: root.sortKey
        sortDescending: root.sortDescending
        onSortRequested: function(key, descending) { root.sortRequested(key, descending); }
    }

    DetailListView {
        id: list
        anchors.left: parent.left
        anchors.right: parent.right
        anchors.top: head.bottom
        anchors.bottom: parent.bottom
        anchors.leftMargin: 8
        anchors.rightMargin: 8
        cacheBuffer: 400
        model: root.tracks

        delegate: CollectionTrackRow {
            artworkViewport: list
            id: row

            required property var modelData
            required property int index

            width: list.width
            track: modelData
            trackIndex: index
            showArtwork: true
            showAlbum: true
            accentColor: NumaAppearance.textColor
            accentSoftColor: NumaAppearance.textColor
            onClicked: root.trackRequested(row.modelData, row.index)
            onAlbumRequested: function(album) { root.albumRequested(album); }
            onArtistRequested: function(artist) { root.artistRequested(artist); }
            onPlaylistRequested: function(playlist) { root.playlistRequested(playlist); }
        }
    }

    LoadingSkeleton {
        x: list.x
        y: list.y
        width: list.width
        loading: root.loading && root.tracks.length === 0
        immediate: true
        trackRows: true
        showAlbum: true
        trackRowCount: Math.min(list.count || Infinity, Math.ceil(list.height / 60))
    }

    Text {
        anchors.centerIn: parent
        width: Math.min(parent.width - 48, 440)
        visible: root.tracks.length === 0 && !root.loading
        text: root.emptyText
        color: root.emptyColor
        font.family: "Inter"
        font.pixelSize: 13
        horizontalAlignment: Text.AlignHCenter
        wrapMode: Text.Wrap
    }
}
