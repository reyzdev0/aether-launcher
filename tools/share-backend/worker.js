// Server share Aether (Cloudflare Workers + KV).
// Menyimpan file .aetherpack dengan kode 6 digit selama 7 hari.
//
//   PUT /p/123456  -> simpan (201), 409 kalau kode sudah dipakai, 413 kalau > 5 MB
//   GET /p/123456  -> unduh (200) atau 404
export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const match = url.pathname.match(/^\/p\/(\d{6})$/);
    if (!match) return new Response("Aether share server", { status: 200 });
    const key = match[1];

    if (request.method === "GET") {
      const value = await env.PACKS.get(key, "arrayBuffer");
      return value ? new Response(value) : new Response("not found", { status: 404 });
    }

    if (request.method === "PUT") {
      if (await env.PACKS.get(key)) return new Response("exists", { status: 409 });
      const body = await request.arrayBuffer();
      if (body.byteLength > 5 * 1024 * 1024) return new Response("too large", { status: 413 });
      await env.PACKS.put(key, body, { expirationTtl: 60 * 60 * 24 * 7 });
      return new Response("ok", { status: 201 });
    }

    return new Response("method not allowed", { status: 405 });
  },
};
