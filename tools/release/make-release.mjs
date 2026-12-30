#!/usr/bin/env node
// Prepares a Loft release: names the APK, describes it for the in-app updater and writes checksums.
// It never publishes anything. Needs Node 18 and JAVA_HOME.
//
//   node tools/release/make-release.mjs <signed.apk> [more.apk ...] --notes notes.txt [--out dist]
//
// The notes file has one plain line per note. Upload everything in dist/<version>-<build>/ to one GitHub release.

import { execFileSync } from 'node:child_process';
import { createHash } from 'node:crypto';
import { copyFileSync, existsSync, mkdirSync, readFileSync, readdirSync, statSync, writeFileSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const PROJECT = resolve(dirname(fileURLToPath(import.meta.url)), '..', '..');
const BUILD_TOOLS = '36.0.0';
const MANIFEST = 'loft-update.json';
const RELEASE_ID = 'dev.cordless.loft';
const IDS = {
  [RELEASE_ID]: { channel: 'stable', prefix: 'Loft' },
  [`${RELEASE_ID}.dev`]: { channel: 'dev', prefix: 'Loft-Dev' },
};

function stop(message) {
  console.error(`Stopped: ${message}`);
  process.exit(1);
}

function readArguments(args) {
  const options = { apks: [], notes: null, out: join(PROJECT, 'dist') };
  for (let i = 0; i < args.length; i++) {
    if (args[i] === '--notes' || args[i] === '--out') {
      const value = args[++i] ?? stop(`${args[i - 1]} needs a path.`);
      options[args[i - 1].slice(2)] = resolve(value);
    } else if (args[i].startsWith('--')) {
      stop(`${args[i]} is not an option. Use --notes and --out.`);
    } else {
      options.apks.push(resolve(args[i]));
    }
  }
  if (options.apks.length === 0) stop('name the APK to release.');
  if (!options.notes) stop('--notes is missing. Write one line per change.');
  for (const file of [...options.apks, options.notes]) if (!existsSync(file)) stop(`${file} does not exist.`);
  return options;
}

function findBuildTools() {
  const file = join(PROJECT, 'local.properties');
  const line = existsSync(file) && readFileSync(file, 'utf8').split(/\r?\n/).find((it) => it.startsWith('sdk.dir='));
  // Java properties escape backslashes and colons with a backslash.
  const sdk = line ? line.slice('sdk.dir='.length).trim().replace(/\\(.)/g, '$1') : process.env.ANDROID_HOME;
  if (!sdk) stop('local.properties has no sdk.dir.');
  const tools = join(sdk, 'build-tools', BUILD_TOOLS);
  if (!existsSync(tools)) stop(`${tools} does not exist.`);
  if (!process.env.JAVA_HOME) stop('JAVA_HOME is not set.');
  const exe = process.platform === 'win32' ? '.exe' : '';
  return {
    aapt2: join(tools, `aapt2${exe}`),
    java: join(process.env.JAVA_HOME, 'bin', `java${exe}`),
    // The jar behind apksigner.bat. Calling it directly keeps paths with spaces out of cmd.exe.
    apksigner: join(tools, 'lib', 'apksigner.jar'),
  };
}

function run(command, args) {
  return execFileSync(command, args, { encoding: 'utf8', maxBuffer: 1 << 26, stdio: ['ignore', 'pipe', 'pipe'] });
}

function readBadging(tools, apk) {
  const text = run(tools.aapt2, ['dump', 'badging', apk]);
  const pick = (pattern, what) => text.match(pattern)?.[1] ?? stop(`${apk} does not say its ${what}.`);
  return {
    packageName: pick(/^package: name='([^']+)'/m, 'package name'),
    versionCode: Number(pick(/ versionCode='(\d+)'/, 'version code')),
    versionName: pick(/ versionName='([^']+)'/, 'version name'),
    minSdk: Number(pick(/^(?:minSdkVersion|sdkVersion):'(\d+)'/m, 'lowest Android version')),
    debuggable: /^application-debuggable/m.test(text),
  };
}

