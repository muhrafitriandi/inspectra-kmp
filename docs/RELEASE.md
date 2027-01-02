# Release a version

A release goes to Maven Central. **A published version can't be changed or removed.**

## Once: account, key and secrets

Needs about 20 minutes. Never put any of these values in the repository or in a chat.

### 1. Account

1. Open [central.sonatype.com](https://central.sonatype.com) and sign in **with GitHub**, as `muhrafitriandi`.
2. In the account menu, choose **View Namespaces**. `io.github.muhrafitriandi` should say verified. It comes with a GitHub sign-in.
3. In the account menu, open your account page and choose **Generate User Token**. It gives a username and a password, which aren't the ones you sign in with. Keep the page open for step 3.

### 2. Signing key

On your own computer, with [GnuPG](https://gnupg.org) (`brew install gnupg` on a Mac). The name and the address in a key are public for good, so use GitHub's private address, from [your email settings](https://github.com/settings/emails):

```bash
gpg --quick-generate-key "muhrafitriandi <ID+muhrafitriandi@users.noreply.github.com>" rsa4096 sign 3y
```

Choose a password when it asks. Then look up the key's id, the long line of letters and digits:

```bash
gpg --list-secret-keys
```

Publish the public half, so that Maven Central can check the signatures:

```bash
gpg --keyserver keyserver.ubuntu.com --send-keys KEY_ID
```

Copy the secret half (on a Mac):

```bash
gpg --armor --export-secret-keys KEY_ID | pbcopy
```

Keep a copy of the key and its password in your password manager.

### 3. Secrets

In this repository: [Settings → Secrets and variables → Actions](https://github.com/muhrafitriandi/inspectra-kmp/settings/secrets/actions) → **New repository secret**, four times:

| Name | Value |
| --- | --- |
| `MAVEN_CENTRAL_USERNAME` | The token's username |
| `MAVEN_CENTRAL_PASSWORD` | The token's password |
| `SIGNING_KEY` | The whole copied text, with its `BEGIN` and `END` lines |
| `SIGNING_PASSWORD` | The key's password |

### 4. Rehearsal

Run the **Release** workflow on `main` (Actions tab), without ticking **publish**. It uploads everything and publishes nothing. Then open [Deployments](https://central.sonatype.com/publishing/deployments): the upload should say validated. Choose **Drop**, or the same version can't be uploaded again by the release.

## Each release

1. Set `version` in `gradle.properties` and merge that.
2. Run the **iOS** workflow on `main`.
3. Run the **Release** workflow on `main` with **publish** ticked, or:

   ```bash
   gh workflow run release.yml --ref main -f publish=true
   ```

The workflow runs every check of a pull request, publishes, and creates the tag and a GitHub release with notes. After that it takes up to half an hour until apps can download it. It refuses a branch other than `main`, and a version that has a tag already.

Pushing a tag such as `v0.1.0` on `main` does the same. The tag must fit the version.

If the Publish step fails, look at [Deployments](https://central.sonatype.com/publishing/deployments). An upload that failed there isn't public: drop it, fix the cause, and run the failed job again.

When the version in `gradle.properties` has a dash, as in `0.1.0-alpha01`, GitHub marks the release as a pre-release.
