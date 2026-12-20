// Builds docs/index.html, docs/ko/, docs/ja/, docs/zh/ and docs/sitemap.xml.
//   node docs/site-src/build.mjs
// Every language comes from one template: t('한국어', 'English', '日本語', '简体中文').
import { mkdirSync, writeFileSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'
import { home } from './home.mjs'
import { favicon, appIcon, LANGS, SITE, UPDATED } from './common.mjs'

const docs = join(dirname(fileURLToPath(import.meta.url)), '..')
const write = (path, html) => {
  mkdirSync(dirname(join(docs, path)), { recursive: true })
  writeFileSync(join(docs, path), html.replace(/^[ \t]+$/gm, '').replace(/\n{2,}/g, '\n'))
  console.log('wrote docs/' + path)
}
write('site/favicon.svg', favicon)
write('site-src/icon.svg', appIcon)
for (const [lang, l] of Object.entries(LANGS)) write(l.path + 'index.html', home(lang))
const links = Object.values(LANGS).map((l) => `    <xhtml:link rel="alternate" hreflang="${l.html}" href="${SITE}${l.path}"/>`).join('\n')
write('sitemap.xml', `<?xml version="1.0" encoding="UTF-8"?>
<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9" xmlns:xhtml="http://www.w3.org/1999/xhtml">
${Object.values(LANGS).map((l) => `  <url>
    <loc>${SITE}${l.path}</loc>
    <lastmod>${UPDATED}</lastmod>
${links}
    <xhtml:link rel="alternate" hreflang="x-default" href="${SITE}"/>
  </url>`).join('\n')}
</urlset>
`)
