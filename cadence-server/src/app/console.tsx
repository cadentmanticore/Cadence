"use client";

import { useCallback, useEffect, useState, type FormEvent } from "react";

type Friend = { username: string; name: string; listening: { title: string; artist: string } | null };
type Social = { friends: Friend[]; sent: string[]; requests: { username: string; name: string }[] };

const field = "w-full rounded-xl border border-white/10 bg-black/30 px-4 py-3 outline-none focus:border-violet-400";
const primary = "rounded-xl bg-violet-500 px-5 py-3 font-bold text-white hover:bg-violet-400 disabled:opacity-50";
const quiet = "rounded-xl bg-white/10 px-4 py-2 text-sm font-semibold hover:bg-white/15";

export default function Console() {
  const [token, setToken] = useState("");
  const [me, setMe] = useState("");
  const [social, setSocial] = useState<Social>({ friends: [], sent: [], requests: [] });
  const [note, setNote] = useState("");
  const [creating, setCreating] = useState(true);
  const [busy, setBusy] = useState(false);

  const api = useCallback(async (path: string, body?: unknown, auth = token) => {
    const response = await fetch(`/api/resonance/${path}`, {
      method: body === undefined ? "GET" : "POST",
      headers: auth ? { Authorization: `Bearer ${auth}` } : {},
      body: body === undefined ? undefined : JSON.stringify(body),
    });
    const data = await response.json();
    if (!response.ok) throw new Error(data.error ?? "Request failed");
    return data;
  }, [token]);

  const load = useCallback(async (auth: string) => {
    try {
      const account = await api("me", undefined, auth);
      setMe(account.user.name);
      setToken(auth);
      setSocial(await api("friends", undefined, auth));
    } catch {
      localStorage.removeItem("resonance");
    }
  }, [api]);

  useEffect(() => {
    const saved = localStorage.getItem("resonance");
    // eslint-disable-next-line react-hooks/set-state-in-effect -- restores the saved session once on mount
    if (saved) void load(saved);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  async function run(action: () => Promise<void>) {
    setBusy(true);
    setNote("");
    try {
      await action();
    } catch (error) {
      setNote(error instanceof Error ? error.message : "Something went wrong");
    }
    setBusy(false);
  }

  function signIn(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const values = Object.fromEntries(new FormData(event.currentTarget));
    void run(async () => {
      const result = await api(creating ? "auth/register" : "auth/login", values, "");
      localStorage.setItem("resonance", result.token);
      await load(result.token);
    });
  }

  function submit(event: FormEvent<HTMLFormElement>, path: string, done: (data: { room?: { code: string } }) => string) {
    event.preventDefault();
    const form = event.currentTarget;
    const data = new FormData(form);
    const body = { ...Object.fromEntries(data), isPublic: data.get("isPublic") === "on", guestsControl: data.get("guestsControl") === "on" };
    void run(async () => {
      const result = await api(path, body);
      form.reset();
      setNote(done(result));
      setSocial(await api("friends"));
    });
  }

  if (!token) {
    return (
      <form onSubmit={signIn} className="mt-12 max-w-md space-y-3 rounded-3xl bg-white/5 p-6">
        <h2 className="text-xl font-bold">{creating ? "Create your account" : "Sign in"}</h2>
        <input className={field} name="username" placeholder="Username" autoComplete="username" required minLength={3} maxLength={24} />
        {creating && <input className={field} name="name" placeholder="Display name" maxLength={40} />}
        <input className={field} name="password" type="password" placeholder="Password (8 or more)" autoComplete={creating ? "new-password" : "current-password"} required minLength={8} />
        <button className={`${primary} w-full`} disabled={busy}>{creating ? "Create account" : "Sign in"}</button>
        <button type="button" className="text-sm text-violet-300" onClick={() => { setCreating(!creating); setNote(""); }}>
          {creating ? "I already have an account" : "Create a new account"}
        </button>
        <p role="status" className="text-sm text-rose-300">{note}</p>
      </form>
    );
  }

  return (
    <section className="mt-12 rounded-3xl bg-white/5 p-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h2 className="text-xl font-bold">Hello, {me}</h2>
        <div className="flex gap-2">
          <button className={quiet} onClick={() => run(async () => setSocial(await api("friends")))}>Refresh</button>
          <button className={quiet} onClick={() => run(async () => { await api("auth/logout", {}); localStorage.removeItem("resonance"); setToken(""); })}>Sign out</button>
        </div>
      </div>
      <p role="status" className="mt-2 min-h-5 text-sm text-violet-300">{note}</p>
      <div className="mt-3 grid gap-8 md:grid-cols-2">
        <form className="space-y-3" onSubmit={(e) => submit(e, "rooms", (d) => `Room ready. Join it in the app with code ${d.room?.code}`)}>
          <h3 className="font-bold">New room</h3>
          <input className={field} name="name" placeholder="Room name" maxLength={60} />
          <input className={field} name="password" type="password" placeholder="Password (optional)" />
          <label className="flex gap-2 text-sm"><input type="checkbox" name="isPublic" /> List publicly</label>
          <label className="flex gap-2 text-sm"><input type="checkbox" name="guestsControl" /> Guests can control playback</label>
          <button className={primary} disabled={busy}>Create room</button>
        </form>
        <div>
          <h3 className="font-bold">Friends</h3>
          <form className="mt-3 flex gap-2" onSubmit={(e) => submit(e, "friends/add", () => "Request sent")}>
            <input className={field} name="username" placeholder="Friend's username" required />
            <button className={primary} disabled={busy}>Add</button>
          </form>
          <ul className="mt-4 space-y-2">
            {social.requests.map((r) => (
              <li key={r.username} className="flex items-center justify-between">
                <span>{r.name} wants to be friends</span>
                <button className={quiet} onClick={() => run(async () => { await api("friends/add", { username: r.username }); setSocial(await api("friends")); })}>Accept</button>
              </li>
            ))}
            {social.friends.map((f) => (
              <li key={f.username} className="rounded-xl bg-black/30 px-4 py-3">
                <strong>{f.name}</strong> <span className="text-zinc-500">@{f.username}</span>
                <div className="text-sm text-zinc-400">{f.listening ? `Listening to ${f.listening.title} · ${f.listening.artist}` : "Quiet right now"}</div>
              </li>
            ))}
            {social.friends.length === 0 && social.requests.length === 0 && <li className="text-sm text-zinc-500">No friends yet. Add someone by username.</li>}
          </ul>
        </div>
      </div>
    </section>
  );
}
