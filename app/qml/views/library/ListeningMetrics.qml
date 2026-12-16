import QtQuick
import QtQuick.Controls
import QtQuick.Layouts
import QtQuick.Window
import Numa
import "../../components"
import "../../components/home"

ScrollView {
    id: root
    property int period: 0
    property string query: ""
    property var localTracks: null
    property int refreshTick: 0
    readonly property color accentColor: NumaAppearance.rosePine ? NumaAppearance.accentColor
        : (root.Window.window?.playbackAccentColor ?? NumaAppearance.accentColor)
    Timer { interval: 15000; repeat: true; running: root.visible; onTriggered: root.refreshTick++ }
    readonly property var metrics: {
        const tick = refreshTick;
        const revision = NumaSync.revision;
        return NumaSync.listeningMetrics(period);
    }
    signal trackRequested(var track, var tracks)
    clip: true
    contentWidth: Math.max(0, availableWidth - metricsScroll.width - 8)
    ScrollBar.horizontal.policy: ScrollBar.AlwaysOff
    ScrollBar.vertical: ThemedScrollBar {
        id: metricsScroll
        objectName: "metricsScrollBar"
        parent: root
        anchors.top: parent.top
        anchors.bottom: parent.bottom
        anchors.right: parent.right
        bottomPadding: root.Window.window?.playerInset ?? 0
        policy: size < 1 ? ScrollBar.AlwaysOn : ScrollBar.AsNeeded
        thumbColor: root.accentColor
    }

    function positionViewAtBeginning() { contentItem.contentY = 0; }
    function filtered(rows) {
        const needle = query.trim().toLowerCase();
        return (rows || []).filter(row => matches(row, needle));
    }

    function matches(row, needle) {
        return !needle || [row.title, row.artist, row.album].join(" ").toLowerCase().includes(needle);
    }

    function accentTint(alpha) {
        return Qt.rgba(accentColor.r, accentColor.g, accentColor.b, alpha);
    }

    Column {
        width: root.contentWidth
        spacing: 20
        Row {
            spacing: 8
            Repeater {
                model: [7, 30, 365, 0]
                LibraryPill {
                    id: periodButton
                    required property int modelData
                    text: modelData === 0 ? qsTr("All time") : qsTr("%1 days").arg(modelData)
                    checked: root.period === modelData
                    onClicked: root.period = modelData
                    background: RoundedSurfaceFrame {
                        radius: 10
                        showBorder: periodButton.checked || periodButton.visualFocus
                        fillColor: periodButton.checked
                            ? (NumaAppearance.rosePine ? NumaAppearance.highlightColor : root.accentTint(0.22))
                            : periodButton.hovered ? "#14ffffff" : "#08ffffff"
                    }
                }
            }
        }
        Row {
            width: parent.width
            spacing: 12
            Repeater {
                model: [
                    {icon: "audio-lines", title: qsTr("Listens"), value: String(root.metrics.listens || 0)},
                    {icon: "clock", title: qsTr("Listening time"), value: qsTr("%1 h %2 min").arg(Math.floor((root.metrics.heardMs || 0) / 3600000)).arg(Math.floor((root.metrics.heardMs || 0) / 60000) % 60)},
                    {icon: "music-2", title: qsTr("Songs heard"), value: String(root.metrics.songs || 0)}
                ]
                Rectangle {
                    required property var modelData
                    width: Math.min(360, (parent.width - 24) / 3)
                    height: 96
                    radius: 10
                    color: NumaAppearance.rosePine ? NumaAppearance.overlayColor : "#12ffffff"
                    Rectangle {
                        x: 16; anchors.verticalCenter: parent.verticalCenter
                        width: 42; height: 42; radius: 10
                        color: NumaAppearance.rosePine ? NumaAppearance.highlightColor : root.accentTint(0.18)
                        LucideIcon { anchors.centerIn: parent; width: 22; height: 22; name: modelData.icon; color: root.accentColor }
                    }
                    Column {
                        x: 72; width: parent.width - 88
                        anchors.verticalCenter: parent.verticalCenter
                        spacing: 6
                        Text { width: parent.width; text: modelData.value; color: NumaAppearance.textColor; font.pixelSize: 26; font.bold: true; fontSizeMode: Text.Fit; minimumPixelSize: 16; elide: Text.ElideRight }
                        Text { width: parent.width; text: modelData.title; color: NumaAppearance.mutedColor; font.pixelSize: 13; elide: Text.ElideRight }
                    }
                }
            }
        }
        Text {
            visible: (root.metrics.listens || 0) === 0
            text: qsTr("Songs appear here after 15 seconds of listening.")
            color: NumaAppearance.mutedColor
            wrapMode: Text.Wrap
            width: parent.width
        }
        Repeater {
            model: [
                {title: qsTr("Most played songs"), key: "tracks"},
                {title: qsTr("Most played artists"), key: "artists"},
                {title: qsTr("Most played albums"), key: "albums"}
            ]
            Column {
                id: group
                required property var modelData
                readonly property var rows: root.filtered(root.metrics[modelData.key])
                width: parent.width
                spacing: 8
                visible: rows.length > 0
                Text { text: group.modelData.title; color: NumaAppearance.textColor; font.pixelSize: 18; font.bold: true }
                Repeater {
                    objectName: "metricsPreview-" + group.modelData.key
                    model: group.rows.slice(0, 5)
                    RankingRow {
                        required property var modelData
                        required property int index
                        width: group.width
                        row: modelData
                        rank: index + 1
                        category: group.modelData.key
                        artworkViewport: root.contentItem
                        onClicked: root.trackRequested(row, group.rows)
                    }
                }
                LibraryPill {
                    objectName: "metricsShowMore-" + group.modelData.key
                    visible: group.rows.length > 5
                    text: qsTr("Show more")
                    onClicked: ranking.openFor(group.modelData.key, group.modelData.title)
                }
            }
        }
        Item { width: 1; height: 100 }
    }

    Popup {
        id: ranking
        objectName: "metricsRankingPopup"
        parent: Overlay.overlay
        anchors.centerIn: parent
        width: Math.max(0, Math.min(680, (parent?.width ?? root.width) - 32))
        height: Math.max(0, Math.min(700, (parent?.height ?? root.height) - 48))
        padding: 16
        modal: true
        focus: true
        closePolicy: Popup.CloseOnEscape | Popup.CloseOnPressOutside
        property string category: ""
        property string title: ""
        readonly property var rows: visible ? root.filtered(root.metrics[category]) : []
        readonly property var displayed: {
            const needle = rankingSearch.text.trim().toLowerCase();
            return rows.map((row, index) => ({row: row, rank: index + 1}))
                .filter(entry => root.matches(entry.row, needle));
        }

        function openFor(key, heading) {
            category = key;
            title = heading;
            rankingSearch.clear();
            open();
            rankingList.positionViewAtBeginning();
        }

        onOpened: rankingSearch.forceActiveFocus()
        onClosed: category = ""
        Overlay.modal: Rectangle { color: "#66000000" }
        background: PopupBloomSurface {
            radius: 20
            backdrop: root.Window.window?.searchBackdrop ?? null
            refractionEnabled: false
            neutralTintColor: root.Window.window?.searchTintColor ?? NumaAppearance.baseColor
            tintOpacity: backdrop ? 0.68 : 0.96
        }

        contentItem: ColumnLayout {
            spacing: 10
            RowLayout {
                Layout.fillWidth: true
                Text {
                    Layout.fillWidth: true
                    text: ranking.title
                    elide: Text.ElideRight
                    color: NumaAppearance.textColor
                    font.pixelSize: 20
                    font.bold: true
                }
                LibraryPill { text: qsTr("Close"); onClicked: ranking.close() }
            }
            TextField {
                id: rankingSearch
                objectName: "metricsRankingSearch"
                Layout.fillWidth: true
                placeholderText: qsTr("Search")
                color: NumaAppearance.textColor
                placeholderTextColor: NumaAppearance.mutedColor
                selectByMouse: true
                background: RoundedSurfaceFrame {
                    radius: 10
                    fillColor: NumaAppearance.rosePine ? NumaAppearance.overlayColor : "#12ffffff"
                    border.color: rankingSearch.activeFocus ? root.accentColor : outlineColor
                }
                onTextChanged: rankingList.positionViewAtBeginning()
            }
            Item {
                Layout.fillWidth: true
                Layout.fillHeight: true
                ListView {
                    id: rankingList
                    objectName: "metricsRankingList"
                    anchors.fill: parent
                    clip: true
                    spacing: 4
                    boundsBehavior: Flickable.StopAtBounds
                    model: ranking.displayed
                    ScrollBar.vertical: ThemedScrollBar {
                        id: rankingScroll
                        thumbColor: root.accentColor
                        policy: size < 1 ? ScrollBar.AlwaysOn : ScrollBar.AsNeeded
                    }
                    FlickableWheel { view: rankingList }
                    delegate: RankingRow {
                        required property var modelData
                        width: rankingList.width - (rankingList.contentHeight > rankingList.height ? rankingScroll.width + 8 : 0)
                        row: modelData.row
                        rank: modelData.rank
                        category: ranking.category
                        artworkViewport: rankingList
                        onClicked: {
                            root.trackRequested(row, ranking.rows);
                            ranking.close();
                        }
                    }
                }
                Text {
                    anchors.centerIn: parent
                    visible: rankingList.count === 0
                    text: qsTr("No matches found")
                    color: NumaAppearance.mutedColor
                }
            }
        }
    }

    component RankingRow: Button {
        id: entry
        required property var row
        required property int rank
        required property string category
        property Item artworkViewport: null
        readonly property bool song: category === "tracks"

        height: 64
        hoverEnabled: true
        enabled: song
        focusPolicy: song ? Qt.TabFocus : Qt.NoFocus
        Accessible.name: row.title || ""
        HoverHandler { enabled: entry.song; cursorShape: Qt.PointingHandCursor }
        background: TrackRowSurface {
            current: entry.song && Boolean(entry.row.id) && NumaPlayback.track.id === entry.row.id
            hovered: entry.hovered
            focused: entry.visualFocus
        }
        contentItem: RowLayout {
            spacing: 12
            Text {
                Layout.preferredWidth: Math.max(16, implicitWidth)
                horizontalAlignment: Text.AlignHCenter
                text: entry.rank
                color: root.accentColor
                font.bold: true
                font.features: { "tnum": 1 }
            }
            Item {
                Layout.preferredWidth: 46
                Layout.preferredHeight: 46
                RoundedArtwork {
                    id: portrait
                    anchors.fill: parent
                    loadViewport: entry.artworkViewport
                    showLoadingSkeleton: true
                    radius: entry.category === "artists" ? 23 : 8
                    readonly property string videoCover: entry.song && /^[A-Za-z0-9_-]{11}$/.test(String(entry.row.id || ""))
                        ? "https://i.ytimg.com/vi/" + entry.row.id + "/mqdefault.jpg" : ""
                    fallbackSources: videoCover ? [videoCover] : []
                    source: {
                        const revision = NumaSync.revision;
                        if (entry.category === "artists")
                            return NumaSync.metricArtistArtwork(entry.row.title || "");
                        const localCover = entry.song && root.localTracks
                            ? root.localTracks.get(entry.row.id)?.thumbnail || "" : "";
                        return localCover.startsWith("file:") ? localCover
                            : entry.row.thumbnail || entry.row.artworkUrl || entry.row.coverUrl || videoCover;
                    }
                }
                Text {
                    anchors.centerIn: parent
                    visible: entry.category === "artists" && !portrait.hasImage
                    text: String(entry.row.title || "").slice(0, 1).toUpperCase()
                    color: root.accentColor
                    font.pixelSize: 23
                    font.bold: true
                }
            }
            ColumnLayout {
                Layout.fillWidth: true
                spacing: 4
                Text {
                    Layout.fillWidth: true
                    text: entry.row.title || ""
                    elide: Text.ElideRight
                    color: NumaAppearance.textColor
                    font.pixelSize: 14
                    font.bold: true
                }
                Text {
                    Layout.fillWidth: true
                    text: entry.song ? (entry.row.artist || "") : qsTr("%1 songs").arg(entry.row.songCount)
                    elide: Text.ElideRight
                    color: NumaAppearance.mutedColor
                    font.pixelSize: 12
                }
            }
            Text {
                text: qsTr("%1 listens").arg(entry.row.listenCount)
                color: root.accentColor
                font.pixelSize: 13
            }
        }
    }
}
