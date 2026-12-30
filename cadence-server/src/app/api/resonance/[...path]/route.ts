import { ApiError } from "@/server/auth";
import { handle } from "@/server/resonance";
import { ensureSchema } from "@/server/setup";

export const dynamic = "force-dynamic";

async function serve(request: Request, context: { params: Promise<{ path: string[] }> }) {
  try {
    const { path } = await context.params;
    let body: Record<string, unknown> = {};
    if (request.method !== "GET") {
      const raw = await request.text();
      if (raw.length > 20_000) throw new ApiError(413, "Request too large");
      if (raw) {
        try {
          const parsed: unknown = JSON.parse(raw);
          if (parsed && typeof parsed === "object") body = parsed as Record<string, unknown>;
        } catch {
          throw new ApiError(400, "Invalid JSON");
        }
      }
    }
    await ensureSchema();
    return Response.json(await handle(request, path, body));
  } catch (error) {
    if (error instanceof ApiError) return Response.json({ error: error.message }, { status: error.status });
    console.error(error);
    return Response.json({ error: "Server error" }, { status: 500 });
  }
}

export const GET = serve;
export const POST = serve;
export const DELETE = serve;
