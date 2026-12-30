import { bigint, boolean, index, integer, jsonb, pgTable, primaryKey, serial, text, timestamp, uniqueIndex } from "drizzle-orm/pg-core";

/** A song as the Android app describes it. Only names and ids are shared, never audio. */
export type SharedTrack = { id: string; title: string; artist: string; art?: string | null; durationSec?: number };

export const users = pgTable("rs_users", {
  id: serial("id").primaryKey(),
  username: text("username").notNull(),
  name: text("name").notNull(),
  passwordHash: text("password_hash").notNull(),
  shareActivity: boolean("share_activity").notNull().default(true),
  acceptRequests: boolean("accept_requests").notNull().default(true),
  nowPlaying: jsonb("now_playing").$type<SharedTrack | null>(),
  nowAt: timestamp("now_at", { withTimezone: true }),
  createdAt: timestamp("created_at", { withTimezone: true }).notNull().defaultNow(),
}, (t) => [uniqueIndex("rs_users_username").on(t.username)]);

export const sessions = pgTable("rs_sessions", {
  tokenHash: text("token_hash").primaryKey(),
  userId: integer("user_id").notNull().references(() => users.id, { onDelete: "cascade" }),
  expiresAt: timestamp("expires_at", { withTimezone: true }).notNull(),
});

/** accepted = false means `userId` asked `friendId`. An accepted pair is stored in both directions. */
export const friends = pgTable("rs_friends", {
  userId: integer("user_id").notNull().references(() => users.id, { onDelete: "cascade" }),
  friendId: integer("friend_id").notNull().references(() => users.id, { onDelete: "cascade" }),
  accepted: boolean("accepted").notNull().default(false),
}, (t) => [primaryKey({ columns: [t.userId, t.friendId] })]);

export const rooms = pgTable("rs_rooms", {
  code: text("code").primaryKey(),
  name: text("name").notNull(),
  hostId: integer("host_id").notNull().references(() => users.id, { onDelete: "cascade" }),
  isPublic: boolean("is_public").notNull().default(false),
  passwordHash: text("password_hash"),
  guestsControl: boolean("guests_control").notNull().default(false),
  track: jsonb("track").$type<SharedTrack | null>(),
  playing: boolean("playing").notNull().default(false),
  positionMs: bigint("position_ms", { mode: "number" }).notNull().default(0),
  version: integer("version").notNull().default(0),
  stateAt: timestamp("state_at", { withTimezone: true }).notNull().defaultNow(),
  activeAt: timestamp("active_at", { withTimezone: true }).notNull().defaultNow(),
});

export const members = pgTable("rs_members", {
  code: text("code").notNull().references(() => rooms.code, { onDelete: "cascade" }),
  userId: integer("user_id").notNull().references(() => users.id, { onDelete: "cascade" }),
  seenAt: timestamp("seen_at", { withTimezone: true }).notNull().defaultNow(),
  banned: boolean("banned").notNull().default(false),
}, (t) => [primaryKey({ columns: [t.code, t.userId] })]);

export const messages = pgTable("rs_messages", {
  id: serial("id").primaryKey(),
  code: text("code").notNull().references(() => rooms.code, { onDelete: "cascade" }),
  userId: integer("user_id").notNull().references(() => users.id, { onDelete: "cascade" }),
  body: text("body").notNull(),
  createdAt: timestamp("created_at", { withTimezone: true }).notNull().defaultNow(),
}, (t) => [index("rs_messages_room").on(t.code, t.id)]);

export const queue = pgTable("rs_queue", {
  id: serial("id").primaryKey(),
  code: text("code").notNull().references(() => rooms.code, { onDelete: "cascade" }),
  userId: integer("user_id").notNull().references(() => users.id, { onDelete: "cascade" }),
  track: jsonb("track").$type<SharedTrack>().notNull(),
}, (t) => [index("rs_queue_room").on(t.code, t.id)]);

export const invites = pgTable("rs_invites", {
  toId: integer("to_id").notNull().references(() => users.id, { onDelete: "cascade" }),
  fromId: integer("from_id").notNull().references(() => users.id, { onDelete: "cascade" }),
  code: text("code").notNull().references(() => rooms.code, { onDelete: "cascade" }),
  createdAt: timestamp("created_at", { withTimezone: true }).notNull().defaultNow(),
}, (t) => [primaryKey({ columns: [t.toId, t.code] })]);
