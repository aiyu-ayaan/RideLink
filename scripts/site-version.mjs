#!/usr/bin/env node
// Points the docs site (GitHub Pages) at a stable release.
//
// index.html, app.js and i18n.js carry the version and APK size as literal text (app.js also uses them as the
// placeholders it swaps from version.json), so all of them move together. docs/version.json says what is there now.
//
// Usage:
//   node scripts/site-version.mjs --version 1.2.0 --apk path/RideLink.apk --repository owner/name
//   node scripts/site-version.mjs --check      # self-check

import { strictEqual } from 'node:assert';
import { readFileSync, statSync, writeFileSync } from 'node:fs';

const PAGES = ['docs/index.html', 'docs/app.js', 'docs/i18n.js'];

const literal = (text) => text.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');

/** Swaps the old version and size for the new ones, leaving longer numbers (SVG paths, 11.1.0) alone. */
export function retarget(text, from, to) {
  const swap = (body, old, next) => body.replace(new RegExp(`(?<![\\d.])${literal(old)}(?!\\.?\\d)`, 'g'), next);
  return swap(swap(text, from.version, to.version), from.apkSizeMb, to.apkSizeMb);
}

function selfCheck() {
  const from = { version: '1.1.0', apkSizeMb: '5.5 MB' };
  const to = { version: '1.2.0', apkSizeMb: '6.0 MB' };
  strictEqual(retarget('v1.1.0 · 5.5 MB', from, to), 'v1.2.0 · 6.0 MB');
  strictEqual(retarget('Download (v1.1.0).', from, to), 'Download (v1.2.0).');
  strictEqual(retarget('tag/v1.1.0"', from, to), 'tag/v1.2.0"');
  strictEqual(retarget('11.1.0 1.1.01 2.1.1.0 15.5 MB', from, to), '11.1.0 1.1.01 2.1.1.0 15.5 MB');
  console.log('site-version self-check passed');
}

function main(argv) {
  if (argv.includes('--check')) return selfCheck();

  const arg = (name) => {
    const index = argv.indexOf(name);
    return index === -1 ? '' : (argv[index + 1] ?? '');
  };
  const version = arg('--version');
  const repository = arg('--repository');
  if (!/^\d+\.\d+\.\d+$/.test(version)) throw new Error(`--version must be a stable X.Y.Z, got '${version}'`);
  if (!repository) throw new Error('--repository owner/name is required');

  const { size } = statSync(arg('--apk'));
  const old = JSON.parse(readFileSync('docs/version.json', 'utf8'));
  const data = {
    version,
    tag: `v${version}`,
    apkSizeBytes: size,
    apkSizeMb: `${(size / (1024 * 1024)).toFixed(1)} MB`,
    releaseUrl: `https://github.com/${repository}/releases/tag/v${version}`,
    downloadUrl: `https://github.com/${repository}/releases/latest/download/RideLink.apk`,
    updatedAt: new Date().toISOString().replace(/\.\d{3}Z$/, 'Z'),
  };

  for (const page of PAGES) writeFileSync(page, retarget(readFileSync(page, 'utf8'), old, data));
  const sitemap = readFileSync('docs/sitemap.xml', 'utf8');
  const lastmod = `<lastmod>${data.updatedAt.slice(0, 10)}</lastmod>`;
  writeFileSync('docs/sitemap.xml', sitemap.replace(/<lastmod>[^<]*<\/lastmod>/, lastmod));
  writeFileSync('docs/version.json', `${JSON.stringify(data, null, 2)}\n`);
  console.log(`site now points at v${version} (${data.apkSizeMb})`);
}

main(process.argv.slice(2));