function readSigner(tools, apk) {
  let text;
  try {
    text = run(tools.java, ['-jar', tools.apksigner, 'verify', '--print-certs', apk]);
  } catch (e) {
    stop(`${apk} is not signed properly.\n${`${e.stdout ?? ''}${e.stderr ?? ''}`.trim()}`);
  }
  const names = [...text.matchAll(/certificate DN: (.+)/g)].map((it) => it[1].trim());
  const digests = new Set([...text.matchAll(/certificate SHA-256 digest: ([0-9a-f]{64})/gi)].map((it) => it[1].toLowerCase()));
  if (names.some((it) => /CN=Android Debug\b/i.test(it))) {
    stop(`${apk} is signed with the Android debug key. Loft must always use its own key (keystore.properties).`);
  }
  if (digests.size !== 1) stop(`${apk} should have exactly one signer, but has ${digests.size}.`);
  return [...digests][0];
}

function describe(tools, apk) {
  const badging = readBadging(tools, apk);
  const id = IDS[badging.packageName] ?? stop(`${badging.packageName} is not a Loft app id.`);
  const version = badging.versionName.match(/^(\d+\.\d+\.\d+) \((\d+)\)$/);
  if (!version) stop(`the version should look like "0.1.0 (1)", not "${badging.versionName}".`);
  if (badging.debuggable) console.warn(`Note: ${apk} is a debug build. Release the preview or release build instead.`);
  const bytes = readFileSync(apk);
  return {
    apk,
    version: version[1],
    entry: {
      packageName: badging.packageName,
      channel: id.channel,
      versionCode: badging.versionCode,
      versionName: badging.versionName,
      minSdk: badging.minSdk,
      file: `${id.prefix}-${version[1]}-${version[2]}.apk`,
      size: statSync(apk).size,
      sha256: createHash('sha256').update(bytes).digest('hex'),
      signer: readSigner(tools, apk),
    },
  };
}

/** Everything released from this folder before, so a version or key that cannot update players is caught here. */
function earlierBuilds(out) {
  if (!existsSync(out)) return [];
  return readdirSync(out, { withFileTypes: true })
    .filter((it) => it.isDirectory() && existsSync(join(out, it.name, MANIFEST)))
    .flatMap((it) => JSON.parse(readFileSync(join(out, it.name, MANIFEST), 'utf8')).builds);
}

function checkAgainst(earlier, { entry }) {
  for (const old of earlier.filter((it) => it.packageName === entry.packageName && it.sha256 !== entry.sha256)) {
    if (old.signer !== entry.signer) {
      stop(`${entry.file} is signed with a different key than ${old.file}. Android would refuse it as an update.`);
    }
    if (old.versionCode >= entry.versionCode) {
      stop(`${entry.file} has version number ${entry.versionCode}, but ${old.file} already used ${old.versionCode}. ` +
        'Raise the build in version.properties and build again, or delete that folder if it was never published.');
    }
  }
}

const options = readArguments(process.argv.slice(2));
const notes = readFileSync(options.notes, 'utf8').replace(/^\uFEFF/, '').split(/\r?\n/).map((it) => it.trim()).filter(Boolean);
if (notes.length === 0) stop('the notes file is empty.');
const tools = findBuildTools();
const builds = options.apks.map((apk) => describe(tools, apk));
const { version } = builds[0];
if (builds.some((it) => it.version !== version)) stop('all APKs in one release need the same version.');
if (new Set(builds.map((it) => it.entry.packageName)).size !== builds.length) stop('there are two APKs for the same app id.');
const earlier = earlierBuilds(options.out);
builds.forEach((it) => checkAgainst(earlier, it));

// Builds of one version (0.1.0 build 1, 2, ...) are separate releases, so each gets its own folder.
const folder = join(options.out, builds[0].entry.versionName.replace(/^(\S+) \((\d+)\)$/, '$1-$2'));
mkdirSync(folder, { recursive: true });
for (const { apk, entry } of builds) copyFileSync(apk, join(folder, entry.file));
const manifest = JSON.stringify({ format: 1, builds: builds.map((it) => it.entry), notes }, null, 2) + '\n';
writeFileSync(join(folder, MANIFEST), manifest);
const sums = builds.map((it) => `${it.entry.sha256}  ${it.entry.file}`);
sums.push(`${createHash('sha256').update(manifest).digest('hex')}  ${MANIFEST}`);
writeFileSync(join(folder, 'SHA256SUMS.txt'), sums.join('\n') + '\n');

console.log(`Ready in ${folder}`);
for (const { entry } of builds) {
  console.log(`  ${entry.file}  ${entry.packageName}  number ${entry.versionCode}  key ${entry.signer.slice(0, 16)}...`);
}
console.log('Nothing was published. Upload every file in that folder to one GitHub release.');
