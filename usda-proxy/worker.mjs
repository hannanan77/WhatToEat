const USDA_ORIGIN = "https://api.nal.usda.gov";
const SEARCH_PATH = "/fdc/v1/foods/search";
const DETAILS_PATH = /^\/fdc\/v1\/food\/[1-9][0-9]{0,9}$/;
const DATA_TYPES = ["Foundation", "SR Legacy", "Survey (FNDDS)"];
const MAX_SEARCH_BYTES = 4096;

async function readSearchQuery(request) {
    const reader = request.body?.getReader();
    if (!reader) {
        return null;
    }
    const buffer = new Uint8Array(MAX_SEARCH_BYTES);
    let size = 0;
    while (true) {
        const { done, value } = await reader.read();
        if (done) {
            break;
        }
        if (size + value.length > buffer.length) {
            await reader.cancel();
            return null;
        }
        buffer.set(value, size);
        size += value.length;
    }
    const data = JSON.parse(new TextDecoder("utf-8", { fatal: true }).decode(buffer.subarray(0, size)));
    const query = typeof data?.query === "string" ? data.query.trim() : "";
    return query.length > 0 && query.length <= 256 ? query : null;
}

function error(status, message) {
    return Response.json({ error: message }, { status });
}

export default {
    async fetch(request, env, context) {
        const url = new URL(request.url);
        const isSearch = url.pathname === SEARCH_PATH;
        if (!isSearch && !DETAILS_PATH.test(url.pathname)) {
            return error(404, "Unknown nutrition endpoint.");
        }
        const method = isSearch ? "POST" : "GET";
        if (request.method !== method) {
            return Response.json({ error: "Method not allowed." }, {
                status: 405,
                headers: { Allow: method },
            });
        }
        if (url.search) {
            return error(400, "Query parameters are not supported.");
        }
        if (!env.USDA_API_KEY || !env.USDA_RATE_LIMITER) {
            return error(503, "Nutrition service is not configured.");
        }

        const cacheKey = new URL("/cache/v1" + url.pathname, url.origin);
        let body;
        if (isSearch) {
            let query;
            try {
                query = await readSearchQuery(request);
            } catch {
                return error(400, "Invalid food search body.");
            }
            if (!query) {
                return error(400, "Provide a food search query of 1 to 256 characters.");
            }
            body = JSON.stringify({ query, pageSize: 20, dataType: DATA_TYPES });
            cacheKey.searchParams.set("q", query);
        }
        const cache = caches.default;
        const cached = await cache.match(cacheKey.toString());
        if (cached) {
            return cached;
        }
        const client = request.headers.get("CF-Connecting-IP") || "unknown";
        const { success } = await env.USDA_RATE_LIMITER.limit({ key: client });
        if (!success) {
            return error(429, "Nutrition request limit reached. Try again shortly.");
        }

        try {
            const result = await fetch(USDA_ORIGIN + url.pathname, {
                method,
                headers: {
                    "Accept": "application/json",
                    "Content-Type": "application/json",
                    "X-Api-Key": env.USDA_API_KEY,
                },
                body,
                // Never forward the USDA key to a redirect destination.
                redirect: "manual",
                signal: AbortSignal.timeout(6500),
            });
            if (result.status === 429) {
                return error(429, "USDA request limit reached. Try again later.");
            }
            if (result.status === 404) {
                return error(404, "USDA food was not found.");
            }
            if (!result.ok) {
                return error(502, "USDA FoodData Central returned an error.");
            }
            const response = new Response(result.body, {
                headers: {
                    "Content-Type": "application/json",
                    "Cache-Control": "public, max-age=86400",
                },
            });
            context.waitUntil(cache.put(cacheKey.toString(), response.clone()));
            return response;
        } catch {
            return error(502, "USDA FoodData Central could not be reached.");
        }
    },
};
