# How to Verify a Galaxio Image and Pin It in CI

Use this guide before you put a Galaxio image into a pipeline: check that the image was built by the workflows of [docker-images](https://github.com/galax-io/docker-images), and make the pipeline run exactly the image that you checked.

## Prerequisites

- [`cosign`](https://docs.sigstore.dev/cosign/system_config/installation/) 3
- Docker with `buildx`

## 1. Get the Digest of the Release

A tag is a name, a digest is the content. Take the digest of the release that your pipeline names, here the image of [Run a Load Test in CI](run-in-ci.md):

```bash
IMAGE=galaxioteam/gatling-sbt-runtime
DIGEST=$(docker buildx imagetools inspect "$IMAGE:17-0.12.0" --format '{{.Manifest.Digest}}')
echo "$DIGEST"
```

It prints `sha256:` and 64 characters.

## 2. Verify the Signature of That Digest

```bash
cosign verify \
  --certificate-oidc-issuer https://token.actions.githubusercontent.com \
  --certificate-identity-regexp '^https://github.com/galax-io/docker-images/\.github/workflows/' \
  "$IMAGE@$DIGEST"
```

A verified image ends with exit code 0 after the list of checks:

```text
The following checks were performed on each of these signatures:
  - The cosign claims were validated
  - Existence of the claims in the transparency log was verified offline
  - The code-signing certificate was verified using trusted certificate authority certificates
```

Keep `--certificate-identity-regexp`: it is what says who built the image. An image that anyone else signed, or that nobody signed, ends with an error and a non-zero exit code.

## 3. Pin the Digest in the Pipeline

Put the digest after the tag. Docker pulls by the digest, and the tag stays for the reader.

**GitHub Actions**, in `.github/workflows/load-test.yml`:

```yaml
    container:
      image: galaxioteam/gatling-sbt-runtime:17-0.12.0@sha256:<digest>
      options: --user root
```

**GitLab CI**, in `.gitlab-ci.yml`:

```yaml
  image:
    name: galaxioteam/gatling-sbt-runtime:17-0.12.0@sha256:<digest>
    entrypoint: [""]
```

## Move to a New Release

Change the tag and the digest together, with steps 1 to 3. A new tag with the old digest still runs the old image.

## Next Steps

- [Run a Load Test in CI](run-in-ci.md)
- [Verify a published image](https://github.com/galax-io/docker-images/blob/main/docs/how-to/verify-images.md) in docker-images: the SBOM and the build provenance of the same image
