# WebServer community ratings API

This Worker stores each submitted WebServer rating in the public
`workers/ratings/ratings.json` file in this repository. The website reads the saved
records to display the average, review count and recent comments. The homepage
adds `AggregateRating` and individual `Review` data to its existing
`SoftwareApplication` JSON-LD only when real submissions exist.

## Security and privacy

- The GitHub access token is a Worker secret. It is never included in website
  JavaScript or committed to this repository.
- Create a fine-grained GitHub personal access token restricted to
  `toptstudio/WebServer-Android` with **Contents: Read and write** only.
- Do not grant access to other repositories or permissions.
- The form asks for a display name, rating and written review. It does not ask
  for an email address or account login.
- The display name, rating, review text and submission date are public. They
  are stored in the repository's public Git history.
- A random browser identifier is hashed by the Worker and stored only to
  discourage repeat ratings from the same browser profile. It is not an email
  address or account identifier.
- Visitors must confirm that they have used WebServer and agree that their
  review will be public. They should not submit private information.
- This is a lightweight duplicate-submission deterrent, not identity
  verification or a guarantee against deliberate spam.

## One-time deployment setup

In **GitHub → Settings → Secrets and variables → Actions**, add these
repository secrets:

1. `CLOUDFLARE_API_TOKEN`: a Cloudflare API token with Workers Scripts Edit,
   Workers Routes Edit and Zone Read access for the `toptstudio.xyz` zone.
2. `CLOUDFLARE_ACCOUNT_ID`: the Cloudflare account ID that owns the
   `toptstudio.xyz` zone.
3. `RATINGS_GITHUB_TOKEN`: the fine-grained GitHub token described above.

Then open **Actions → Deploy WebServer Ratings API** and run the workflow
from the `Online-Mode` branch. It deploys the Worker, installs
`RATINGS_GITHUB_TOKEN` as the Worker-only secret named `GITHUB_TOKEN`, and
deploys the Worker again.

The configured route is limited to
`https://webserver.toptstudio.xyz/api/ratings`. It does not change the
homepage, Android relay paths, sitemap or robots.txt. The Cloudflare DNS
record for `webserver.toptstudio.xyz` must be proxied through Cloudflare for
a Worker route to receive requests.

## Storage format

The public review records are saved in `workers/ratings/ratings.json`. The Worker
validates input, limits each review to 500 characters, accepts only 1–5 star
ratings, and prevents a second submission from the same stored browser
identifier. GitHub's Contents API uses the file's current SHA and retries
concurrent update conflicts so a new rating does not silently overwrite a
different submission.
