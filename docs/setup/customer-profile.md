# Customer profile (#83)

See the [browser contract](../api-contract/Team12_API_Contract_Internal.md#ep-profile-get) and
[account setup](account-security.md). All three routes require a CUSTOMER bearer. Use the browser
origin and CSRF header on writes. The request principal supplies the owner.

- GET /customers/me returns phone, residence, birthday, masked passport and a short-lived avatar URL.
  Local registration accepts an optional `passportNumber` of at most 32 Unicode code points as submitted.
  This application limit bounds the encrypted value without imposing a country-specific format.
  Longer values return 400 `VALIDATION_FAILED` with field `passportNumber` and issue `too_long`.
  Omitted, null or blank values within the limit leave the passport absent. It is read-only after registration.
  A passport of four characters or fewer is fully masked to prevent returning the complete identifier.
  An absent passport returns JSON null. An unreadable record fails with 503 instead of hiding data loss.
- PUT /customers/me is a partial update. Use a phone object containing callingCode and number, a
  countryOfResidence from GET /countries, or both. An empty object reads back the saved profile.
  A duplicate phone rolls back the country change too. The response uses a snapshot taken under
  the row lock. Passport masking and URL signing happen after commit. If either fails, the response
  can be 503 even though the edit was saved. After a 503 or lost reply, read GET /customers/me
  again before deciding whether another edit is necessary. Keep unsaved form values for comparison.
- POST /customers/me/avatar takes one multipart file named file. Let the browser generate the boundary.
  Static JPEG or PNG only, up to 5 MiB. The request including multipart framing must fit 6 MiB.
  Send a nonblank file name ending in .jpg, .jpeg or .png (case insensitive), even for a cropped blob.
  A missing name returns 400. A name like `blob` or a suffix that disagrees with the image returns 415.
  The server also checks the content type, signature and decoded image. It generates its own storage key.
  The backend checks dimensions before reading pixels, honours orientation, crops the centre, flattens
  transparency and writes a metadata-free 256 × 256 JPEG at 0.85 quality, capped at 256 KiB.
  A single application instance allows two concurrent decodes. A busy decoder returns 503
  PROFILE_DEPENDENCY_UNAVAILABLE with a one-second Retry-After before any object write.
  JPEG MIME aliases image/jpg and image/pjpeg still require a matching name and a valid JPEG.
  Only re-encoded pixels survive, including when a camera adds padding after the end marker.
  A renamed GIF, WebP or recognisable SVG returns 415 even with generic MIME. Damaged images and
  unrecognisable bytes return 422. Neither response creates an object.

RustFS is private. The backend writes through S3_ENDPOINT on the internal network. S3_PUBLIC_ENDPOINT
must be reachable by the browser, including scheme and port, before signing. Compose defaults to the
published localhost port. Set an external HTTPS origin for deployment. A presigned GET lasts 15 minutes.
Never log the signed URL. Refresh the profile to get a new one. See the
[AWS presigning guide](https://docs.aws.amazon.com/sdk-for-java/latest/developer-guide/examples-s3-presign.html).

Every upload uses a fresh key. The SDK limits the RustFS PUT to five seconds across all attempts
for the processed JPEG (at most 256 KiB). A timeout follows the same 503 recovery path as an
unavailable store. If RustFS loses the PUT response, SQL has never seen the key, so
the backend attempts to delete only this new object. Once the PUT succeeds, PostgreSQL locks the
owner and replaces the pointer. A confirmed rollback triggers cleanup of the new object. A confirmed
commit triggers cleanup of the previous one. If commit is uncertain, keep both and read the profile
again before retrying. Each delete has a two-second SDK timeout and is best effort. A late PUT or
a failed delete can still leave an orphan. There is no distributed transaction or automatic sweep.

An invalid multipart form gives 400 and oversized requests give 413. A server-side I/O failure
while parsing the form gives 503 `PROFILE_DEPENDENCY_UNAVAILABLE`. Check temporary storage and
permissions before retrying. Never send local file paths back to the browser.

The browser receives one `Retry-After: 1` header on a profile dependency 503, including a busy decoder,
temporary storage failure or uncertain database commit. Wait at least one second. For an uncertain edit
or upload, fetch `GET /customers/me` to check what was saved before offering a manual retry. Do not replay
the write automatically. Fix malformed or oversized uploads before resubmitting.

## Reproduce

Run `./mvnw -B clean verify` from backend with JDK 25 and Docker. AuthFlowTest covers authorization,
field rejection, conflict rollback, a simulated lost PUT response and rollback after a SQL write.
The store is mocked in these failure tests. AvatarProcessorTest covers image
handling. ProfileFailureTest distinguishes a failed transaction start from an uncertain commit.

For integration, start the local stack following the [Docker guide](docker-guide.md) and authenticate
an active test customer. Check that the saved URL loads with no extra headers, removing the query
denies access and two uploads use different object keys. Test empty, oversized, unsupported and
corrupt files for HTTP 400, 413, 415 and 422. Check GET /customers/me again after a failure.
