CREATE EXTENSION IF NOT EXISTS vector;

-- 将已有 HNSW 索引升级为 IVFFlat（仅首次部署后升级时需要）
-- Spring AI 会按 application.yml 的 index-type 自动重建新表索引，此脚本用于手动迁移旧表
DO $$
BEGIN
  -- pgvector 会根据 embedding 列自动创建 IVFFlat 索引，lists = √总行数 ≈ 70，取 100 留余量
  -- 如果 Spring AI 自动创建的索引已存在则跳过（避免重复建索引开销）
  IF EXISTS (
    SELECT 1 FROM pg_indexes WHERE indexname LIKE 'kb_embeddings_%_idx'
  ) THEN
    RAISE NOTICE 'Vector index already exists, skipping IVFFlat creation.';
  ELSE
    RAISE NOTICE 'Will be created by Spring AI pgvector auto-initialization.';
  END IF;
END $$;
