const GITHUB_API =
  "https://api.github.com/repos/toptstudio/WebServer-Android/contents/workers/ratings/ratings.json";
const GITHUB_BRANCH = "Online-Mode";
const ALLOWED_ORIGIN = "https://webserver.toptstudio.xyz";
const API_PATH = "/api/ratings";
const MAX_REVIEW_COUNT = 1000;

function responseJson(body, status = 200, allowOrigin = true) {
  const headers = new Headers({
    "Content-Type": "application/json; charset=utf-8",
    "Cache-Control": "no-store",
    "X-Content-Type-Options": "nosniff",
    "Vary": "Origin"
  });

  if (allowOrigin) {
    headers.set("Access-Control-Allow-Origin", ALLOWED_ORIGIN);
  }

  return new Response(JSON.stringify(body), { status, headers });
}

function githubHeaders(env) {
  if (!env.GITHUB_TOKEN) {
    throw new Error("The GitHub storage token is not configured.");
  }

  return {
    Authorization: `Bearer ${env.GITHUB_TOKEN}`,
    Accept: "application/vnd.github+json",
    "X-GitHub-Api-Version": "2022-11-28",
    "User-Agent": "WebServer-Community-Ratings"
  };
}

function decodeBase64(value) {
  const binary = atob(String(value || "").replace(/\s/g, ""));
  const bytes = Uint8Array.from(binary, (character) => character.charCodeAt(0));
  return new TextDecoder().decode(bytes);
}

function encodeBase64(value) {
  const bytes = new TextEncoder().encode(value);
  let binary = "";

  for (let offset = 0; offset < bytes.length; offset += 0x8000) {
    binary += String.fromCharCode(...bytes.subarray(offset, offset + 0x8000));
  }

  return btoa(binary);
}

async function readRatings(env) {
  const url = `${GITHUB_API}?ref=${encodeURIComponent(GITHUB_BRANCH)}`;
  const result = await fetch(url, {
    headers: githubHeaders(env),
    cache: "no-store"
  });

  if (!result.ok) {
    throw new Error(`GitHub read failed with HTTP ${result.status}.`);
  }

  const file = await result.json();
  const document = JSON.parse(decodeBase64(file.content));

  if (
    document.schemaVersion !== 1 ||
    !Array.isArray(document.reviews) ||
    typeof file.sha !== "string"
  ) {
    throw new Error("The ratings file has an unsupported format.");
  }

  return { document, sha: file.sha };
}

async function writeRatings(env, document, sha) {
  const content = JSON.stringify(document, null, 2) + "\n";
  return fetch(GITHUB_API, {
    method: "PUT",
    headers: {
      ...githubHeaders(env),
      "Content-Type": "application/json"
    },
    body: JSON.stringify({
      message: "Save WebServer community rating",
      content: encodeBase64(content),
      sha,
      branch: GITHUB_BRANCH
    })
  });
}

function publicSummary(document) {
  const reviews = [...document.reviews].sort(
    (left, right) =>
      Date.parse(right.datePublished) - Date.parse(left.datePublished)
  );
  const ratingCount = document.reviews.length;
  const total = document.reviews.reduce(
    (sum, review) => sum + Number(review.ratingValue || 0),
    0
  );

  return {
    ok: true,
    ratingCount,
    reviewCount: ratingCount,
    averageRating:
      ratingCount > 0 ? Math.round((total / ratingCount) * 10) / 10 : null,
    reviews: reviews.slice(0, 10).map((review) => ({
      id: review.id,
      author: review.author,
      ratingValue: review.ratingValue,
      reviewBody: review.reviewBody,
      datePublished: review.datePublished
    }))
  };
}

async function hashClientId(clientId) {
  const digest = await crypto.subtle.digest(
    "SHA-256",
    new TextEncoder().encode(clientId)
  );

  return Array.from(new Uint8Array(digest))
    .map((byte) => byte.toString(16).padStart(2, "0"))
    .join("");
}

function cleanText(value, maximumLength) {
  if (typeof value !== "string") return "";

  return value
    .normalize("NFKC")
    .replace(/[\u0000-\u001F\u007F]/g, " ")
    .replace(/\s+/g, " ")
    .trim()
    .slice(0, maximumLength);
}

