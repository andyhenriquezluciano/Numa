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

import ".."
import QtQuick
import QtQuick.Effects

// Synced lyrics for the playing track, with per-word fill when the provider has timings.
Item {
    id: root

    readonly property color lyricColor: NumaAppearance.rosePine ? NumaAppearance.accentColor : accentColor
    property color accentColor: NumaAppearance.textColor
    property color primaryText: NumaAppearance.textColor
    property color mutedText: "#858a82"
    property bool running: visible
    readonly property bool tracking: running && !NumaWindowState.idle

    readonly property var lines: NumaLyrics.lines || []
    readonly property bool synced: NumaLyrics.mode === "synced"
    readonly property var cueStarts: synced ? lines.map(line => highlightStart(line)) : []
    readonly property bool orderedCues: cueStarts.every((start, i) => i === 0 || cueStarts[i - 1] <= start)
    property int pixelSize: 21
    // A line stays lit until the next one starts; providers often end lines before the last word trails off.
    readonly property int currentIndex: synced && NumaLyrics.status === "ready" ? highlightIndex(wordClock) : -1
    readonly property int pauseIndex: synced ? pauseAt(currentIndex, wordClock) : -2
    // Match Android's visual lead without changing click-to-seek timestamps.
    readonly property real wordClock: Math.max(0, clock + (NumaPlayback.playing ? 0.09 : 0))
    readonly property color fillColor: Qt.rgba(accentColor.r * 0.4 + primaryText.r * 0.6,
                                               accentColor.g * 0.4 + primaryText.g * 0.6,
                                               accentColor.b * 0.4 + primaryText.b * 0.6, 1)

    // Player position only ticks every few frames; this clock fills the gaps so wipes glide.
    property real clock: 0
    // Follows the incoming song once the fullscreen view swaps to it mid-mix.
    property bool incoming: false
    readonly property real reported: incoming ? NumaPlayback.transitionPosition : NumaPlayback.audiblePosition
    property bool following: true

    function tint(color, alpha) {
        return Qt.rgba(color.r, color.g, color.b, alpha);
    }

    function highlightStart(line) {
        let start = line.startTime ?? Infinity;
        for (const word of line.words || [])
            start = Math.min(start, word.startTime ?? Infinity);
        return start;
    }

    function highlightIndex(time) {
        if (!orderedCues) {
            for (let i = cueStarts.length - 1; i >= 0; --i) {
                if (cueStarts[i] <= time)
                    return i;
            }
            return -1;
        }
        let low = 0;
        let high = cueStarts.length;
        while (low < high) {
            const mid = (low + high) >>> 1;
            if (cueStarts[mid] <= time)
                low = mid + 1;
            else
                high = mid;
        }
        return low - 1;
    }

    // Instrumental gap after a line, or null. -1 stands for the intro before the first line.
    function pauseWindow(index) {
        const nextStart = cueStarts[index + 1];
        if (!Number.isFinite(nextStart))
            return null;
        if (index < 0)
            return nextStart >= 7 ? { start: 0.5, end: nextStart } : null;
        const line = lines[index];
        const start = cueStarts[index];
        if (!Number.isFinite(start) || nextStart - start < 7)
            return null;
        const words = line.words || [];
        let end = Number(line.endTime || 0);
        if (!(end > start) && words.length)
            end = Number(words[words.length - 1].endTime || 0);
        const accurate = end > start;
        const pauseStart = (accurate ? end : start) + (accurate ? 0.4 : 2.4);
        return pauseStart < nextStart ? { start: pauseStart, end: nextStart } : null;
    }

    function pauseAt(index, time) {
        const window = pauseWindow(index);
        return window && time >= window.start && time < window.end ? index : -2;
    }

    // Untyped on purpose: compiled bindings over C++ lists have bitten qmlcachegen before.
    function translationAt(index) {
        const list = NumaTranslation.lines;
        return list && list.length === lines.length ? String(list[index] || "") : "";
    }

    function sourceLabel(source) {
        switch (source) {
        case "amlyrics": return "am-lyrics";
        case "lrclib": return "LRCLIB";
        case "youtube": return "YouTube Music";
        default: return source;
        }
    }

    function scrollToCurrent(animated) {
        if (!following || !synced)
            return;
        const target = pauseIndex === -1 ? introPause
                     : repeater.itemAt(Math.max(0, pauseIndex >= 0 ? pauseIndex : currentIndex));
        if (!target)
            return;
        // Pause dots sit at the bottom of their line; centre on them, not the lyric above.
        const anchorY = pauseIndex >= 0 ? target.y + target.height - 20 : target.y + target.height / 2;
        const maxY = Math.max(0, flick.contentHeight - flick.height);
        const y = Math.max(0, Math.min(maxY, anchorY - flick.height / 2));
        scroll.stop();
        if (animated && !fresh) {
            scroll.to = y;
            scroll.start();
        } else {
            flick.contentY = y;
        }
    }

    onIncomingChanged: {
        NumaLyrics.followIncoming = incoming;
        resync();
    }
    Component.onDestruction: if (incoming) NumaLyrics.followIncoming = false

    function resync() {
        clock = reported;
        following = true;
        Qt.callLater(scrollToCurrent, false);
    }

    // Lines load asynchronously; the view stays hidden until every one is laid out
    // and scrolled to, so it never opens at the top and then lurches.
    property bool built: true
    // Late layout shifts right after a rebuild snap instead of gliding.
    property bool fresh: false
    function checkBuilt() {
        for (let i = 0; i < repeater.count; ++i) {
            const item = repeater.itemAt(i);
            if (!item || item.status !== Loader.Ready)
                return;
        }
        if (!built)
            settle.restart();
    }

    // Positioners lay out on the next polish; give them a couple of frames.
    Timer {
        id: settle
        interval: 80
        onTriggered: {
            root.scrollToCurrent(false);
            root.built = true;
            root.fresh = true;
            freshTimer.restart();
        }
    }

    Timer {
        id: freshTimer
        interval: 700
        onTriggered: root.fresh = false
    }

    onReportedChanged: {
        if (!tracking)
            return;
        // Snap on seeks and pauses; otherwise ease toward the player so ticks never cause visible jumps.
        if (!NumaPlayback.playing || Math.abs(reported - clock) > 0.35)
            clock = reported;
        else
            clock += (reported - clock) * 0.25;
    }
    onTrackingChanged: {
        if (tracking) {
            clock = reported;
            Qt.callLater(scrollToCurrent, false);
        }
    }
    onCurrentIndexChanged: scrollToCurrent(true)
    onPauseIndexChanged: Qt.callLater(scrollToCurrent, true)
    onLinesChanged: {
        built = false;
        settle.stop();
        resync();
        Qt.callLater(checkBuilt);
    }
    onVisibleChanged: if (visible) resync()
    onHeightChanged: Qt.callLater(scrollToCurrent, false)

    FrameAnimation {
        running: root.tracking && root.synced && NumaPlayback.playing
        onTriggered: root.clock = Math.min(root.clock + frameTime, root.reported + 0.10)
    }

    // Give the reader a few seconds after a manual scroll before snapping back.
    Timer {
        id: resumeFollow
        interval: 3000
        onTriggered: {
            root.following = true;
            root.scrollToCurrent(true);
        }
    }

    FontMetrics {
        id: mainMetrics
        font.family: "Inter"
        font.pixelSize: root.pixelSize
        font.weight: Font.Bold
        font.letterSpacing: -0.4
    }

    FontMetrics {
        id: adlibMetrics
        font.family: "Inter"
        font.pixelSize: Math.round(root.pixelSize * 0.68)
        font.weight: Font.Medium
        font.letterSpacing: -0.4
    }

    // Top and bottom fade, so lines dissolve into the glass instead of hitting a hard edge.
    Item {
        id: edgeMask
        anchors.fill: flick
        visible: false
        layer.enabled: true

        Rectangle {
            anchors.fill: parent
            gradient: Gradient {
                GradientStop { position: 0; color: "transparent" }
                GradientStop { position: 0.12; color: "white" }
                GradientStop { position: 0.86; color: "white" }
                GradientStop { position: 1; color: "transparent" }
            }
        }
    }

    Flickable {
        id: flick
        anchors.fill: parent
        visible: NumaLyrics.status === "ready"
        opacity: root.built ? 1 : 0
        Behavior on opacity { enabled: root.built; NumberAnimation { duration: 220 } }
        contentWidth: width
        contentHeight: column.implicitHeight
        clip: true
        boundsBehavior: Flickable.StopAtBounds
        layer.enabled: true
        layer.effect: MultiEffect {
            maskEnabled: true
            maskSource: edgeMask
            maskThresholdMin: 0.5
            maskSpreadAtMin: 1
        }

        onMovementStarted: {
            scroll.stop();
            root.following = false;
            resumeFollow.stop();
        }
        onMovementEnded: if (root.synced) resumeFollow.restart()

        NumberAnimation {
            id: scroll
            target: flick
            property: "contentY"
            duration: 650
            easing.type: Easing.OutCubic
        }

        Column {
            id: column
            width: flick.width
            // While hidden, follow the layout as it settles.
            onImplicitHeightChanged: if (!root.built) root.scrollToCurrent(false)
            // Synced lyrics start near the middle so the first line can be centred like the rest.
            topPadding: root.synced ? flick.height * 0.34 : 16
            bottomPadding: root.synced ? flick.height * 0.5 : 24

            Row {
                visible: !root.synced
                spacing: 8
                bottomPadding: 12

                LucideIcon {
                    width: 14
                    height: 14
                    name: "info"
                    color: root.mutedText
                }

                Text {
                    text: qsTr("These lyrics aren't synced to the music.")
                    color: root.mutedText
                    font.family: "Inter"
                    font.pixelSize: 11
                }
            }

            LyricsPauseDots {
                id: introPause
                color: root.fillColor
                running: root.tracking
                x: root.lines.length && root.lines[0].agentLane === "alternate" ? column.width - implicitWidth : 0
                active: root.pauseIndex === -1
            }

            Repeater {
                id: repeater
                model: root.lines

                // Word-timed lyrics run to thousands of items. Building a slice per frame
                // keeps a new song's lyrics from freezing the UI mid-transition.
                delegate: Loader {
                    id: lineLoader
                    required property var modelData
                    required property int index
                    width: column.width
                    asynchronous: true
                    onLoaded: Qt.callLater(root.checkBuilt)

                    sourceComponent: Item {
                        id: line
                        readonly property var modelData: lineLoader.modelData
                        readonly property int index: lineLoader.index
                        // Pause dots appear under the line without dimming it.
                        readonly property bool current: index === root.currentIndex
                        readonly property bool alternate: modelData.agentLane === "alternate"
                        readonly property var words: modelData.words || []
                        readonly property var adlibs: modelData.adlibs || []
                        readonly property string translation: root.translationAt(index)
                        readonly property bool translated: translation.length > 0
                        readonly property color restColor: root.tint(root.lyricColor, !root.synced ? 0.72 : hover.containsMouse ? 0.68 : 0.24)

                        readonly property var wordEnds: words.map((_, i) => wordEnd(words, i))
                        readonly property var adlibEnds: adlibs.map((_, i) => wordEnd(adlibs, i))

                        function wordEnd(list, i) {
                            const entry = list[i];
                            const start = Number(entry.startTime || 0);
                            const end = Number(entry.endTime || 0);
                            if (end > start)
                                return end;
                            const next = list[i + 1];
                            const nextStart = next ? Number(next.startTime || 0) : 0;
                            return nextStart > start ? nextStart : start + 0.4;
                        }

                        width: column.width
                        height: body.implicitHeight + 22 + pause.height

                        Item {
                            id: body
                            y: 11
                            width: parent.width
                            implicitHeight: lineColumn.implicitHeight
                            height: implicitHeight
                            scale: line.current ? 1.01 : 1
                            transformOrigin: line.alternate ? Item.Right : Item.Left
                            transform: Translate {
                                x: hover.containsMouse && !line.current && root.synced ? (line.alternate ? -6 : 6) : 0
                                Behavior on x { NumberAnimation { duration: 240; easing.type: Easing.OutCubic } }
                            }
                            Behavior on scale { NumberAnimation { duration: 240; easing.type: Easing.OutCubic } }

                            layer.enabled: line.current
                            layer.effect: MultiEffect {
                                shadowEnabled: true
                                shadowColor: root.accentColor
                                shadowOpacity: 0.4
                                shadowBlur: 1
                                shadowHorizontalOffset: 0
                                shadowVerticalOffset: 0
                            }

                            Column {
                                id: lineColumn
                                x: line.alternate ? 34 : 0
                                width: parent.width - 34
                                spacing: 4

                                // Translated lines lead with the English; the original shrinks below like an adlib.
                                Text {
                                    width: parent.width
                                    visible: line.words.length === 0 || line.translated
                                    text: line.translated ? line.translation : line.modelData.text || ""
                                    color: line.translated && NumaAppearance.rosePine
                                        ? (line.current ? root.primaryText : root.tint(root.primaryText, 0.24))
                                        : line.current ? root.lyricColor : line.restColor
                                    horizontalAlignment: line.alternate ? Text.AlignRight : Text.AlignLeft
                                    font.family: "Inter"
                                    font.pixelSize: root.synced ? root.pixelSize : 16
                                    font.weight: root.synced ? Font.Bold : Font.Medium
                                    font.letterSpacing: root.synced ? -0.4 : 0
                                    lineHeight: 1.12
                                    wrapMode: Text.Wrap
                                    Behavior on color { ColorAnimation { duration: 240 } }
                                }

                                LyricsWordRows {
                                    width: parent.width
                                    visible: line.words.length > 0
                                    words: line.words
                                    ends: line.wordEnds
                                    lit: line.current
                                    metrics: line.translated ? adlibMetrics : mainMetrics
                                    gap: metrics.font.pixelSize * (line.translated ? 0.24 : 0.26)
                                    pixelSize: metrics.font.pixelSize
                                    weight: line.translated ? Font.Medium : Font.Bold
                                    alignRight: line.alternate
                                    baseColor: line.translated ? root.tint(root.lyricColor, line.current ? 0.48 : 0.2)
                                             : line.current ? root.tint(root.lyricColor, 0.28) : line.restColor
                                    fillColor: NumaAppearance.rosePine ? root.lyricColor : line.translated ? root.tint(root.accentColor, 0.9) : root.fillColor
                                    doneColor: root.lyricColor
                                    clockSource: root
                                }

                                Text {
                                    width: parent.width
                                    visible: line.translated && line.words.length === 0
                                    text: line.modelData.text || ""
                                    color: root.tint(root.lyricColor, line.current ? 0.48 : 0.2)
                                    horizontalAlignment: line.alternate ? Text.AlignRight : Text.AlignLeft
                                    font: adlibMetrics.font
                                    wrapMode: Text.Wrap
                                }

                                // Background vocals trail the main line in a smaller voice.
                                LyricsWordRows {
                                    width: parent.width
                                    visible: line.adlibs.length > 0
                                    words: line.adlibs
                                    ends: line.adlibEnds
                                    lit: line.current
                                    metrics: adlibMetrics
                                    gap: adlibMetrics.font.pixelSize * 0.24
                                    pixelSize: adlibMetrics.font.pixelSize
                                    weight: Font.Medium
                                    alignRight: line.alternate
                                    baseColor: root.tint(root.lyricColor, line.current ? 0.48 : 0.2)
                                    fillColor: NumaAppearance.rosePine ? root.lyricColor : root.tint(root.accentColor, 0.9)
                                    doneColor: root.lyricColor
                                    clockSource: root
                                }
                            }
                        }

                        LyricsPauseDots {
                            id: pause
                            color: root.fillColor
                            running: root.tracking
                            x: line.alternate ? parent.width - implicitWidth : 0
                            y: body.y + body.height + 11
                            active: root.pauseIndex === line.index
                        }

                        MouseArea {
                            id: hover
                            anchors.fill: body
                            hoverEnabled: root.synced
                            enabled: root.synced
                            cursorShape: enabled ? Qt.PointingHandCursor : Qt.ArrowCursor
                            onClicked: {
                                // Same 5s runway before the mix as the fullscreen scrubber.
                                const start = Number(line.modelData.startTime || 0);
                                const mix = NumaPlayback.mixStart;
                                NumaPlayback.seek(mix >= 0 ? Math.min(start, Math.max(0, mix - 5, NumaPlayback.position)) : start);
                                root.following = true;
                            }
                        }
                    }
                }
            }

            Text {
                width: column.width
                topPadding: 18
                visible: Boolean(NumaLyrics.source)
                text: qsTr("Lyrics from %1").arg(root.sourceLabel(NumaLyrics.source))
                color: root.mutedText
                font.family: "Inter"
                font.pixelSize: 10
            }
        }
    }

    LyricsTranslateBar {
        anchors.top: parent.top
        anchors.right: parent.right
        anchors.topMargin: 4
        anchors.rightMargin: 4
        width: parent.width - 8
        visible: NumaLyrics.status === "ready"
        accentColor: root.accentColor
        primaryText: root.primaryText
    }

    LyricsPlaceholder {
        anchors.centerIn: parent
        width: parent.width - 28
        accentColor: root.accentColor
        primaryText: root.primaryText
    }

    LoadingSkeleton {
        anchors.top: parent.top
        width: parent.width
        pageHeight: root.height
        lyricPixelSize: root.pixelSize
        loading: root.running && (NumaLyrics.status === "loading"
            || (NumaLyrics.status === "ready" && !root.built))
        lyrics: true
    }
}
