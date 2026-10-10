-- Indexes for the hottest read paths. Additive only, so it is safe to apply to a
-- live database. (Very large production tables could use CREATE INDEX CONCURRENTLY
-- with Flyway set to run this migration outside a transaction.)

-- The public catalogue: published skills in their display order.
create index skills_published_position_idx on skills (published, position, created_at);

-- The learner dashboard: a learner's completions, newest first.
create index lesson_progress_user_completed_idx on lesson_progress (user_id, completed_at desc);
