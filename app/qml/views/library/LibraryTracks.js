// SPDX-License-Identifier: AGPL-3.0-or-later
.pragma library

function sortValue(item, sortKey) {
    if (sortKey === "artist")
        return (item.artists || []).join(", ") || item.artist;
    if (sortKey === "duration")
        return Number(item.durationSeconds) || 0;
    return item[sortKey] || "";
}

function sortedTracks(items, sortKey, sortDescending) {
    const direction = sortDescending ? -1 : 1;
    const entries = items.map(item => ({ item, key: sortValue(item, sortKey) }));
    entries.sort((a, b) => {
        const left = a.key;
        const right = b.key;
        return direction * (typeof left === "number" ? left - right : String(left).localeCompare(String(right)));
    });
    return entries.map(entry => entry.item);
}

function tally(list) {
    const result = {};
    for (const section of list)
        result[section.key] = section.items.length;
    return result;
}
