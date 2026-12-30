import { createHash, randomBytes, scrypt, timingSafeEqual } from "node:crypto";
import { and, eq, gt } from "drizzle-orm";
import { db } from "@/db";
import { sessions, users } from "@/db/schema";

export class ApiError extends Error {
  constructor(public status: number, message: string) {
    super(message);
  }
}

const derive = (password: string, salt: Buffer) =>
  new Promise<Buffer>((resolve, reject) => scrypt(password, salt, 32, (error, key) => (error ? reject(error) : resolve(key))));

export async function hashPassword(password: string) {
  const salt = randomBytes(16);
  return `${salt.toString("hex")}:${(await derive(password, salt)).toString("hex")}`;
}

export async function checkPassword(password: string, stored: string) {
  const [salt, key] = stored.split(":");
  const actual = await derive(password, Buffer.from(salt, "hex"));
  return timingSafeEqual(actual, Buffer.from(key, "hex"));
}

const digest = (token: string) => createHash("sha256").update(token).digest("hex");

/** Only the hash of a session token is stored. */
export async function createSession(userId: number) {
  const token = randomBytes(32).toString("base64url");
  await db.insert(sessions).values({ tokenHash: digest(token), userId, expiresAt: new Date(Date.now() + 90 * 86_400_000) });
  return token;
}

const bearer = (request: Request) => request.headers.get("authorization")?.replace(/^Bearer\s+/i, "") ?? "";

export async function requireUser(request: Request) {
  const token = bearer(request);
  if (!token) throw new ApiError(401, "Sign in first");
  const [row] = await db
    .select({ user: users })
    .from(sessions)
    .innerJoin(users, eq(users.id, sessions.userId))
    .where(and(eq(sessions.tokenHash, digest(token)), gt(sessions.expiresAt, new Date())));
  if (!row) throw new ApiError(401, "Your session ended. Sign in again.");
  return row.user;
}

export async function endSession(request: Request) {
  await db.delete(sessions).where(eq(sessions.tokenHash, digest(bearer(request))));
}

const buckets = new Map<string, { count: number; reset: number }>();

/** Small in-memory limiter; enough to slow password guessing on a single instance. */
export function rateLimit(key: string, max: number, windowMs: number) {
  const now = Date.now();
  if (buckets.size > 5000) buckets.clear();
  const bucket = buckets.get(key);
  if (!bucket || bucket.reset < now) buckets.set(key, { count: 1, reset: now + windowMs });
  else if (++bucket.count > max) throw new ApiError(429, "Too many attempts. Wait a minute.");
}
