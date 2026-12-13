# Contributing to JAXB Tools #

## Pull Requests preferences ##

Organizing pull requests allows us to more readily backport changes and support multiple releases.

* One commit per-PR
* PR rebased to current branch
* PR per-dependency change
* PR per-plugin changes
* PR per-Java JDK source/target changes
* PR per-feature change
* PRs must be signed by GitHub verified GPG or SSH key
* PRs must be reviewed and approved by a jaxb-tools Committer
* PR comments must be in the from of '[#{issuenumber}]' (ie [#319] Update something to do this)

## Code Style

* Spaces for whitespace -- XML spacing will be 2 character indentation and Java code 4. (see .editorconfig)

### Spaces v Tabs rationale

This projects works with data in mulitple file types-- .java, .xml, .xjb, etc.

Yes, using tabs saves in file size. 4-character spacing is the general consensus for Java programming.

However, the general sentiment has moved to 2 spaces for non-code files (.xml, .json, .yaml, etc) and having different whitespace charcaters for different file types is just weird.

## Releasing

Releases are done by the [Release](https://github.com/highsource/jaxb-tools/actions/workflows/release.yml) GitHub Actions workflow. Any committer with write access to the repository can run it, with their own credentials:

* a GPG key, whose public key is on `keyserver.ubuntu.com` or `keys.openpgp.org`
* a [Maven Central user token](https://central.sonatype.com/usertoken) (not the account's login and password), from an account allowed to publish `org.jvnet.jaxb`

1. Export the GPG key as a single line of base64:

   ```bash
   gpg --armor --export-secret-keys KEY_ID | base64 | tr -d '\n'
   ```

2. Actions > Release > Run workflow: select the branch to release, and enter the key and its passphrase. The versions are optional, and a dry run does not need the Maven Central token.
3. Do a dry run first (the default): it builds, tests and signs, but uploads and pushes nothing.
4. Run again with the Maven Central token's username and password, and `dry_run` unchecked. It uploads the artifacts to Maven Central, then pushes the release commits and the tag.
5. Check and publish the deployment on <https://central.sonatype.com/publishing/deployments>.
6. Create the GitHub release from the tag.

Before it builds anything, the workflow checks that the GPG key and passphrase can sign, that the public key is on a key server, that Maven Central accepts the token, that the branch can be pushed to, and that the version is not already tagged or published. Other than the signing, these are only warnings in a dry run. It cannot check that the token is allowed to publish `org.jvnet.jaxb`: that only shows when uploading.

If the workflow fails nothing has been pushed. Drop the deployment from Maven Central, if there is one, and run it again.

### Credentials safety

The GPG key, its passphrase and the Maven Central token are workflow inputs, not GitHub secrets. The workflow masks them in its logs, which are public, but:

* Never run or re-run this workflow with debug logging enabled, nor with the `ACTIONS_RUNNER_DEBUG` or `ACTIONS_STEP_DEBUG` secret or variable set: inputs can then be logged before they are masked.
* Delete the workflow run once the release is done: GitHub keeps its inputs to be able to re-run it.
* After changing the workflow, do a dry run with a throwaway key and dummy Maven Central values, and look for them in the logs, including "Set up job".

### Other branches

GitHub runs the version of the workflow which is in the selected branch. To release a maintenance branch, copy `.github/workflows/release.yml` to it and set the JDK version used by this branch. Its `pom.xml` must not set `pushChanges` for the `maven-release-plugin`, and must use `maven-gpg-plugin` 3.2.0 or later.
