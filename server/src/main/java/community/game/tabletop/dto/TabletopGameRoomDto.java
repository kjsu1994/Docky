package community.game.tabletop.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.Size;

public class TabletopGameRoomDto {
    private static final int TITLE_MAX_LENGTH = 120;
    private static final int CODE_MAX_LENGTH = 64;
    private static final int ROOM_CODE_MAX_LENGTH = 32;
    private static final int ACTION_TYPE_MAX_LENGTH = 64;
    private static final int TEXT_MAX_LENGTH = 120;
    private static final int IMAGE_DATA_MAX_LENGTH = 160_000;
    private static final int ACTION_LIST_MAX_SIZE = 100;
    private static final int ACTION_MAP_MAX_SIZE = 24;

    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CreateRequest {
        @Size(max = TITLE_MAX_LENGTH)
        private String title;
        @Size(max = CODE_MAX_LENGTH)
        private String variantCode;
        @Min(5)
        @Max(180)
        private Integer turnTimeSeconds;
    }

    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UpdateSettingsRequest {
        @Size(max = CODE_MAX_LENGTH)
        private String variantCode;
        @Min(5)
        @Max(180)
        private Integer turnTimeSeconds;
    }

    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class JoinByCodeRequest {
        @Size(max = ROOM_CODE_MAX_LENGTH)
        private String roomCode;
    }

    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StartRequest {
        @Min(0)
        @Max(20)
        private Integer botCount;
    }

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ActionRequest {
        @Size(max = ACTION_TYPE_MAX_LENGTH)
        private String actionType;
        @Size(max = CODE_MAX_LENGTH)
        private String pieceCode;
        private Integer anchorX;
        private Integer anchorY;
        private Integer rotation;
        private Boolean flipped;
        private Integer diceCount;
        @Size(max = ACTION_LIST_MAX_SIZE)
        private List<@Size(max = CODE_MAX_LENGTH) String> cardIds;
        private Integer vertexId;
        private Integer targetVertexId;
        private Integer edgeId;
        @Size(max = ACTION_LIST_MAX_SIZE)
        private List<Integer> edgeIds;
        private Integer hexId;
        private Integer targetSeatNo;
        @Size(max = CODE_MAX_LENGTH)
        private String resourceType;
        @Size(max = CODE_MAX_LENGTH)
        private String targetResourceType;
        @Size(max = CODE_MAX_LENGTH)
        private String improvementType;
        @Size(max = TEXT_MAX_LENGTH)
        private String text;
        @Size(max = IMAGE_DATA_MAX_LENGTH)
        private String imageData;
        @Size(max = ACTION_MAP_MAX_SIZE)
        private Map<@Size(max = CODE_MAX_LENGTH) String, @Min(0) @Max(99) Integer> resources;
        @Size(max = ACTION_MAP_MAX_SIZE)
        private Map<@Size(max = CODE_MAX_LENGTH) String, @Min(0) @Max(99) Integer> commodities;
        @Size(max = ACTION_MAP_MAX_SIZE)
        private Map<@Size(max = CODE_MAX_LENGTH) String, @Min(0) @Max(99) Integer> targetResources;
        @Size(max = ACTION_MAP_MAX_SIZE)
        private Map<@Size(max = CODE_MAX_LENGTH) String, @Min(0) @Max(99) Integer> targetCommodities;

        public ActionRequest(String actionType, String text, String imageData) {
            this.actionType = actionType;
            this.text = text;
            this.imageData = imageData;
        }

        public ActionRequest(String actionType,
                             String pieceCode,
                             Integer anchorX,
                             Integer anchorY,
                             Integer rotation,
                             Boolean flipped,
                             Integer diceCount,
                             List<String> cardIds,
                             Integer vertexId,
                             Integer edgeId,
                             List<Integer> edgeIds,
                             Integer hexId,
                             Integer targetSeatNo,
                             String resourceType,
                             String targetResourceType,
                             String improvementType,
                             Map<String, Integer> resources,
                             Map<String, Integer> commodities) {
            this.actionType = actionType;
            this.pieceCode = pieceCode;
            this.anchorX = anchorX;
            this.anchorY = anchorY;
            this.rotation = rotation;
            this.flipped = flipped;
            this.diceCount = diceCount;
            this.cardIds = cardIds;
            this.vertexId = vertexId;
            this.targetVertexId = null;
            this.edgeId = edgeId;
            this.edgeIds = edgeIds;
            this.hexId = hexId;
            this.targetSeatNo = targetSeatNo;
            this.resourceType = resourceType;
            this.targetResourceType = targetResourceType;
            this.improvementType = improvementType;
            this.resources = resources;
            this.commodities = commodities;
            this.targetResources = null;
            this.targetCommodities = null;
        }

        public ActionRequest(String actionType,
                             String pieceCode,
                             Integer anchorX,
                             Integer anchorY,
                             Integer rotation,
                             Boolean flipped,
                             Integer diceCount,
                             List<String> cardIds,
                             Integer vertexId,
                             Integer targetVertexId,
                             Integer edgeId,
                             List<Integer> edgeIds,
                             Integer hexId,
                             Integer targetSeatNo,
                             String resourceType,
                             String targetResourceType,
                             String improvementType,
                             Map<String, Integer> resources,
                             Map<String, Integer> commodities) {
            this(actionType, pieceCode, anchorX, anchorY, rotation, flipped, diceCount, cardIds,
                    vertexId, edgeId, edgeIds, hexId, targetSeatNo, resourceType, targetResourceType,
                    improvementType, resources, commodities);
            this.targetVertexId = targetVertexId;
        }

        public ActionRequest(String actionType,
                             String pieceCode,
                             Integer anchorX,
                             Integer anchorY,
                             Integer rotation,
                             Boolean flipped,
                             Integer diceCount,
                             List<String> cardIds,
                             Integer vertexId,
                             Integer edgeId,
                             List<Integer> edgeIds,
                             Integer hexId,
                             Integer targetSeatNo,
                             String resourceType,
                             String targetResourceType,
                             String improvementType,
                             Map<String, Integer> resources,
                             Map<String, Integer> commodities,
                             Map<String, Integer> targetResources,
                             Map<String, Integer> targetCommodities) {
            this(actionType, pieceCode, anchorX, anchorY, rotation, flipped, diceCount, cardIds,
                    vertexId, edgeId, edgeIds, hexId, targetSeatNo, resourceType, targetResourceType,
                    improvementType, resources, commodities);
            this.targetResources = targetResources;
            this.targetCommodities = targetCommodities;
        }
    }

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class VariantSummary {
        private String code;
        private String displayName;
        private Boolean expansion;
        private Integer minPlayers;
        private Integer maxPlayers;
        private String summary;
        private List<String> featureTags;
    }

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PlayerSummary {
        private Long memberId;
        private String nickname;
        private String profileUrl;
        private Integer level;
        private String rewardTier;
        private String frameCode;
        private Integer seatNo;
        private Boolean ready;
    }

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RoomSummary {
        private Long roomId;
        private String gameCode;
        private String gameName;
        private String variantCode;
        private String variantName;
        private String variantSummary;
        private List<String> variantFeatureTags;
        private String roomCode;
        private String title;
        private String roomStatus;
        private Long hostMemberId;
        private Long chatRoomId;
        private Integer minPlayers;
        private Integer maxPlayers;
        private Integer turnTimeSeconds;
        private List<PlayerSummary> players;
    }

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StatePayload {
        private String eventType;
        private String eventId;
        private String serverSentAt;
        private String message;
        private RoomSummary room;
        private List<VariantSummary> variants;
        private Object gameState;
    }
}
