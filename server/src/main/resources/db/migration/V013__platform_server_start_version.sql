-- The Lanyard version next to the commit. Starts recorded before this migration keep 'unknown'.
ALTER TABLE server_start ADD COLUMN version text NOT NULL DEFAULT 'unknown' CHECK (version <> '');
ALTER TABLE server_start ALTER COLUMN version DROP DEFAULT;
