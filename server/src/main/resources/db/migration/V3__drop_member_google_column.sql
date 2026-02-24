-- auth_provider 전환 완료 후 레거시 google 컬럼 제거 / Drop legacy google column after auth_provider migration.
ALTER TABLE MEMBER DROP COLUMN GOOGLE;
