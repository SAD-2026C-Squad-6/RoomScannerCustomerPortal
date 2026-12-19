# Customer profile (#83)

See the [browser contract](../api-contract/Team12_API_Contract_Internal.md#ep-profile-get) and
[account setup](account-security.md). All three routes require a CUSTOMER bearer. Use the browser
origin and CSRF header on writes. The request principal supplies the owner.

- GET /customers/me returns phone, residence, birthday, masked passport and a short-lived avatar URL.
  A passport of four characters or fewer is fully masked to prevent returning the complete identifier.
- PUT /customers/me is a partial update. Use a phone object containing callingCode and number, a
  countryOfResidence from GET /countries, or both. An empty object reads back the saved profile.
  A duplicate phone rolls back the country change too.
- POST /customers/me/avatar takes one multipart file named file. Let the browser generate the boundary.
  Static JPEG or PNG only, up to 5 MiB. The request including multipart framing must fit 6 MiB.
  The backend checks dimensions before reading pixels, honours orientation, crops the centre, flattens
  transparency and writes a metadata-free 256 × 256 JPEG at 0.85 quality, capped at 256 KiB.

RustFS is private. The backend writes through S3_ENDPOINT on the internal network. S3_PUBLIC_ENDPOINT
must be reachable by the browser, including scheme and port, before signing. Compose defaults to the
published localhost port. Set an external HTTPS origin for deployment. A presigned GET lasts 15 minutes.
Never log the signed URL. Refresh the profile to get a new one. See the
[AWS presigning guide](https://docs.aws.amazon.com/sdk-for-java/latest/developer-guide/examples-s3-presign.html).

Every upload uses a fresh key. PostgreSQL locks the owner, replaces the pointer, then releases the old
object after commit. A known rollback removes the attempted object. An unknown commit may leave an
orphan. Read the profile again to reconcile before retrying. There is no distributed transaction.

## Reproduce

Run `./mvnw -B clean verify` from backend with JDK 25 and Docker. AuthFlowTest covers authorization,
field rejection, conflict rollback and a simulated store failure. AvatarProcessorTest covers image
handling. ProfileFailureTest distinguishes a failed transaction start from an uncertain commit.

For integration, start the local stack following the [Docker guide](docker-guide.md) and authenticate
an active test customer. Check that the saved URL loads with no extra headers, removing the query
denies access and two uploads use different object keys. Test empty, oversized, unsupported and
corrupt files for HTTP 400, 413, 415 and 422. Check GET /customers/me again after a failure.
