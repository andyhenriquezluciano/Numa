pragma Singleton

import QtQuick

QtObject {
    id: root
    readonly property int maxConcurrent: 6
    readonly property int prefetchDistance: 320
    readonly property int maxPrefetch: 2
    readonly property int maxRetainedBytes: 40 * 1024 * 1024
    readonly property int maxRetainedCovers: 192
    readonly property var retained: new Map()
    property int retainedBytes: 0
    // Keep a reference to Qt's decoded pixmap after the list destroys its delegate.
    readonly property Item retainedRoot: Item { visible: false }
    readonly property Component retainedImage: Component {
        Image {
            visible: false
            asynchronous: true
            cache: true
            fillMode: Image.PreserveAspectCrop
        }
    }
    property var waiting: []
    property var loading: []
    readonly property Timer scrollDispatch: Timer {
        interval: 40
        onTriggered: root.dispatch()
    }

    function cacheKey(url, pixels) {
        return pixels + "\n" + url;
    }

    function cachedSource(candidates, pixels) {
        for (const url of candidates) {
            const key = cacheKey(url, pixels);
            const entry = retained.get(key);
            if (entry?.image.status === Image.Ready) {
                retained.delete(key);
                retained.set(key, entry);
                return url;
            }
        }
        return "";
    }

    function retain(url, pixels) {
        // Local artwork may be edited in place. Keep large playback art outside this list cache.
        if (pixels > 512 || !/^https?:\/\//i.test(url))
            return;
        const key = cacheKey(url, pixels);
        const previous = retained.get(key);
        if (previous) {
            retained.delete(key);
            retained.set(key, previous);
            return;
        }
        const image = retainedImage.createObject(retainedRoot, {sourceSize: Qt.size(pixels, pixels), source: url});
        if (!image)
            return;
        const bytes = pixels * pixels * 4;
        retained.set(key, {image, bytes});
        retainedBytes += bytes;
        while (retainedBytes > maxRetainedBytes || retained.size > maxRetainedCovers) {
            const oldest = retained.keys().next().value;
            const entry = retained.get(oldest);
            retained.delete(oldest);
            retainedBytes -= entry.bytes;
            entry.image.destroy();
        }
    }

    function request(artwork) {
        waiting.push(artwork);
        wake();
    }

    function release(artwork) {
        const waitingIndex = waiting.indexOf(artwork);
        if (waitingIndex >= 0)
            waiting.splice(waitingIndex, 1);
        const loadingIndex = loading.indexOf(artwork);
        if (loadingIndex >= 0) {
            loading.splice(loadingIndex, 1);
            wake();
        }
    }

    function wake() {
        Qt.callLater(dispatch);
    }

    function viewportMoved() {
        if (waiting.length > 0 && !scrollDispatch.running)
            scrollDispatch.start();
    }

    function dispatch() {
        if (waiting.length === 0)
            return;

        const ranked = [];
        for (const artwork of waiting) {
            if (!artwork || !artwork.visible)
                continue;
            const distance = artwork.thumbnailDistance();
            if (distance > prefetchDistance)
                continue;
            let rank = ranked.length;
            while (rank > 0 && distance < ranked[rank - 1].distance)
                --rank;
            if (rank >= maxConcurrent)
                continue;
            if (ranked.length === maxConcurrent)
                ranked.pop();
            ranked.splice(rank, 0, { artwork, distance });
            if (ranked.length === maxConcurrent && ranked[maxConcurrent - 1].distance === 0)
                break;
        }

        const visibleWaiting = ranked.filter(candidate => candidate.distance === 0).length;
        let slotsNeeded = Math.max(0, visibleWaiting - (maxConcurrent - loading.length));
        let prefetching = 0;
        // Leave nearby requests in flight during short reversals. Only reclaim slots
        // from covers that moved well out of view or belong to a hidden page.
        for (let i = loading.length - 1; i >= 0; --i) {
            const artwork = loading[i];
            const distance = artwork?.visible ? artwork.thumbnailDistance() : Infinity;
            if (slotsNeeded > 0 && distance > prefetchDistance * 2) {
                loading.splice(i, 1);
                if (artwork) {
                    artwork.grantedThumbnail = "";
                    waiting.push(artwork);
                }
                --slotsNeeded;
            } else if (distance > 0) {
                ++prefetching;
            }
        }
        for (const candidate of ranked) {
            if (loading.length >= maxConcurrent)
                break;
            if (candidate.distance > 0) {
                if (prefetching >= maxPrefetch || loading.length >= maxConcurrent - maxPrefetch)
                    break;
                ++prefetching;
            }
            const index = waiting.indexOf(candidate.artwork);
            if (index < 0)
                continue;
            waiting.splice(index, 1);
            loading.push(candidate.artwork);
            candidate.artwork.grantedThumbnail = candidate.artwork.thumbnailCandidate;
        }
    }
}
