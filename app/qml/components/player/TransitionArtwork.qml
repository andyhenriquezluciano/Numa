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
import "../home"

// The covers trade places on the audio sample clock, including while paused.
Item {
    id: root
    property url source: ""
    property url incomingSource: ""
    property var track: null
    property var incomingTrack: null
    signal artworkUnavailable()
    property real radius: 10
    property bool showLoadingSkeleton: false
    property bool transitioning: false
    property real progress: 0
    property bool motionEnabled: true
    property bool motionCoverVisible: false
    // Cloudy dissolve for the fullscreen cover. Sliding a 500px cover sideways looks like a bug.
    property bool dissolve: false
    // Fresh blob layout per mix so no two handoffs look rehearsed.
    property real seed: 0
    onTransitioningChanged: if (transitioning) seed = Math.random() * 64
    readonly property real p: Math.max(0, Math.min(1, progress))
    readonly property real handoff: Math.max(0, Math.min(1, (p - 0.28) / 0.5))
    readonly property real eased: handoff * handoff * (3 - 2 * handoff)
    readonly property bool canRevealIncoming: transitioning && incomingArt.hasImage

    function covers(item) {
        return item ? [item.thumbnail, item.artworkUrl, item.coverUrl, item.heroThumbnail, item.recoveredThumbnail]
                    .filter(value => !!value) : [];
    }

    RoundedArtwork {
        id: outgoingArt
        anchors.fill: parent
        source: root.source.toString() || root.covers(root.track)[0] || ""
        fallbackSources: root.covers(root.track)
        showLoadingSkeleton: root.showLoadingSkeleton
        onLoadFailed: root.artworkUnavailable()
        radius: root.radius
        opacity: root.motionCoverVisible && !root.transitioning ? 0
                 : root.canRevealIncoming && !root.dissolve ? 1 - root.eased : 1
        scale: root.canRevealIncoming && root.motionEnabled && !root.dissolve ? 1 - 0.16 * root.eased : 1
        transform: Translate { x: root.canRevealIncoming && root.motionEnabled && !root.dissolve ? -root.width * 0.12 * root.eased : 0 }
    }
    RoundedArtwork {
        id: incomingArt
        anchors.fill: parent
        source: root.incomingSource.toString() || root.covers(root.incomingTrack)[0] || ""
        fallbackSources: root.covers(root.incomingTrack)
        radius: root.radius
        visible: root.canRevealIncoming
        opacity: root.dissolve ? 1 : root.eased
        scale: root.motionEnabled && !root.dissolve ? 0.86 + 0.14 * root.eased : 1
        transform: Translate { x: root.motionEnabled && !root.dissolve ? root.width * 0.22 * (1 - root.eased) : 0 }
    }
    // Both covers render offscreen and the shader bleeds the new one through in blobs.
    Loader {
        anchors.fill: parent
        active: root.dissolve && root.canRevealIncoming
        sourceComponent: ShaderEffect {
            property var outgoing: ShaderEffectSource { sourceItem: outgoingArt; hideSource: true }
            property var incoming: ShaderEffectSource { sourceItem: incomingArt; hideSource: true }
            property real progress: root.eased
            property real seed: root.seed
            fragmentShader: "qrc:/shaders/artwork_dissolve.frag.qsb"
        }
    }
}
