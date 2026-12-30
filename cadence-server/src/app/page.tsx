import { publicRooms, stats } from "@/server/resonance";
import { ensureSchema } from "@/server/setup";
import Console from "./console";

export const dynamic = "force-dynamic";

export default async function HomePage() {
  await ensureSchema();
  const [numbers, rooms] = await Promise.all([stats(), publicRooms()]);

  return (
    <main className="mx-auto max-w-5xl px-5 py-10">
      <header className="flex items-center gap-3">
        <span aria-hidden className="grid h-11 w-11 place-items-center rounded-2xl bg-gradient-to-br from-violet-400 to-fuchsia-500 text-lg font-black text-white">C</span>
        <span className="text-xl font-extrabold tracking-tight">Cadence</span>
      </header>

      <section className="mt-14">
        <h1 className="max-w-2xl text-4xl font-extrabold leading-tight tracking-tight sm:text-6xl">Listen together, wherever you are.</h1>
        <p className="mt-4 max-w-xl text-zinc-400">
          This is your Resonance server. Enter its address in the app under Listen together, create an account, and share a room.
          Songs are never streamed from here, only what is playing and when.
        </p>
        <dl className="mt-8 flex gap-10">
          <div><dt className="text-sm text-zinc-500">Accounts</dt><dd className="text-3xl font-extrabold">{numbers.users}</dd></div>
          <div><dt className="text-sm text-zinc-500">Live rooms</dt><dd className="text-3xl font-extrabold">{numbers.liveRooms}</dd></div>
        </dl>
      </section>

      <Console />

      <section className="mt-14">
        <h2 className="text-xl font-bold">Public rooms</h2>
        {rooms.length === 0 ? (
          <p className="mt-3 text-zinc-500">No public room is playing right now. Start one from the app.</p>
        ) : (
          <ul className="mt-4 grid gap-3 sm:grid-cols-2">
            {rooms.map((room) => (
              <li key={room.code} className="rounded-2xl bg-white/5 p-5">
                <div className="flex justify-between gap-3">
                  <strong>{room.name}</strong>
                  <code className="text-violet-300">{room.code}</code>
                </div>
                <p className="mt-1 text-sm text-zinc-400">
                  {room.track ? `${room.track.title} · ${room.track.artist}` : "Nothing playing yet"} · {room.listeners} listening{room.locked ? " · password" : ""}
                </p>
              </li>
            ))}
          </ul>
        )}
      </section>
    </main>
  );
}
