CREATE SEQUENCE STREAMING_VIDEO_SEQ START WITH 1 INCREMENT BY 1 NOCACHE NOCYCLE;

CREATE TABLE streaming_video (
    video_id NUMBER(19) PRIMARY KEY,
    created_by NUMBER(19) NOT NULL,
    title VARCHAR2(200 CHAR) NOT NULL,
    description VARCHAR2(1000 CHAR),
    status VARCHAR2(20 CHAR) NOT NULL,
    source_path VARCHAR2(1000 CHAR) NOT NULL,
    playlist_path VARCHAR2(1000 CHAR),
    thumbnail_path VARCHAR2(1000 CHAR),
    source_extension VARCHAR2(20 CHAR) NOT NULL,
    content_type VARCHAR2(255 CHAR),
    file_size NUMBER(19) NOT NULL,
    duration_seconds NUMBER(19),
    failure_reason CLOB,
    created_at TIMESTAMP(6) NOT NULL,
    modified_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT fk_streaming_video_member FOREIGN KEY (created_by) REFERENCES member (member_id)
);

CREATE INDEX idx_streaming_video_status ON streaming_video (status);
CREATE INDEX idx_streaming_video_created_by ON streaming_video (created_by);
