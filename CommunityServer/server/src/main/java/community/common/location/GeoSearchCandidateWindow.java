package community.common.location;

public final class GeoSearchCandidateWindow {
    private static final int DEFAULT_RESPONSE_LIMIT = 50;
    private static final int MAX_RESPONSE_LIMIT = 200;
    private static final int MIN_CANDIDATE_LIMIT = 200;
    private static final int MAX_CANDIDATE_LIMIT = 1000;
    private static final int CANDIDATE_MULTIPLIER = 5;

    private GeoSearchCandidateWindow() {
    }

    public static int responseLimit(int requestedLimit) {
        return Math.max(1, Math.min(requestedLimit <= 0 ? DEFAULT_RESPONSE_LIMIT : requestedLimit, MAX_RESPONSE_LIMIT));
    }

    public static int candidateLimit(int requestedLimit) {
        int safeLimit = responseLimit(requestedLimit);
        int expanded = Math.max(MIN_CANDIDATE_LIMIT, safeLimit * CANDIDATE_MULTIPLIER);
        return Math.min(expanded, MAX_CANDIDATE_LIMIT);
    }
}
