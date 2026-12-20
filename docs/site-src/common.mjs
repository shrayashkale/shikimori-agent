export const SITE = 'https://joungminsung.github.io/OpenPhoneUse/'
export const REPO = 'https://github.com/joungminsung/OpenPhoneUse'
export const APK = REPO + '/releases/latest/download/OpenPhoneUse.apk'
/** The version releases/latest serves today. Change it when 1.0.0 is published. */
export const RELEASED = '0.0.10'
export const NEXT = '1.0.0'
/** The pre-release the site leads with: the app it shows. Drop it once 1.0.0 is released. */
export const BETA = '1.0.0-beta.1'
export const BETA_APK = `${REPO}/releases/download/v${BETA}/OpenPhoneUse-v${BETA}.apk`
export const BETA_MB = '21.7'
export const UPDATED = '2026-12-20'

/** Pages: path under the site, html lang, og locale, and the README for that language. */
export const LANGS = {
  en: { path: '', html: 'en', og: 'en_US', readme: 'README.md', name: 'English' },
  ko: { path: 'ko/', html: 'ko', og: 'ko_KR', readme: 'README.ko.md', name: '한국어' },
  ja: { path: 'ja/', html: 'ja', og: 'ja_JP', readme: 'README.ja.md', name: '日本語' },
  zh: { path: 'zh/', html: 'zh-CN', og: 'zh_CN', readme: 'README.zh-CN.md', name: '简体中文' },
}

