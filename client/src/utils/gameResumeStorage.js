import api from "./api.js";
import { getStoredAccessToken } from "./authStorage.js";

export const GAME_RESUME_TTL_MS = 24 * 60 * 60 * 1000;
export const GAME_RESUME_SYNC_EVENT = "docky:game-resume-synced";

export const ROOM_RESUME_STORAGE_KEYS = [
    "poker_last_room_id",
    "las_vegas_last_room_id",
    "no_thanks_last_room_id",
    "catan_last_room_id",
    "blokus_last_room_id",
    "mahe_last_room_id",
    "dalmuti_last_room_id",
    "six_nimmt_last_room_id",
    "telestrations_last_room_id",
    "mafia_last_room_id",
    "splendor_last_room_id",
    "citadels_last_room_id",
    "good_etc_video_arena_last_room_id",
    "good_etc_video_fortress_last_room_id",
    "good_etc_video_defense_last_room_id",
    "good_etc_video_kart_last_room_id",
    "good_etc_video_bomb_last_room_id",
    "good_etc_video_snake_last_room_id",
    "good_etc_video_coin_last_room_id",
];

export const resumeTitleStorageKey = (storageKey) => {
    const key = String(storageKey || "").trim();
    if (!key.endsWith("_id")) return "";
    return key.replace(/_id$/, "_title");
};

export const resumeSavedAtStorageKey = (storageKey) => {
    const key = String(storageKey || "").trim();
    if (!key.endsWith("_id")) return "";
    return key.replace(/_id$/, "_saved_at");
};

export const resumeStatusStorageKey = (storageKey) => {
    const key = String(storageKey || "").trim();
    if (!key.endsWith("_id")) return "";
    return key.replace(/_id$/, "_status");
};

const safeStorage = () => {
    if (typeof window === "undefined") return null;
    try {
        return window.localStorage || null;
    } catch {
        return null;
    }
};

export const rememberGameResumeRoom = (storageKey, roomId, title = "", savedAtMs = Date.now(), roomStatus = "") => {
    const storage = safeStorage();
    const normalizedId = String(roomId ?? "").trim();
    if (!storage || !storageKey || !normalizedId) return;
    try {
        storage.setItem(storageKey, normalizedId);
        const titleKey = resumeTitleStorageKey(storageKey);
        if (titleKey && title) {
            storage.setItem(titleKey, String(title).trim());
        }
        const savedAtKey = resumeSavedAtStorageKey(storageKey);
        if (savedAtKey) {
            const ts = Number.isFinite(Number(savedAtMs)) && Number(savedAtMs) > 0 ? Math.floor(Number(savedAtMs)) : Date.now();
            storage.setItem(savedAtKey, String(ts));
        }
        const statusKey = resumeStatusStorageKey(storageKey);
        if (statusKey && roomStatus) {
            storage.setItem(statusKey, String(roomStatus).trim().toUpperCase());
        }
    } catch {
        // Ignore storage quota / privacy mode errors.
    }
};

export const clearGameResumeRoom = (storageKey, expectedRoomId = null) => {
    const storage = safeStorage();
    if (!storage || !storageKey) return;
    try {
        const storedId = storage.getItem(storageKey);
        if (expectedRoomId != null && storedId && String(storedId) !== String(expectedRoomId)) {
            return;
        }
        storage.removeItem(storageKey);
        const titleKey = resumeTitleStorageKey(storageKey);
        if (titleKey) storage.removeItem(titleKey);
        const savedAtKey = resumeSavedAtStorageKey(storageKey);
        if (savedAtKey) storage.removeItem(savedAtKey);
        const statusKey = resumeStatusStorageKey(storageKey);
        if (statusKey) storage.removeItem(statusKey);
    } catch {
        // Ignore storage errors.
    }
};

