const ROUTES = {
  "/autocomplete": "/api/autocomplete/v4",
  "/place": "/api/place/v4",
  "/geocode": "/api/search/v4",
  "/reverse": "/api/reverse/v4",
  "/route": "/api/route/v4",
  "/matrix": "/api/matrix/v4",
  "/tsp": "/api/tsp/v4"
};

const ALLOWED = {
  "/autocomplete": ["text", "focus", "display_type", "cityId", "distId", "wardId", "circle_center", "circle_radius", "cats", "layers", "admin_new"],
  "/place": ["refid"],
  "/geocode": ["address", "lat", "lng", "focus"],
  "/reverse": ["lat", "lng", "display_type"],
  "/route": ["point", "vehicle", "heading", "capacity", "container_feet", "time", "avoid", "alternative", "annotations", "points_encoded"],
  "/matrix": ["point", "vehicle", "sources", "destinations", "annotations"],
  "/tsp": ["point", "vehicle", "round_trip", "source", "destination"]
};

export default {
  async fetch(request, env) {
    const incoming = new URL(request.url);
    if (request.method !== "GET") {
      return new Response("Method not allowed", { status: 405 });
    }
    const routePath = incoming.pathname.endsWith("/") ? incoming.pathname.slice(0, -1) : incoming.pathname;
    const upstreamPath = ROUTES[routePath];
    if (!upstreamPath) return Response.json({ error: "Unknown VIETMAP endpoint" }, { status: 404 });
    if (!env.VIETMAP_API_KEY) {
      return Response.json({ error: "VIETMAP_API_KEY secret is not configured" }, { status: 500 });
    }

    const upstream = new URL("https://maps.vietmap.vn" + upstreamPath);
    upstream.searchParams.set("apikey", env.VIETMAP_API_KEY);
    const allowed = ALLOWED[routePath] || [];
    for (const key of allowed) {
      for (const value of incoming.searchParams.getAll(key)) {
        upstream.searchParams.append(key, value);
      }
    }

    if (routePath === "/autocomplete" && (incoming.searchParams.get("text") || "").trim().length < 2) {
      return Response.json({ error: "text must contain at least 2 characters" }, { status: 400 });
    }

    try {
      const upstreamResponse = await fetch(upstream.toString(), {
        method: "GET",
        headers: { "Accept": "application/json" },
        signal: AbortSignal.timeout(12000)
      });
      const body = await upstreamResponse.text();
      return new Response(body, {
        status: upstreamResponse.status,
        headers: {
          "Content-Type": upstreamResponse.headers.get("content-type") || "application/json; charset=utf-8",
          "Cache-Control": "no-store",
          "X-Content-Type-Options": "nosniff"
        }
      });
    } catch (error) {
      return Response.json({ error: "VIETMAP upstream request failed", detail: String(error) }, { status: 502 });
    }
  }
};
