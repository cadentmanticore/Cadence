import { randomInt } from "node:crypto";
import { and, asc, count, desc, eq, gt, inArray, lt, sql } from "drizzle-orm";
import { db } from "@/db";
import { friends, invites, members, messages, queue, rooms, users, type SharedTrack } from "@/db/schema";
import { ApiError, checkPassword, createSession, endSession, hashPassword, rateLimit, requireUser } from "./auth";

type Body = Record<string, unknown>;
type User = typeof users.$inferSelect;
type Room = typeof rooms.$inferSelect;

const ONLINE_MS = 20_000;

const text = (value: unknown, max: number, label: string, min = 1) => {
  const out = typeof value === "string" ? value.trim() : "";
  if (out.length < min || out.length > max) throw new ApiError(400, `${label} must be ${min} to ${max} characters`);
  return out;
};

function track(value: unknown): SharedTrack | null {
  if (!value || typeof value !== "object") return null;
  const t = value as Body;
  const id = typeof t.id === "string" ? t.id.slice(0, 600) : "";
  const title = typeof t.title === "string" ? t.title.slice(0, 200) : "";
  // Files on someone's phone mean nothing to other listeners, and links must stay catalogue ids.
  if (!id || !title || id.startsWith("local:") || id.startsWith("rad:") || id.startsWith("sub:")) return null;
  const art = typeof t.art === "string" && t.art.startsWith("https://") ? t.art.slice(0, 600) : null;
  return { id, title, artist: typeof t.artist === "string" ? t.artist.slice(0, 200) : "", art, durationSec: Number(t.durationSec) || 0 };
}

const profile = (u: User) => ({ username: u.username, name: u.name, shareActivity: u.shareActivity, acceptRequests: u.acceptRequests });

async function findUser(username: unknown) {
  const [user] = await db.select().from(users).where(eq(users.username, text(username, 24, "Username").toLowerCase()));
  if (!user) throw new ApiError(404, "No one has that username");
  return user;
}

async function findRoom(code: string) {
  const [room] = await db.select().from(rooms).where(eq(rooms.code, code.toUpperCase()));
  if (!room) throw new ApiError(404, "That room has closed");
  return room;
}

async function membership(room: Room, user: User) {
  const [m] = await db.select().from(members).where(and(eq(members.code, room.code), eq(members.userId, user.id)));
  if (!m) throw new ApiError(403, "Join the room first");
  if (m.banned) throw new ApiError(403, "The host removed you from this room");
  return m;
}

const roomInfo = (room: Room, user: User) => ({
  code: room.code,
  name: room.name,
  isPublic: room.isPublic,
  locked: room.passwordHash !== null,
  guestsControl: room.guestsControl,
  isHost: room.hostId === user.id,
  canControl: room.hostId === user.id || room.guestsControl,
});

export async function publicRooms() {
  const fresh = new Date(Date.now() - 120_000);
  return db
    .select({ code: rooms.code, name: rooms.name, track: rooms.track, listeners: count(members.userId), locked: sql<boolean>`${rooms.passwordHash} is not null` })
    .from(rooms)
    .leftJoin(members, and(eq(members.code, rooms.code), gt(members.seenAt, new Date(Date.now() - ONLINE_MS))))
    .where(and(eq(rooms.isPublic, true), gt(rooms.activeAt, fresh)))
    .groupBy(rooms.code)
    .orderBy(desc(count(members.userId)))
    .limit(30);
}

export async function stats() {
  const [[u], [r]] = await Promise.all([
    db.select({ n: count() }).from(users),
    db.select({ n: count() }).from(rooms).where(gt(rooms.activeAt, new Date(Date.now() - 120_000))),
  ]);
  return { users: u.n, liveRooms: r.n };
}

