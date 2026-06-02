CREATE INDEX IDX_STREAMING_VIDEO_CREATED_ID
    ON streaming_video (created_at, video_id);

CREATE INDEX IDX_STREAMING_VIDEO_STATUS_CREATED_ID
    ON streaming_video (status, created_at, video_id);
