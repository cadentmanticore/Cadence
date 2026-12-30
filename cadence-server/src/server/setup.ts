import { sql } from "drizzle-orm";
import { db } from "@/db";

/** Creates the tables on first use, so deploying only needs a DATABASE_URL. */
const DDL = `
CREATE TABLE IF NOT EXISTS rs_users (
  id serial PRIMARY KEY, username text NOT NULL, name text NOT NULL, password_hash text NOT NULL,
  share_activity boolean NOT NULL DEFAULT true, accept_requests boolean NOT NULL DEFAULT true,
  now_playing jsonb, now_at timestamptz, created_at timestamptz NOT NULL DEFAULT now());
CREATE UNIQUE INDEX IF NOT EXISTS rs_users_username ON rs_users (username);
CREATE TABLE IF NOT EXISTS rs_sessions (
  token_hash text PRIMARY KEY, user_id integer NOT NULL REFERENCES rs_users(id) ON DELETE CASCADE, expires_at timestamptz NOT NULL);
CREATE TABLE IF NOT EXISTS rs_friends (
  user_id integer NOT NULL REFERENCES rs_users(id) ON DELETE CASCADE, friend_id integer NOT NULL REFERENCES rs_users(id) ON DELETE CASCADE,
  accepted boolean NOT NULL DEFAULT false, PRIMARY KEY (user_id, friend_id));
CREATE TABLE IF NOT EXISTS rs_rooms (
  code text PRIMARY KEY, name text NOT NULL, host_id integer NOT NULL REFERENCES rs_users(id) ON DELETE CASCADE,
  is_public boolean NOT NULL DEFAULT false, password_hash text, guests_control boolean NOT NULL DEFAULT false,
  track jsonb, playing boolean NOT NULL DEFAULT false, position_ms bigint NOT NULL DEFAULT 0, version integer NOT NULL DEFAULT 0,
  state_at timestamptz NOT NULL DEFAULT now(), active_at timestamptz NOT NULL DEFAULT now());
CREATE TABLE IF NOT EXISTS rs_members (
  code text NOT NULL REFERENCES rs_rooms(code) ON DELETE CASCADE, user_id integer NOT NULL REFERENCES rs_users(id) ON DELETE CASCADE,
  seen_at timestamptz NOT NULL DEFAULT now(), banned boolean NOT NULL DEFAULT false, PRIMARY KEY (code, user_id));
CREATE TABLE IF NOT EXISTS rs_messages (
  id serial PRIMARY KEY, code text NOT NULL REFERENCES rs_rooms(code) ON DELETE CASCADE,
  user_id integer NOT NULL REFERENCES rs_users(id) ON DELETE CASCADE, body text NOT NULL, created_at timestamptz NOT NULL DEFAULT now());
CREATE INDEX IF NOT EXISTS rs_messages_room ON rs_messages (code, id);
CREATE TABLE IF NOT EXISTS rs_queue (
  id serial PRIMARY KEY, code text NOT NULL REFERENCES rs_rooms(code) ON DELETE CASCADE,
  user_id integer NOT NULL REFERENCES rs_users(id) ON DELETE CASCADE, track jsonb NOT NULL);
CREATE INDEX IF NOT EXISTS rs_queue_room ON rs_queue (code, id);
CREATE TABLE IF NOT EXISTS rs_invites (
  to_id integer NOT NULL REFERENCES rs_users(id) ON DELETE CASCADE, from_id integer NOT NULL REFERENCES rs_users(id) ON DELETE CASCADE,
  code text NOT NULL REFERENCES rs_rooms(code) ON DELETE CASCADE, created_at timestamptz NOT NULL DEFAULT now(), PRIMARY KEY (to_id, code));
`;

let ready: Promise<unknown> | null = null;

export function ensureSchema() {
  ready ??= db.execute(sql.raw(DDL)).catch((error) => {
    ready = null;
    throw error;
  });
  return ready;
}