export async function handle(request: Request, path: string[], body: Body): Promise<unknown> {
  const method = request.method;
  const route = `${method} ${path.join("/")}`;
  const ip = request.headers.get("x-forwarded-for")?.split(",")[0].trim() ?? "local";

  if (route === "GET info") return { name: "cadence-server", protocol: 1, ...(await stats()) };

  if (route === "POST auth/register") {
    rateLimit(`register:${ip}`, 10, 3_600_000);
    const username = text(body.username, 24, "Username", 3).toLowerCase();
    if (!/^[a-z0-9_.]+$/.test(username)) throw new ApiError(400, "Use letters, numbers, dots and underscores");
    const password = text(body.password, 128, "Password", 8);
    const name = text(body.name || username, 40, "Display name");
    const [user] = await db.insert(users).values({ username, name, passwordHash: await hashPassword(password) }).onConflictDoNothing().returning();
    if (!user) throw new ApiError(409, "That username is taken");
    return { token: await createSession(user.id), user: profile(user) };
  }

  if (route === "POST auth/login") {
    const username = text(body.username, 24, "Username").toLowerCase();
    rateLimit(`login:${ip}:${username}`, 8, 60_000);
    const [user] = await db.select().from(users).where(eq(users.username, username));
    if (!user || !(await checkPassword(text(body.password, 128, "Password"), user.passwordHash))) {
      throw new ApiError(401, "Wrong username or password");
    }
    return { token: await createSession(user.id), user: profile(user) };
  }

  const user = await requireUser(request);

  if (route === "POST auth/logout") {
    await endSession(request);
    return { ok: true };
  }
  if (route === "GET me") return { user: profile(user) };
  if (route === "POST me") {
    const [next] = await db
      .update(users)
      .set({
        name: body.name === undefined ? user.name : text(body.name, 40, "Display name"),
        shareActivity: typeof body.shareActivity === "boolean" ? body.shareActivity : user.shareActivity,
        acceptRequests: typeof body.acceptRequests === "boolean" ? body.acceptRequests : user.acceptRequests,
        nowPlaying: body.shareActivity === false ? null : user.nowPlaying,
      })
      .where(eq(users.id, user.id))
      .returning();
    return { user: profile(next) };
  }
  if (route === "DELETE me") {
    await db.delete(users).where(eq(users.id, user.id));
    return { ok: true };
  }

  if (route === "POST activity") {
    await db.update(users).set({ nowPlaying: user.shareActivity ? track(body.track) : null, nowAt: new Date() }).where(eq(users.id, user.id));
    return { ok: true };
  }

  if (route === "GET friends") {
    const mine = await db.select({ accepted: friends.accepted, u: users }).from(friends).innerJoin(users, eq(users.id, friends.friendId)).where(eq(friends.userId, user.id));
    const asking = await db.select({ u: users }).from(friends).innerJoin(users, eq(users.id, friends.userId)).where(and(eq(friends.friendId, user.id), eq(friends.accepted, false)));
    const invited = await db
      .select({ code: invites.code, from: users.username, room: rooms.name })
      .from(invites)
      .innerJoin(users, eq(users.id, invites.fromId))
      .innerJoin(rooms, eq(rooms.code, invites.code))
      .where(and(eq(invites.toId, user.id), gt(invites.createdAt, new Date(Date.now() - 3_600_000))));
    return {
      friends: mine.filter((f) => f.accepted).map(({ u }) => ({
        username: u.username,
        name: u.name,
        listening: u.shareActivity && u.nowAt && Date.now() - u.nowAt.getTime() < 8 * 60_000 ? u.nowPlaying : null,
      })),
      sent: mine.filter((f) => !f.accepted).map(({ u }) => u.username),
      requests: asking.map(({ u }) => ({ username: u.username, name: u.name })),
      invites: invited,
    };
  }
  if (route === "POST friends/add") {
    rateLimit(`friend:${user.id}`, 20, 60_000);
    const other = await findUser(body.username);
    if (other.id === user.id) throw new ApiError(400, "That's you");
    const [reverse] = await db.select().from(friends).where(and(eq(friends.userId, other.id), eq(friends.friendId, user.id)));
    if (!reverse && !other.acceptRequests) throw new ApiError(403, "They aren't accepting requests");
    await db.insert(friends).values({ userId: user.id, friendId: other.id, accepted: !!reverse }).onConflictDoNothing();
    if (reverse) {
      await db.update(friends).set({ accepted: true }).where(and(eq(friends.userId, other.id), eq(friends.friendId, user.id)));
      await db.update(friends).set({ accepted: true }).where(and(eq(friends.userId, user.id), eq(friends.friendId, other.id)));
    }
    return { ok: true };
  }
  if (route === "POST friends/remove") {
    const other = await findUser(body.username);
    await db.delete(friends).where(and(eq(friends.userId, user.id), eq(friends.friendId, other.id)));
    await db.delete(friends).where(and(eq(friends.userId, other.id), eq(friends.friendId, user.id)));
    return { ok: true };
  }

  if (route === "GET rooms") return { rooms: await publicRooms() };
  if (route === "POST rooms") {
    rateLimit(`room:${user.id}`, 10, 600_000);
    // Rooms nobody has touched for a day are cleared away.
    await db.delete(rooms).where(lt(rooms.activeAt, new Date(Date.now() - 86_400_000)));
    const letters = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    const code = Array.from({ length: 8 }, () => letters[randomInt(letters.length)]).join("");
    const password = typeof body.password === "string" && body.password ? text(body.password, 64, "Room password", 4) : null;
    const [room] = await db
      .insert(rooms)
      .values({
        code,
        name: text(body.name || `${user.name}'s room`, 60, "Room name"),
        hostId: user.id,
        isPublic: body.isPublic === true,
        guestsControl: body.guestsControl === true,
        passwordHash: password ? await hashPassword(password) : null,
      })
      .returning();
    await db.insert(members).values({ code, userId: user.id });
    return { room: roomInfo(room, user) };
  }

  if (path[0] === "rooms" && path.length === 3 && method === "POST") {
    const room = await findRoom(path[1]);
    const action = path[2];
    const host = room.hostId === user.id;

    if (action === "join") {
      rateLimit(`join:${user.id}`, 15, 60_000);
      const [existing] = await db.select().from(members).where(and(eq(members.code, room.code), eq(members.userId, user.id)));
      if (existing?.banned) throw new ApiError(403, "The host removed you from this room");
      const [invite] = await db.select().from(invites).where(and(eq(invites.toId, user.id), eq(invites.code, room.code)));
      if (!existing && !invite && !host && room.passwordHash && !(await checkPassword(String(body.password ?? ""), room.passwordHash))) {
        throw new ApiError(403, "Wrong room password");
      }
      await db.insert(members).values({ code: room.code, userId: user.id }).onConflictDoUpdate({ target: [members.code, members.userId], set: { seenAt: new Date() } });
      return { room: roomInfo(room, user) };
    }

    await membership(room, user);

    if (action === "leave") {
      await db.delete(members).where(and(eq(members.code, room.code), eq(members.userId, user.id)));
      if (host) {
        const [heir] = await db.select().from(members).where(and(eq(members.code, room.code), eq(members.banned, false), gt(members.seenAt, new Date(Date.now() - ONLINE_MS)))).limit(1);
        if (heir) await db.update(rooms).set({ hostId: heir.userId }).where(eq(rooms.code, room.code));
        else await db.delete(rooms).where(eq(rooms.code, room.code));
      }
      return { ok: true };
    }

    if (action === "sync") {
      const now = new Date();
      await db.update(members).set({ seenAt: now }).where(and(eq(members.code, room.code), eq(members.userId, user.id)));
      let current = room;
      const update = body.state as Body | undefined;
      if (update && (host || room.guestsControl)) {
        const [next] = await db
          .update(rooms)
          .set({
            track: track(update.track),
            playing: update.playing === true,
            positionMs: Math.max(0, Math.round(Number(update.positionMs) || 0)),
            version: sql`${rooms.version} + 1`,
            stateAt: now,
            activeAt: now,
          })
          .where(eq(rooms.code, room.code))
          .returning();
        current = next;
      } else {
        await db.update(rooms).set({ activeAt: now }).where(eq(rooms.code, room.code));
      }
      const people = await db
        .select({ username: users.username, name: users.name, id: users.id })
        .from(members)
        .innerJoin(users, eq(users.id, members.userId))
        .where(and(eq(members.code, room.code), eq(members.banned, false), gt(members.seenAt, new Date(now.getTime() - ONLINE_MS))));
      // If the host vanished, the longest present listener takes over.
      if (!people.some((p) => p.id === current.hostId) && people.length) {
        await db.update(rooms).set({ hostId: people[0].id }).where(eq(rooms.code, room.code));
        current = { ...current, hostId: people[0].id };
      }
      const since = Math.max(0, Number(body.since) || 0);
      const chat = await db
        .select({ id: messages.id, from: users.name, username: users.username, body: messages.body })
        .from(messages)
        .innerJoin(users, eq(users.id, messages.userId))
        .where(and(eq(messages.code, room.code), gt(messages.id, since)))
        .orderBy(desc(messages.id))
        .limit(50);
      const upNext = await db.select({ id: queue.id, track: queue.track, by: users.username }).from(queue).innerJoin(users, eq(users.id, queue.userId)).where(eq(queue.code, room.code)).orderBy(asc(queue.id)).limit(50);
      return {
        room: roomInfo(current, user),
        state: {
          track: current.track,
          playing: current.playing,
          // The position is projected to this instant so listeners don't depend on their own clocks.
          positionMs: current.positionMs + (current.playing ? now.getTime() - current.stateAt.getTime() : 0),
          version: current.version,
        },
        members: people.map((p) => ({ username: p.username, name: p.name, host: p.id === current.hostId })),
        messages: chat.reverse(),
        queue: upNext,
      };
    }

    if (action === "chat") {
      rateLimit(`chat:${user.id}`, 20, 15_000);
      await db.insert(messages).values({ code: room.code, userId: user.id, body: text(body.text, 500, "Message") });
      return { ok: true };
    }
    if (action === "queue") {
      const item = track(body.track);
      if (!item) throw new ApiError(400, "That song can't be shared");
      const [{ n }] = await db.select({ n: count() }).from(queue).where(eq(queue.code, room.code));
      if (n >= 100) throw new ApiError(400, "The room queue is full");
      await db.insert(queue).values({ code: room.code, userId: user.id, track: item });
      return { ok: true };
    }
    if (action === "unqueue") {
      if (!host && !room.guestsControl) throw new ApiError(403, "Only the host can change the queue");
      await db.delete(queue).where(and(eq(queue.code, room.code), inArray(queue.id, [Number(body.id) || 0])));
      return { ok: true };
    }
    if (action === "invite") {
      const other = await findUser(body.username);
      const [pair] = await db.select().from(friends).where(and(eq(friends.userId, user.id), eq(friends.friendId, other.id), eq(friends.accepted, true)));
      if (!pair) throw new ApiError(403, "You can only invite friends");
      await db.insert(invites).values({ toId: other.id, fromId: user.id, code: room.code }).onConflictDoUpdate({ target: [invites.toId, invites.code], set: { createdAt: new Date() } });
      return { ok: true };
    }
    if (action === "kick" || action === "host") {
      if (!host) throw new ApiError(403, "Only the host can do that");
      const other = await findUser(body.username);
      if (other.id === user.id) throw new ApiError(400, "That's you");
      if (action === "kick") {
        await db.update(members).set({ banned: true }).where(and(eq(members.code, room.code), eq(members.userId, other.id)));
        await db.delete(invites).where(and(eq(invites.code, room.code), eq(invites.toId, other.id)));
      } else {
        await db.update(rooms).set({ hostId: other.id }).where(eq(rooms.code, room.code));
      }
      return { ok: true };
    }
  }

  throw new ApiError(404, "Unknown request");
}
