"""Builds the docs site for all apps into build/site: the front page, lattice/ and hangr/ (#332).

  python tools/build_site.py              this checkout's pages: a preview, and what a pull request checks
  python tools/build_site.py --released   each guide from its app's latest release: what is published

A guide describes the app people have, so publishing one app's release must not publish pages about the
other's next version. Needs the tags (a full clone) and docs/requirements.txt installed; --released also
asks GitHub which releases are out (gh), because a tag whose release failed has nothing to download.
"""

import io
import json
import os
import pathlib
import re
import shutil
import subprocess
import sys
import tarfile
import tempfile

ROOT = pathlib.Path(__file__).resolve().parent.parent
REPO = os.environ.get("GITHUB_REPOSITORY", "Masked-Kunsiquat/bowerbird")
OWNER, NAME = REPO.split("/")
SITE = f"https://{OWNER.lower()}.github.io/{NAME}/"
# Where each app's guide is configured, and its release tags. Lattice's were plain v* up to 0.5.0.
APPS = {
    "lattice": ("zensical.toml", r"(?:lattice-)?v(\d+)\.(\d+)\.(\d+)"),
    "hangr": ("hangr/zensical.toml", r"hangr-v(\d+)\.(\d+)\.(\d+)"),
}


def git(*args):
    return subprocess.run(["git", "-C", str(ROOT), *args], check=True, capture_output=True).stdout


def release_tags(released):
    """The tags of the releases that are out, or for a preview simply this clone's tags."""
    if not released:
        return git("tag").decode().split()
    command = ["gh", "release", "list", "--repo", REPO, "--limit", "1000", "--exclude-drafts", "--exclude-pre-releases", "--json", "tagName"]
    return [release["tagName"] for release in json.loads(subprocess.run(command, check=True, capture_output=True).stdout)]


def latest(tags, pattern):
    """The newest of the tags that match and its version, by number: v0.10.0 is newer than v0.9.0."""
    found = [(tuple(map(int, m.groups())), t) for t in tags if (m := re.fullmatch(pattern, t))]
    if not found:
        sys.exit(f"No release tag matches {pattern}. Is this a full clone with its tags?")
    version, tag = max(found)
    return tag, "v" + ".".join(map(str, version))


def zensical(config, site_url):
    """Builds one site and returns its folder. Fails on any warning, such as a broken link."""
    text, count = re.subn(r"(?m)^site_url = .*$", f'site_url = "{site_url}"', config.read_text(encoding="utf-8"))
    if count != 1:
        sys.exit(f"{config}: expected one site_url, found {count}")
    config.write_text(text, encoding="utf-8")
    # From the config's own folder: Zensical looks for the custom icons from where it runs.
    subprocess.run(["zensical", "build", "-f", str(config), "--clean", "--strict"], check=True, cwd=config.parent)
    return (config.parent / re.search(r'(?m)^site_dir = "(.+)"', text).group(1)).resolve()


def copy_pages(ref, target):
    """The docs as they are at a tag, or in this checkout (ref None)."""
    if ref:
        with tarfile.open(fileobj=io.BytesIO(git("archive", ref))) as tar:
            tar.extractall(target, filter="data")
        return
    for path in ("docs", "zensical.toml", "hangr/docs/site", "hangr/zensical.toml"):
        source, copy = ROOT / path, target / path
        copy.parent.mkdir(parents=True, exist_ok=True)
        shutil.copytree(source, copy) if source.is_dir() else shutil.copy(source, copy)


def main():
    released = "--released" in sys.argv[1:]
    out = ROOT / "build/site"
    shutil.rmtree(out, ignore_errors=True)
    values = {"site": SITE, "repo": f"https://github.com/{REPO}"}
    tags = release_tags(released)
    with tempfile.TemporaryDirectory() as temp:
        temp = pathlib.Path(temp)
        copy_pages(None, temp / "here")
        built = {}
        for app, (config, pattern) in APPS.items():
            tag, version = latest(tags, pattern)
            values[f"{app}_version"] = version
            values[f"{app}_release"] = f"https://github.com/{REPO}/releases/tag/{tag}"
            pages = temp / "here"
            if released:
                copy_pages(tag, temp / app)
                if (temp / app / config).exists():
                    pages = temp / app
                else:
                    print(f"{tag} has no guide yet: {app}'s comes from this checkout")
            built[app] = zensical(pages / config, f"{SITE}{app}/")

        index = temp / "here/docs/home/pages/index.md"
        index.write_text(re.sub(r"{{(\w+)}}", lambda m: values[m.group(1)], index.read_text(encoding="utf-8")), encoding="utf-8")
        shutil.copytree(zensical(temp / "here/docs/home/zensical.toml", SITE), out)
        for app, folder in built.items():
            shutil.copytree(folder, out / app)
    print(f"Built {out}: " + ", ".join(f"{app} {values[app + '_version']}" for app in APPS))


if __name__ == "__main__":
    main()
