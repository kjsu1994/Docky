package community.game.tabletop.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

public class TabletopGameRoomDto {

    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CreateRequest {
        private String title;
        private String variantCode;
        private Integer turnTimeSeconds;
    }

    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UpdateSettingsRequest {
        private String variantCode;
        private Integer turnTimeSeconds;
    }

    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class JoinByCodeRequest {
        private String roomCode;
    }

    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ActionRequest {
        private String actionType;
        private String pieceCode;
        private Integer anchorX;
        private Integer anchorY;
        private Integer rotation;
        private Boolean flipped;
        private Integer diceCount;
        private List<String> cardIds;
        private Integer vertexId;
        private Integer targetVertexId;
        private Integer edgeId;
        private List<Integer> edgeIds;
        private Integer hexId;
        private Integer targetSeatNo;
        private String resourceType;
        private String targetResourceType;
        private String improvementType;
        private String text;
        private String imageData;
        private Map<String, Integer> resources;
        private Map<String, Integer> commodities;
        private Map<String, Integer> targetResources;
        private Map<String, Integer> targetCommodities;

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
        private String message;
        private RoomSummary room;
        private List<VariantSummary> variants;
        private Object gameState;
    }
}
