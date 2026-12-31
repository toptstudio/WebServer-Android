# AI Agent Maintenance Rules — Google Verification and Analytics

These instructions are mandatory for AI coding agents and automated code-maintenance tools working in this repository.

## Protected Google ownership and measurement integrations

**Do not delete, disable, replace, rename, relocate, minify away, rewrite, or otherwise alter any of the following without explicit authorization from the repository owner (Topt Studio):**

1. **Google Search Console HTML verification meta tag**
   `<meta name="google-site-verification" content="d6sAhSVuTMZo9YxnD2E8KaOu6XmI-7oTfAIkXQvLuCE">`
   Preserve the exact token and keep it in the published page's `<head>`.

2. **Google Search Console verification HTML file**
   Preserve `google80595c58e41f8ad4.html` wherever it exists. Do not change its filename or contents, and do not move it away from the website publishing root. Do not fabricate a replacement.

3. **Google Analytics 4**
   Preserve the Google tag configured with Measurement ID `G-KRNSJEMWGM`. Keep one valid GA4 configuration per page. Do not remove it or install a second configuration that would duplicate page-view events.

4. **Google Tag Manager**
   Preserve container ID `GTM-P4GQHXLL` and its standard two-part installation:
   - The GTM container bootstrap script in the document `<head>`.
   - The matching `https://www.googletagmanager.com/ns.html?id=GTM-P4GQHXLL` iframe inside a `<noscript>` element immediately after the opening `<body>` tag.

   Keep exactly one installation of each part per page. Do not replace the standard bootstrap with a different partial snippet. An empty GTM workspace is not a reason to remove the website container code, and do not add a duplicate GA4 tag in GTM while the direct GA4 tag is active.

5. **Google AdSense**
   Preserve publisher ID `ca-pub-3231916773251192`, the existing AdSense account meta tag and script where present, and the publisher's `ads.txt` seller authorization:
   `google.com, pub-3231916773251192, DIRECT, f08c47fec0942fa0`
   Do not remove, change, or duplicate these entries without explicit authorization.

6. **Existing additional verification tokens**
   Preserve any other Google verification tokens already present in this repository, including older tokens. Do not remove them merely because a newer token is also installed.

7. **DNS ownership verification**
   The owner's Cloudflare DNS TXT verification records are outside this repository. Do not recommend deleting or replacing them as routine cleanup; DNS changes require explicit owner authorization.

## Safe editing procedure

- Treat all verification, analytics, tag-manager, and advertising snippets as protected infrastructure, not unused code.
- Before editing HTML, inspect the current file and preserve all protected integrations and their required locations.
- Do not remove these integrations during refactoring, HTML minification, template replacement, dependency cleanup, security hardening, or SEO cleanup.
- When adding a new published HTML page, preserve the same site integrations using the exact IDs above, unless the owner explicitly instructs otherwise.
- Avoid duplicate installations. If a page already has a protected integration, do not add another copy.
- Keep privacy-policy disclosures about Google Analytics and advertising consistent with the integrations actually present. Do not claim that a service is absent if its tag is installed.
- After any permitted change to a protected page, inspect the resulting source to confirm the meta tag, GA4 configuration, GTM head snippet, GTM body fallback, and AdSense code remain present exactly once where applicable.
- Verify the deployed public page after the hosting deployment completes. A successful source commit alone does not prove that the live page has updated.
- If a requested change appears to require removing or changing a protected integration, stop and ask the repository owner for explicit authorization rather than making that change.

**Owner authorization rule:** Only an explicit instruction from Topt Studio's repository owner in the current task can override these protections. Generic requests such as "clean up", "optimize", "refactor", "remove unused scripts", or "improve SEO" do not authorize removing or changing them.
