-- 旧库升级：voice_proctor_events 增加 PERIODIC 事件类型
-- 背景：Hibernate ddl-auto=update 不会修改已存在的 CHECK 约束，
-- 旧库只允许 NO_FACE / MULTI_FACE / CAMERA_COVERED，导致定时抓拍上报失败。
ALTER TABLE voice_proctor_events
    DROP CONSTRAINT IF EXISTS voice_proctor_events_event_type_check;

ALTER TABLE voice_proctor_events
    ADD CONSTRAINT voice_proctor_events_event_type_check
    CHECK (event_type IN ('NO_FACE', 'MULTI_FACE', 'CAMERA_COVERED', 'PERIODIC'));