export const esc = (s) => s.replace(/&/g, '&amp;').replace(/"/g, '&quot;').replace(/</g, '&lt;')
export const strip = (s) => s.replace(/<[^>]+>/g, '')

/** Buddy, the app's character. Proportions and colours follow drawBuddy in the app's ui/theme/Buddy.kt. */
const tone = (id, [light, mid, deep, warm, , face, low]) => `<linearGradient id="${id}-b" gradientUnits="userSpaceOnUse" x1="10" y1="3" x2="78" y2="97"><stop stop-color="${light}"/><stop offset=".5" stop-color="${mid}"/><stop offset="1" stop-color="${deep}"/></linearGradient><radialGradient id="${id}-w"><stop stop-color="${warm}" stop-opacity=".9"/><stop offset="1" stop-color="${warm}" stop-opacity="0"/></radialGradient><linearGradient id="${id}-f" x2="0" y2="1"><stop stop-color="${face}"/><stop offset="1" stop-color="${low}"/></linearGradient>`
const BODY = {
  bd: ['#9CC4FF', '#4F74FF', '#2B3FE0', '#FFB38A', '#2436BE', '#0E1230', '#1B2358'],
  sk: ['#F2FAFF', '#9BD8FF', '#3F9DFF', '#FFE0C2', '#2E86E6', '#0B2440', '#15406B'],
}
const shared = `<radialGradient id="bd-l"><stop stop-color="#fff" stop-opacity=".75"/><stop offset="1" stop-color="#fff" stop-opacity="0"/></radialGradient><clipPath id="bd-c"><rect x="10" y="3" width="80" height="94" rx="32"/></clipPath>`
const shape = (id, eyes) => `<rect x="88" y="35" width="5.5" height="17.9" rx="2.75" fill="${BODY[id][4]}"/><rect x="10" y="3" width="80" height="94" rx="32" fill="url(#${id}-b)"/><g clip-path="url(#bd-c)"><circle cx="78.8" cy="98.9" r="49.6" fill="url(#${id}-w)"/><circle cx="29.2" cy="9.6" r="35.2" fill="url(#bd-l)"/></g><rect x="20" y="19" width="60" height="52.6" rx="21.6" fill="url(#${id}-f)"/>${eyes}`
const OPEN = '<rect x="32.1" y="33.2" width="9.9" height="24.2" rx="4.95"/><rect x="57.9" y="33.2" width="9.9" height="24.2" rx="4.95"/>'
/** Once per page: the paints every Buddy on it uses. */
export const buddyDefs = `<svg width="0" height="0" style="position:absolute" aria-hidden="true"><defs>${shared}${tone('bd', BODY.bd)}${tone('sk', BODY.sk)}</defs></svg>`
/** mood: idle, thinking, working, asking, happy. The pose itself is in site.css. */
export const buddy = (mood = 'idle', cls = '', id = 'bd') => `<svg class="buddy ${cls}" data-mood="${mood}" viewBox="0 0 100 100" aria-hidden="true"><g class="tilt">${shape(id, `<g class="look"><g class="eyes">${OPEN}</g><path class="smile" d="M28.7 50.1Q37.1 30.3 45.5 50.1M54.5 50.1Q62.9 30.3 71.3 50.1"/></g>`)}</g></svg>`
export const favicon = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100"><defs>${shared}${tone('bd', BODY.bd)}</defs>${shape('bd', `<g fill="#fff">${OPEN}</g>`)}</svg>\n`
/** The launcher icon: the middle 72 of the app's 108 x 108 adaptive icon. Rendered to docs/media/icon.png. */
export const appIcon = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="18 18 72 72"><defs>${shared}${tone('bd', BODY.bd)}<linearGradient id="sky" gradientUnits="userSpaceOnUse" x1="14" y1="10" x2="94" y2="100"><stop stop-color="#E3EDFF"/><stop offset=".55" stop-color="#F7F8FC"/><stop offset="1" stop-color="#FFE6D6"/></linearGradient></defs><rect width="108" height="108" fill="url(#sky)"/><g transform="translate(24.22 25) scale(.58)">${shape('bd', `<g fill="#fff">${OPEN}</g>`)}</g></svg>\n`
export const mark = buddy('idle', 'mark')

const ICONS = {
  pause: '<path d="M8 6v12m8-12v12" stroke-width="4"/>',
  play: '<path d="M7 5.5v13L18 12Z"/>',
  globe: '<circle cx="12" cy="12" r="9"/><ellipse cx="12" cy="12" rx="4" ry="9"/><path d="M3 12h18"/>',
  down: '<path d="M12 4v11m-5-4.5 5 5 5-5M5 20h14"/>',
  check: '<path d="m5 12.5 4.5 4.5L19 7.5"/>',
  back: '<path d="M14.5 5.5 8 12l6.5 6.5"/>',
  pay: '<rect x="3.5" y="5.5" width="17" height="13" rx="2.5"/><path d="M3.5 10h17M7 14.5h3"/>',
  send: '<path d="M20.5 3.5 10 14M20.5 3.5 14 20.5 10 14 3.5 10z"/>',
  all: '<path d="M4.5 7h15M9.5 7V4.5h5V7M6.5 7l.8 12.5h9.400L17.5 7M10.2 11v5M13.800 11v5"/>',
  out: '<path d="M8 16 16 8m-6.5 0H16v6.5"/>',
}
export const icon = (n) => `<svg class="i" viewBox="0 0 24 24" aria-hidden="true">${ICONS[n]}</svg>`

/** <head> for one page. `base` is the relative path from the page back to docs/. */
export function head({ lang, title, description, path, base, alternates, og, ogAlt, graph }) {
  const url = SITE + path
  return `<!doctype html>
<html lang="${LANGS[lang].html}">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
<title>${title}</title>
<meta name="description" content="${esc(description)}">
<link rel="canonical" href="${url}">
${alternates ? Object.values(LANGS).map((l) => `<link rel="alternate" hreflang="${l.html}" href="${SITE}${l.path}">`).join('\n') + `\n<link rel="alternate" hreflang="x-default" href="${SITE}">` : ''}
<link rel="alternate" type="text/plain" href="${base}llms.txt" title="llms.txt">
<meta name="color-scheme" content="light dark">
<meta name="theme-color" content="#f6f7f9" media="(prefers-color-scheme: light)">
<meta name="theme-color" content="#0b0c0f" media="(prefers-color-scheme: dark)">
<link rel="icon" type="image/svg+xml" href="${base}site/favicon.svg">
<link rel="apple-touch-icon" href="${base}media/icon.png">
<meta property="og:type" content="website">
<meta property="og:site_name" content="OpenPhoneUse">
<meta property="og:locale" content="${LANGS[lang].og}">
${alternates ? Object.entries(LANGS).filter(([k]) => k !== lang).map(([, l]) => `<meta property="og:locale:alternate" content="${l.og}">`).join('\n') : ''}
<meta property="og:url" content="${url}">
<meta property="og:title" content="${esc(title)}">
<meta property="og:description" content="${esc(description)}">
<meta property="og:image" content="${SITE}${og}">
<meta property="og:image:width" content="1200">
<meta property="og:image:height" content="630">
<meta property="og:image:alt" content="${esc(ogAlt)}">
<meta name="twitter:card" content="summary_large_image">
<meta name="twitter:title" content="${esc(title)}">
<meta name="twitter:description" content="${esc(description)}">
<meta name="twitter:image" content="${SITE}${og}">
<meta name="twitter:image:alt" content="${esc(ogAlt)}">
<script type="application/ld+json">
${JSON.stringify({ '@context': 'https://schema.org', '@graph': graph }, null, 1)}
</script>
<link rel="preload" href="${base}site/fonts/Pretendard-SemiBold.subset.woff2" as="font" type="font/woff2" crossorigin>
<link rel="stylesheet" href="${base}site/site.css">
</head>`
}

export const author = { '@type': 'Person', name: 'joungminsung', url: 'https://github.com/joungminsung' }
export const faqNode = (id, lang, faq) => ({
  '@type': 'FAQPage', '@id': id, inLanguage: lang,
  mainEntity: faq.map(([q, a]) => ({ '@type': 'Question', name: q, acceptedAnswer: { '@type': 'Answer', text: strip(a) } })),
})