export const isLocalResumeRoomExpired = (storageKey, nowMs = Date.now()) => {
    const storage = safeStorage();
    if (!storage || !storageKey) return false;
    const savedAtKey = resumeSavedAtStorageKey(storageKey);
    if (!savedAtKey) return false;
    try {
        const raw = storage.getItem(savedAtKey);
        if (!raw) return false;
        const savedAt = Number(raw);
        if (!Number.isFinite(savedAt) || savedAt <= 0) return false;
        if (nowMs - savedAt >= GAME_RESUME_TTL_MS) {
            clearGameResumeRoom(storageKey);
            return true;
        }
    } catch {
        return false;
    }
    return false;
};

const parseActivityTimestamp = (value) => {
    if (!value) return Date.now();
    const parsed = Date.parse(value);
    return Number.isFinite(parsed) && parsed > 0 ? parsed : Date.now();
};

let inflightSyncPromise = null;
let lastVerifiedSyncAt = 0;
const SYNC_THROTTLE_MS = 4000;

export const syncGameResumeWithServer = async ({ force = false } = {}) => {
    const storage = safeStorage();
    if (!storage) return false;
    try {
        if (!getStoredAccessToken()) return false;
    } catch {
        return false;
    }

    const now = Date.now();
    if (!force && lastVerifiedSyncAt > 0 && now - lastVerifiedSyncAt < SYNC_THROTTLE_MS) {
        return false;
    }
    if (inflightSyncPromise) {
        return inflightSyncPromise;
    }

    inflightSyncPromise = (async () => {
        try {
            const response = await api.get("/game/resume");
            const payload = response?.data?.data ?? response?.data ?? null;
            if (!payload || payload.verified !== true || !Array.isArray(payload.rooms)) {
                return false;
            }

            const activeByKey = new Map();
            for (const room of payload.rooms) {
                const key = String(room?.storageKey || room?.storage_key || "").trim();
                const roomId = room?.roomId ?? room?.room_id;
                if (!key || roomId == null || String(roomId).trim() === "") continue;
                activeByKey.set(key, {
                    roomId: String(roomId).trim(),
                    title: String(room?.title || "").trim(),
                    roomStatus: String(room?.roomStatus || room?.room_status || "").trim().toUpperCase(),
                    lastActivityAt: room?.lastActivityAt || room?.last_activity_at || null,
                });
            }

            let changed = false;
            const keysToInspect = new Set([...ROOM_RESUME_STORAGE_KEYS, ...activeByKey.keys()]);
            for (const key of keysToInspect) {
                const serverRoom = activeByKey.get(key);
                if (serverRoom) {
                    const prevId = storage.getItem(key);
                    const titleKey = resumeTitleStorageKey(key);
                    const prevTitle = titleKey ? storage.getItem(titleKey) : "";
                    const statusKey = resumeStatusStorageKey(key);
                    const prevStatus = statusKey ? storage.getItem(statusKey) : "";
                    rememberGameResumeRoom(
                        key,
                        serverRoom.roomId,
                        serverRoom.title || prevTitle || "",
                        parseActivityTimestamp(serverRoom.lastActivityAt),
                        serverRoom.roomStatus || prevStatus || ""
                    );
                    if (
                        prevId !== serverRoom.roomId ||
                        (serverRoom.title && prevTitle !== serverRoom.title) ||
                        (serverRoom.roomStatus && prevStatus !== serverRoom.roomStatus)
                    ) {
                        changed = true;
                    }
                } else {
                    const hadKey = storage.getItem(key) !== null;
                    const titleKey = resumeTitleStorageKey(key);
                    const hadTitle = Boolean(titleKey && storage.getItem(titleKey) !== null);
                    clearGameResumeRoom(key);
                    if (hadKey || hadTitle) {
                        changed = true;
                    }
                }
            }

            lastVerifiedSyncAt = Date.now();
            if (changed && typeof window !== "undefined") {
                window.dispatchEvent(new Event(GAME_RESUME_SYNC_EVENT));
            }
            return changed;
        } catch {
            return false;
        } finally {
            inflightSyncPromise = null;
        }
    })();

    return inflightSyncPromise;
};
