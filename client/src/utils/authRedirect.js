const CONTROL_CHARACTER_PATTERN = /[\u0000-\u001F\u007F]/;
const MAX_POST_OAUTH_REDIRECT_LENGTH = 300;
const POST_AUTH_REDIRECT_KEY = "docky.postAuthRedirect";

export const normalizePostOauthRedirect = (value) => {
    const target = typeof value === "string" ? value.trim() : "";
    if (!target || target.length > MAX_POST_OAUTH_REDIRECT_LENGTH || CONTROL_CHARACTER_PATTERN.test(target)) {
        return "";
    }
    if (!target.startsWith("/") || target.startsWith("//")) {
        return "";
    }
    if (target === "/queue" || target.startsWith("/queue?")) {
        return target;
    }
    if (target === "/app" || target.startsWith("/app/") || target.startsWith("/app?")) {
        return target;
    }
    return "";
};

export const savePostAuthRedirect = (value) => {
    const normalized = normalizePostOauthRedirect(value);
    if (!normalized || typeof window === "undefined") return "";
    try {
        window.sessionStorage?.setItem(POST_AUTH_REDIRECT_KEY, normalized);
    } catch {
        // Ignore storage failures in restricted browser modes.
    }
    return normalized;
};

export const peekPostAuthRedirect = () => {
    if (typeof window === "undefined") return "";
    try {
        const sessionValue = normalizePostOauthRedirect(window.sessionStorage?.getItem(POST_AUTH_REDIRECT_KEY));
        if (sessionValue) return sessionValue;
        return normalizePostOauthRedirect(window.localStorage?.getItem("postOauthRedirect"));
    } catch {
        return "";
    }
};

export const consumePostAuthRedirect = () => {
    const target = peekPostAuthRedirect();
    if (typeof window !== "undefined") {
        try {
            window.sessionStorage?.removeItem(POST_AUTH_REDIRECT_KEY);
            window.localStorage?.removeItem("postOauthRedirect");
        } catch {
            // Ignore storage failures.
        }
    }
    return target;
};

export const extractNextRedirectFromSearch = (search = "") => {
    try {
        const params = new URLSearchParams(search || "");
        return normalizePostOauthRedirect(params.get("next"));
    } catch {
        return "";
    }
};
