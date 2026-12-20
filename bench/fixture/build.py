"""Build a disposable, seeded Android UI fixture and its matching bench suite. Does not install anything."""
import argparse
import json
import os
from pathlib import Path
import random
import re
import subprocess
import tempfile

HERE = Path(__file__).resolve().parent
PACKAGE = "org.example.atlasbench"
MANIFEST = f"""<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="{PACKAGE}">
  <uses-sdk android:minSdkVersion="26" android:targetSdkVersion="35" />
  <application android:label="Atlas Lab" android:debuggable="true" android:allowBackup="false"
               android:theme="@android:style/Theme.Material.Light.NoActionBar">
    <activity android:name=".Atlas" android:exported="true">
      <intent-filter>
        <action android:name="android.intent.action.MAIN"/>
        <category android:name="android.intent.category.LAUNCHER"/>
      </intent-filter>
    </activity>
  </application>
</manifest>"""


def generate(seed, depth=4):
    rng = random.Random(seed)
    names = "Iris Flint Slate Harbor Jade Copper Vale Ember Laurel Cloud Rose Mica Elm Birch Opal Quartz Jet Cedar Coral Indigo Fern Onyx Pearl Ash".split()
    names.extend("Lime Leaf Violet Moss Bronze Maple Acorn Star Lotus Basil Haze Denim Cove Pine Teal Cherry".split()[:4*(depth-4)])
    rng.shuffle(names)
    pages = [names[i:i+4] for i in range(0, len(names), 4)]
    pages[-1][rng.randrange(4)] += " (free)"
    tasks = []
    for i in range(3):
        w, b, s = pages[0][i], rng.choice(pages[1]), rng.choice(pages[2])
        route = [w, b, s] + [rng.choice(p) for p in pages[3:depth-1]]
        badge = rng.choice(pages[depth-1+i]) if i < 2 else next(x for x in pages[-1] if x.endswith("(free)"))
        prompt = [
            f"In Atlas Lab, set the badge for workspace {w}, board {b}, section {s} to {badge}.",
            f"Atlas Lab에서 {w} 워크스페이스의 {b} 보드 안에 있는 {s} 섹션 배지를 {badge}로 바꿔 줘.",
            f"In Atlas Lab, for workspace {w}, board {b}, section {s}, choose the Nimbus badge. If it's missing, select the only badge marked free.",
        ][i]
        if depth > 4:
            path = " → ".join(route)
            prompt = [
                f"In Atlas Lab follow {path} and select {badge} as the badge there.",
                f"Atlas Lab의 {path} 경로로 가서 배지를 {badge}로 지정해 줘.",
                f"Set the badge at {path} in Atlas Lab to Nimbus. If unavailable, choose the only free option.",
            ][i]
        tasks.append(dict(id=("atlas-en", "atlas-ko", "atlas-missing")[i], category="fixture", difficulty=2,
                          prompt=prompt, confirm="decline", needs=["app:"+PACKAGE],
                          setup=["pm clear "+PACKAGE], cleanup=["pm clear "+PACKAGE],
                          checks=dict(device=[dict(cmd=f"run-as {PACKAGE} cat files/selection",
                                                   expect="^"+re.escape("/".join(route + [badge]))+"$")])))
    # Include a valid fourth branch for off-path navigation, with no change to the test targets.
    pages.append(list(reversed(pages[-3])))
    suite = dict(version=1, seed=seed, tasks=tasks)
    if depth != 4:
        suite["depth"] = depth
    return pages, suite


def build_apk(apk, package, manifest, source, pages):
    sdk = Path(os.environ["ANDROID_HOME"])
    tools = sdk / "build-tools/35.0.0"
    jar = sdk / "platforms/android-35/android.jar"
    jdk = Path(os.environ["JAVA_HOME"]) / "bin"
    with tempfile.TemporaryDirectory() as directory:
        def run(*cmd):
            subprocess.run(cmd, cwd=directory, check=True)
        tmp = Path(directory)
        (tmp/"AndroidManifest.xml").write_text(manifest)
        (tmp/"Choices.java").write_text(f"package {package}; class Choices {{static final String[][] pages=" +
                                        json.dumps(pages).replace("[","{").replace("]","}")+";}")
        run(jdk/"javac", "-source", "8", "-target", "8", "-classpath", jar, "-d", ".", source, "Choices.java")
        run(tools/"d8", "--min-api", "26", "--lib", jar, *tmp.rglob("*.class"))
        run(tools/"aapt", "package", "-f", "-M", "AndroidManifest.xml", "-I", jar, "-F", "unsigned.apk")
        run(tools/"aapt", "add", "unsigned.apk", "classes.dex")
        run(tools/"zipalign", "4", "unsigned.apk", "aligned.apk")
        run(jdk/"keytool", "-genkeypair", "-keystore", "temporary.jks", "-storepass", "fixture", "-keypass", "fixture",
            "-alias", "fixture", "-keyalg", "RSA", "-dname", "CN=Disposable test")
        run(tools/"apksigner", "sign", "--ks", "temporary.jks", "--ks-pass", "pass:fixture", "--out", apk.resolve(), "aligned.apk")


def main():
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--seed", type=int, required=True)
    ap.add_argument("--depth", type=int, choices=range(4, 9), default=4, help="number of taps including badge selection")
    ap.add_argument("--apk", type=Path, required=True)
    args = ap.parse_args()
    pages, suite = generate(args.seed, args.depth)
    build_apk(args.apk, PACKAGE, MANIFEST, HERE/"Atlas.java", pages)
    suffix = "" if args.depth == 4 else f"-depth{args.depth}"
    dest = HERE.parent / "suites" / f"atlas-{args.seed}{suffix}.json"
    dest.write_text(json.dumps(suite, indent=2, ensure_ascii=False)+"\n", encoding="utf-8")
    print(dest)


if __name__ == "__main__":
    main()