async function handlePost(request, env) {
  const contentType = request.headers.get("Content-Type") || "";
  const contentLength = Number(request.headers.get("Content-Length") || 0);

  if (!contentType.toLowerCase().startsWith("application/json")) {
    return responseJson({ ok: false, error: "json_required" }, 415);
  }

  if (contentLength > 6000) {
    return responseJson({ ok: false, error: "request_too_large" }, 413);
  }

  let rawBody;
  try {
    rawBody = await request.text();
  } catch {
    return responseJson({ ok: false, error: "invalid_json" }, 400);
  }

  if (new TextEncoder().encode(rawBody).byteLength > 6000) {
    return responseJson({ ok: false, error: "request_too_large" }, 413);
  }

  let body;
  try {
    body = JSON.parse(rawBody);
  } catch {
    return responseJson({ ok: false, error: "invalid_json" }, 400);
  }

  if (!body || typeof body !== "object" || Array.isArray(body)) {
    return responseJson({ ok: false, error: "invalid_submission" }, 400);
  }

  if (cleanText(body.website, 100)) {
    return responseJson({ ok: false, error: "invalid_submission" }, 400);
  }

  const author = cleanText(body.name, 40);
  const reviewBody = cleanText(body.review, 500);
  const ratingValue = Number(body.rating);
  const clientId = typeof body.clientId === "string" ? body.clientId : "";

  if (author.length < 2) {
    return responseJson({ ok: false, error: "name_required" }, 400);
  }

  if (reviewBody.length < 12) {
    return responseJson({ ok: false, error: "review_too_short" }, 400);
  }

  if (!Number.isInteger(ratingValue) || ratingValue < 1 || ratingValue > 5) {
    return responseJson({ ok: false, error: "invalid_rating" }, 400);
  }

  if (!/^[a-f0-9-]{36}$/i.test(clientId)) {
    return responseJson({ ok: false, error: "invalid_client_id" }, 400);
  }

  if (body.consent !== true) {
    return responseJson({ ok: false, error: "public_consent_required" }, 400);
  }

  const voterHash = await hashClientId(clientId);

  // Re-read the current file before every attempt so concurrent submissions
  // do not silently overwrite each other.
  for (let attempt = 0; attempt < 4; attempt += 1) {
    const { document, sha } = await readRatings(env);

    if (document.reviews.some((review) => review.voterHash === voterHash)) {
      return responseJson(
        { ok: false, code: "already_rated", error: "A rating was already submitted from this browser." },
        409
      );
    }

    if (document.reviews.length >= MAX_REVIEW_COUNT) {
      return responseJson({ ok: false, error: "rating_capacity_reached" }, 507);
    }

    document.reviews.push({
      id: crypto.randomUUID(),
      author,
      ratingValue,
      reviewBody,
      datePublished: new Date().toISOString(),
      voterHash
    });

    const saved = await writeRatings(env, document, sha);

    if (saved.ok) {
      return responseJson(publicSummary(document), 201);
    }

    if (saved.status !== 409 && saved.status !== 422) {
      return responseJson(
        { ok: false, error: "github_storage_unavailable" },
        503
      );
    }
  }

  return responseJson(
    { ok: false, error: "submission_conflict", message: "Please try submitting again." },
    503
  );
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const origin = request.headers.get("Origin");

    if (origin && origin !== ALLOWED_ORIGIN) {
      return responseJson({ ok: false, error: "origin_not_allowed" }, 403, false);
    }

    if (url.pathname !== API_PATH) {
      return new Response("Not found", { status: 404 });
    }

    if (request.method === "OPTIONS") {
      return new Response(null, {
        status: 204,
        headers: {
          "Access-Control-Allow-Origin": ALLOWED_ORIGIN,
          "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
          "Access-Control-Allow-Headers": "Content-Type",
          "Access-Control-Max-Age": "86400",
          "Vary": "Origin"
        }
      });
    }

    try {
      if (request.method === "GET") {
        const { document } = await readRatings(env);
        return responseJson(publicSummary(document));
      }

      if (request.method === "POST") {
        return await handlePost(request, env);
      }

      return responseJson(
        { ok: false, error: "method_not_allowed" },
        405
      );
    } catch (error) {
      console.error("WebServer ratings request failed:", error?.message || error);
      return responseJson(
        { ok: false, error: "ratings_service_unavailable" },
        503
      );
    }
  }
};
