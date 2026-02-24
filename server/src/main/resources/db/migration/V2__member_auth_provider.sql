-- 회원 인증 공급자 구분 컬럼 추가 / Add auth provider column for LOCAL vs GOOGLE members.
ALTER TABLE MEMBER ADD AUTH_PROVIDER VARCHAR2(20 CHAR) DEFAULT 'LOCAL' NOT NULL;

-- 기존 google 플래그 기반 데이터 백필 / Backfill from legacy google flag.
UPDATE MEMBER
SET AUTH_PROVIDER = 'GOOGLE'
WHERE UPPER(TO_CHAR(GOOGLE)) IN ('1', 'TRUE', 'Y');
