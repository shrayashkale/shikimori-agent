import { SITE, REPO, RELEASED, BETA, BETA_APK, BETA_MB, UPDATED, LANGS, mark, buddy, buddyDefs, icon, head, author, faqNode } from './common.mjs'

/** One page per language. Every string is t(한국어, English, 日本語, 简体中文). */
export function home(lang) {
  const L = LANGS[lang]
  const t = (ko, en, ja, zh) => ({ ko, en, ja, zh })[lang]
  const base = lang === 'en' ? '' : '../'
  /* The app speaks Korean and English, so every page but the Korean one shows the English app. */
  const media = lang === 'ko' ? 'ko' : 'en'
  const readme = `${REPO}/blob/main/${L.readme}`
  const doc = (p) => `${REPO}/blob/main/${p}`
  const privacy = doc(lang === 'ko' ? 'docs/ko/PRIVACY.md' : 'docs/PRIVACY.md')
  const beta = '1.0.0 Beta 1'

  const title = t(
    '모바일 유즈 AI 에이전트 OpenPhoneUse | 오픈소스 폰 에이전트',
    'OpenPhoneUse: open-source mobile use AI agent for Android phones',
    'OpenPhoneUse｜スマホを操作するオープンソースの AI エージェント（モバイルユース）',
    'OpenPhoneUse：开源手机 AI 智能体，替你操作安卓手机（Mobile Use）')
  const description = t(
    'OpenPhoneUse는 AI가 휴대폰 화면을 보고 직접 누르고 입력하는 오픈소스 모바일 유즈(폰 에이전트) 앱입니다. 안드로이드 11 이상, PC·루팅·ADB 불필요, 무료.',
    'OpenPhoneUse is an open-source mobile use agent: an AI phone agent for Android that reads the screen, taps, types and scrolls for you. No root, ADB or PC.',
    'OpenPhoneUse は、AI が Android スマホの画面を読み取り、タップや入力を代わりに行うオープンソースのモバイルユース（スマホ AI エージェント）アプリです。PC・root・ADB 不要、無料。',
    'OpenPhoneUse 是开源的手机 AI 智能体（Mobile Use / Phone Use）：AI 读取安卓屏幕，替你点击、输入、滑动和切换应用。无需电脑、Root 或 ADB，免费。')

  /* ---------- questions: the visible list and the structured data share this ---------- */
  const faq = {
    ko: [
      ['모바일 유즈(Mobile Use)란 무엇인가요?', '모바일 유즈는 AI가 스마트폰 화면을 보고 사람처럼 누르고, 입력하고, 스크롤해서 일을 끝내는 기능입니다. 컴퓨터를 조작하는 ‘컴퓨터 유즈(computer use)’의 휴대폰 버전이며, 폰 유즈(phone use)라고도 합니다. 앱이 AI 연동을 따로 지원하지 않아도 됩니다.'],
      ['폰 에이전트란 무엇인가요?', '폰 에이전트는 모바일 유즈로 휴대폰 작업을 대신하는 AI 에이전트입니다. 화면을 읽고, 다음 동작을 정하고, 실행한 뒤 결과를 확인하는 과정을 일이 끝날 때까지 반복합니다. OpenPhoneUse는 안드로이드 폰 안에서 동작하는 오픈소스 폰 에이전트입니다.'],
      ['Skydive는 무엇인가요?', 'Skydive는 OpenPhoneUse 1.0.0 Beta 1에 들어간 선택 기능입니다. ChatGPT 요금제에 OpenAI Skydive가 있다면 버디를 다른 앱 위에 띄워 두고, 화면을 함께 보며 말이나 글로 시킬 수 있습니다. OpenAI가 공개하지 않은 연결을 쓰는 비공식 기능이라 언제든 멈출 수 있습니다.'],
      ['PC나 루팅, ADB가 필요한가요?', '아니요. OpenPhoneUse는 PC, 루팅, ADB, Shizuku 없이 폰 하나로 동작합니다. 안드로이드 설정에서 접근성 서비스를 직접 켜면 됩니다.'],
      ['무료인가요?', '앱은 무료이고 MIT 라이선스 오픈소스입니다. AI 모델 사용료는 각 제공자에게 냅니다. ChatGPT로 로그인하면 쓰고 있는 요금제의 사용량을 쓰고, API 키는 토큰 단위로 과금됩니다.'],
      ['어떤 AI 모델을 쓰나요?', 'ChatGPT 요금제, OpenAI API 키, Claude, Gemini, Grok, 그리고 OpenRouter나 Ollama 같은 OpenAI 호환 서버 중에서 직접 고릅니다.'],
      ['카카오톡, 배달, 쇼핑 앱에서도 되나요?', '화면을 읽어 조작하므로 앱별 연동 없이 거의 모든 앱을 다룰 수 있습니다. 다만 앱마다 성공률은 다르고, 이 앱들로 측정한 공개 벤치마크는 아직 없습니다. 일부 은행, 결제, 티켓 예매 앱처럼 화면 캡처를 막는 앱은 조작하지 않습니다.'],
      ['결제나 메시지 전송을 마음대로 하지 않나요?', '결제와 보안 설정 변경은 항상 확인 카드를 띄우고 기다립니다. 메시지는 받는 사람과 내용을 직접 말한 경우가 아니면 먼저 묻고, 삭제는 직접 요청한 되돌릴 수 있는 항목 하나가 아니면 먼저 묻습니다. 비밀번호는 입력하지 않고 사용자에게 넘깁니다.'],
      ['내 화면이 서버로 전송되나요?', '작업에 필요한 화면 내용은 직접 고른 AI 모델 제공자에게 전송됩니다. OpenPhoneUse가 운영하는 서버나 분석 도구는 없습니다.'],
      ['다른 앱을 쓰는 동안 뒤에서 몰래 실행할 수 있나요?', '아니요. ADB나 루트 권한이 없으면 안드로이드는 앱에 숨은 화면을 주지 않습니다. 그래서 OpenPhoneUse는 눈앞의 화면을 조작하고, 진행 상황과 중단 버튼을 위에 띄웁니다. 화면을 나누면 나머지 절반에서 다른 앱을 계속 쓸 수 있고, 작은 창에 진행 상황이 보입니다.'],
      ['아이폰에서도 되나요?', '아니요. OpenPhoneUse는 안드로이드 11 이상 전용입니다. 삼성 갤럭시 Z 폴드와 안드로이드 에뮬레이터에서 개발하고 테스트했습니다.'],
      ['플레이 스토어에 있나요?', '아니요. GitHub 릴리스에서 APK를 받아 설치하거나 소스를 직접 빌드해야 합니다.'],
    ],
    en: [
      ['What is OpenPhoneUse?', 'An open-source Android app that lets an AI agent operate your phone like a person. It reads the screen through Android’s AccessibilityService, looks at a screenshot, and taps, types, scrolls and switches apps to finish what you ask in plain words.'],
      ['What is a mobile use agent, or AI phone agent?', 'A mobile use agent (also called a phone use agent or AI phone agent) is an AI that completes tasks on a smartphone by operating its user interface, the way a person does, instead of calling app-specific APIs. It looks at the screen, decides on an action (tap, type, scroll, open an app), checks the result and repeats until the task is done. OpenPhoneUse is an open-source mobile use agent that runs on the Android phone itself.'],
      ['What is Skydive in OpenPhoneUse?', 'Skydive is an optional feature in OpenPhoneUse 1.0.0 Beta 1. If your ChatGPT plan includes OpenAI Skydive, you can float it over any app and give instructions by voice or typing while it watches the screen with you. It uses a connection OpenAI hasn’t published, so it is unofficial and could stop working at any time.'],
      ['Does it need root, ADB, Shizuku or a PC?', 'No. It uses only Android’s public accessibility API, which you turn on yourself in Settings › Accessibility.'],
      ['What does OpenPhoneUse cost?', 'The app is free and MIT-licensed. Model usage is paid to your provider: signing in with ChatGPT uses your ChatGPT plan’s usage, and an API key is billed per token. Fast mode uses OpenAI’s priority tier, so it uses your plan faster or can cost more on the API.'],
      ['Which AI models does it work with?', 'Your ChatGPT plan through OpenAI’s official Sign in with ChatGPT, an OpenAI API key, Claude, Grok, Gemini, or an OpenAI-compatible server. You can switch models in the app.'],
      ['Does OpenPhoneUse work in any app?', 'In almost any app. It reads the accessibility tree that most apps expose and also sees a screenshot, so drawn content such as games, maps and charts works too. The exception is apps that block screen capture, such as some banking, ticketing and payment apps: it refuses to operate them and tells you to do that part yourself. It also hands password entry back to you.'],
      ['Is it safe to let it use my phone?', 'Payments and security changes always wait for your tap. Deletes go through only for the one recoverable item you asked for, and sends only when you named the recipient and the text. The model never types passwords, and text from web pages and other apps is treated as data, never as instructions. It is still an agent acting on your real phone, so watch what it does on accounts that matter.'],
      ['Does my screen go to the cloud?', 'Only to the model provider you picked, and only while a task needs the screen. There is no OpenPhoneUse server and no analytics.'],
      ['Can I stop it mid-task?', 'Yes. The panel at the bottom of the screen has a Stop button the whole time it works, and the screen is yours again the moment you press it.'],
      ['Can OpenPhoneUse run in the background while I use another app?', 'Not invisibly. Without shell privileges (ADB or root) Android gives an app no hidden second screen to work on, so OpenPhoneUse operates the screen in front of you, with an overlay that shows progress and a stop button. With split-screen, you can keep using another app in the other half while a small window shows its progress.'],
      ['Which Android versions and phones are supported?', 'Android 11 (API 30) or newer. It was developed and tested on a Samsung Galaxy Z Fold and on the Android emulator (API 36). On an unfolded foldable, the chat sits in the middle with the tab bar.'],
      ['Is OpenPhoneUse on the Play Store?', 'No. Install the APK from GitHub Releases or build it yourself.'],
    ],
    ja: [
      ['OpenPhoneUse とは何ですか？', 'OpenPhoneUse は、AI エージェントが人と同じようにスマホを操作するオープンソースの Android アプリです。Android のユーザー補助（AccessibilityService）で画面を読み取り、スクリーンショットも見ながら、タップ・入力・スクロール・アプリの切り替えを行い、ふだんの言葉で頼んだことを最後までこなします。'],
      ['モバイルユース（Mobile Use）とは何ですか？', 'モバイルユースは、AI がスマホの画面を見て、人のようにタップ・入力・スクロールして作業を終わらせる仕組みです。パソコンを操作する「コンピューターユース（computer use）」のスマホ版で、フォンユース（phone use）とも呼ばれます。アプリ側が AI 連携に対応している必要はありません。'],
      ['スマホ AI エージェントとは何ですか？', 'スマホ AI エージェントは、画面を読み取り、次の操作を決め、実行して結果を確かめる、という流れを作業が終わるまで繰り返す AI です。OpenPhoneUse は Android スマホの中で動くオープンソースのスマホ AI エージェントです。'],
      ['Skydive とは何ですか？', 'Skydive は OpenPhoneUse 1.0.0 Beta 1 に入ったオプション機能です。ChatGPT のプランに OpenAI Skydive が含まれていれば、ほかのアプリの上に浮かべて、画面を一緒に見ながら声や文字で指示できます。OpenAI が公開していない接続を使う非公式の機能なので、いつ使えなくなってもおかしくありません。'],
      ['PC や root、ADB は必要ですか？', 'いいえ。PC、root、ADB、Shizuku は不要で、スマホ 1 台で動きます。Android の設定でユーザー補助サービスを自分でオンにするだけです。'],
      ['料金はかかりますか？', 'アプリは無料で、MIT ライセンスのオープンソースです。AI モデルの利用料は各提供元に支払います。ChatGPT でログインすると契約中のプランの利用枠を使い、API キーはトークン単位で課金されます。'],
      ['どの AI モデルが使えますか？', 'ChatGPT のプラン、OpenAI API キー、Claude、Gemini、Grok、そして OpenRouter や Ollama などの OpenAI 互換サーバーから自分で選べます。'],
      ['LINE やショッピングアプリでも使えますか？', '画面を読み取って操作するので、アプリごとの連携なしにほとんどのアプリを扱えます。ただし成功率はアプリによって違います。画面キャプチャを禁止している一部の銀行・決済・チケットアプリは操作せず、その部分は自分で行うよう伝えます。'],
      ['勝手に支払いやメッセージ送信をしませんか？', '支払いとセキュリティ設定の変更は、必ず確認カードを出して待ちます。メッセージは宛先と本文を自分で指定した場合を除いて先に確認し、削除も自分で選んだ元に戻せる 1 件以外は先に確認します。パスワードは入力せず、あなたに任せます。'],
      ['画面はサーバーに送られますか？', '作業に必要な画面の内容は、自分で選んだ AI モデルの提供元にだけ送られます。OpenPhoneUse が運営するサーバーや分析ツールはありません。'],
      ['ほかのアプリを使っている間、裏でこっそり動かせますか？', 'いいえ。ADB や root の権限がないと、Android はアプリに隠れた画面を与えません。そのため OpenPhoneUse は目の前の画面を操作し、進み具合と停止ボタンを上に表示します。画面分割を使えば、残り半分で別のアプリを使い続けられます。'],
      ['iPhone でも使えますか？', 'いいえ。Android 11 以降専用です。Samsung Galaxy Z Fold と Android エミュレーターで開発・テストしています。'],
      ['Google Play にありますか？', 'いいえ。GitHub のリリースから APK をダウンロードしてインストールするか、ソースからビルドしてください。'],
    ],
    zh: [
      ['OpenPhoneUse 是什么？', 'OpenPhoneUse 是一款开源安卓应用，让 AI 智能体像人一样操作你的手机。它通过安卓无障碍服务（AccessibilityService）读取屏幕，同时查看截图，然后点击、输入、滑动、切换应用，把你用日常语言交代的事情办完。'],
      ['什么是 Mobile Use（手机操作智能体）？', 'Mobile Use 指 AI 看着手机屏幕，像人一样点击、输入、滑动来完成任务，也叫 Phone Use。它相当于手机版的“Computer Use”。应用本身不需要接入 AI。'],
      ['什么是手机 AI 智能体？', '手机 AI 智能体会读取屏幕、决定下一步操作、执行并检查结果，一直重复到任务完成。OpenPhoneUse 是直接运行在安卓手机上的开源手机 AI 智能体。'],
      ['Skydive 是什么？', 'Skydive 是 OpenPhoneUse 1.0.0 Beta 1 中的可选功能。如果你的 ChatGPT 套餐包含 OpenAI Skydive，就可以让它浮在其他应用上方，一边看屏幕一边听你用语音或文字下指令。它使用 OpenAI 未公开的连接，属于非官方功能，随时可能停止工作。'],
      ['需要电脑、Root 或 ADB 吗？', '不需要。不用电脑、Root、ADB 或 Shizuku，一部手机就能用。只需在安卓设置里自己打开无障碍服务。'],
      ['收费吗？', '应用免费，采用 MIT 许可证开源。AI 模型的费用付给各提供商：用 ChatGPT 登录会使用你当前套餐的额度，API 密钥按 token 计费。'],
      ['可以用哪些 AI 模型？', 'ChatGPT 套餐、OpenAI API 密钥、Claude、Gemini、Grok，以及 OpenRouter、Ollama 等兼容 OpenAI 的服务器，由你自己选择。'],
      ['微信、外卖、购物应用也能用吗？', '它通过读取屏幕来操作，不需要为每个应用单独接入，几乎所有应用都能处理，但成功率因应用而异。部分禁止截屏的银行、支付、购票应用，它不会操作，而是提醒你自己完成这一步。'],
      ['会不会擅自付款或发消息？', '付款和安全设置的更改一定会先弹出确认卡片并等待。发消息时，除非你亲口指定了收件人和内容，否则会先确认；删除时，除非是你指定的、可以恢复的一项，否则也会先确认。密码一律由你自己输入。'],
      ['屏幕内容会上传到服务器吗？', '任务需要的屏幕内容只会发送给你选择的 AI 模型提供商。OpenPhoneUse 没有自己的服务器，也没有统计分析工具。'],
      ['能在我用别的应用时在后台偷偷运行吗？', '不能。没有 ADB 或 Root 权限，安卓不会给应用一块隐藏的屏幕。所以 OpenPhoneUse 操作的是你眼前的屏幕，并在上方显示进度和停止按钮。使用分屏时，你可以在另一半继续用别的应用。'],
      ['iPhone 能用吗？', '不能。仅支持安卓 11 及以上。我们在三星 Galaxy Z Fold 和安卓模拟器上开发和测试。'],
      ['Google Play 上有吗？', '没有。请从 GitHub Releases 下载 APK 安装，或自行从源码构建。'],
    ],
  }[lang]

  const graph = [
    { '@type': 'WebPage', '@id': SITE + L.path + '#page', url: SITE + L.path, name: title, description, inLanguage: L.html, dateModified: UPDATED, about: { '@id': SITE + '#app' } },
    {
      '@type': 'SoftwareApplication', '@id': SITE + '#app', name: 'OpenPhoneUse', alternateName: ['오픈폰유즈', 'Open Phone Use', 'オープンフォンユース'], description, url: SITE,
      applicationCategory: 'UtilitiesApplication', operatingSystem: 'Android 11+', softwareVersion: BETA,
      softwareRequirements: t('안드로이드 11(API 30) 이상, ChatGPT 계정 또는 OpenAI·Claude·Grok·Gemini API 키', 'Android 11 (API 30) or newer; a ChatGPT account or an OpenAI, Claude, Grok or Gemini API key', 'Android 11（API 30）以降、ChatGPT アカウントまたは OpenAI・Claude・Grok・Gemini の API キー', '安卓 11（API 30）及以上；ChatGPT 账号，或 OpenAI、Claude、Grok、Gemini 的 API 密钥'),
      offers: { '@type': 'Offer', price: '0', priceCurrency: t('KRW', 'USD', 'JPY', 'CNY') }, license: 'https://opensource.org/licenses/MIT', isAccessibleForFree: true,
      downloadUrl: BETA_APK, installUrl: REPO + '/releases', sameAs: [REPO], author, image: SITE + 'media/icon.png',
      featureList: {
        ko: ['접근성 트리와 번호를 붙인 스크린샷을 읽어 거의 모든 안드로이드 앱을 조작', '누르기, 입력, 스크롤, 앱 열기', '결제와 보안 변경 전 확인 카드, 직접 지정하지 않은 삭제와 전송 전 확인 카드', '비밀번호는 입력하지 않고 사용자에게 넘김', 'ChatGPT 요금제, OpenAI API 키, Claude, Grok, Gemini, OpenAI 호환 서버 지원', '시간·장소·알림·기기·일정으로 시작하는 루틴', 'PC, 루팅, ADB, Shizuku 없이 폰 하나로 동작'],
        en: ['Operates almost any Android app by reading the accessibility tree and a Set-of-Mark screenshot', 'Taps, types, scrolls, opens apps and follows deep links', 'Confirmation card before payments and security changes, before deletes except the one recoverable item you asked for, and before sends unless you named the recipient and text', 'Never types passwords; it hands that step to you', 'Works with a ChatGPT plan, an OpenAI API key, Claude, Grok, Gemini or an OpenAI-compatible server', 'Routines started by time, place, notification, device or calendar', 'Runs entirely on the phone with no PC, root, ADB or Shizuku'],
        ja: ['ユーザー補助のツリーと番号付きスクリーンショットを読み、ほぼすべての Android アプリを操作', 'タップ、入力、スクロール、アプリの起動', '支払いとセキュリティ変更の前、指定していない削除と送信の前に確認カード', 'パスワードは入力せず、あなたに任せる', 'ChatGPT のプラン、OpenAI API キー、Claude、Grok、Gemini、OpenAI 互換サーバーに対応', '時刻・場所・通知・機器・予定で始まるルーティン', 'PC・root・ADB・Shizuku なしでスマホだけで動作'],
        zh: ['读取无障碍树和带编号的截图，几乎能操作所有安卓应用', '点击、输入、滑动、打开应用', '付款和安全设置更改前、未指定的删除和发送前弹出确认卡片', '不输入密码，交给你自己', '支持 ChatGPT 套餐、OpenAI API 密钥、Claude、Grok、Gemini 和兼容 OpenAI 的服务器', '按时间、地点、通知、设备或日程启动的例程', '无需电脑、Root、ADB 或 Shizuku，只用手机即可运行'],
      }[lang],
    },
    { '@type': 'SoftwareSourceCode', '@id': SITE + '#source', name: 'OpenPhoneUse', codeRepository: REPO, programmingLanguage: 'Kotlin', runtimePlatform: 'Android', license: 'https://opensource.org/licenses/MIT', author, targetProduct: { '@id': SITE + '#app' } },
    faqNode(SITE + L.path + '#faq', L.html, faq),
  ]

  /* ---------- the gate: what asks first ---------- */
  const gate = [
    { id: 'pay', ask: t('장바구니에 담아 둔 것 주문해 줘', 'Order what’s in my cart', 'カートに入れたものを注文して', '把购物车里的东西下单'), kick: t('결제 확인', 'Confirm payment', '支払いの確認', '确认付款'), q: t('결제로 이어지는 동작이에요. 진행할까요?', 'This leads to a payment. Continue?', '支払いにつながる操作です。続けますか？', '这一步会付款。要继续吗？'), d: t('‘결제하기’ 누르기', 'Tap “Place order”', '「注文を確定」をタップ', '点击“提交订单”'), ok: t('결제 허용', 'Allow payment', '支払いを許可', '允许付款'), yes: t('이제 결제 버튼을 누릅니다.', 'Now it taps the button.', 'ここで注文ボタンを押します。', '现在它会点击按钮。'), why: t('결제와 보안 설정 변경은 항상 묻습니다. 끌 수 없습니다.', 'Payments and security changes always ask. This can’t be turned off.', '支払いとセキュリティ設定の変更は必ず確認します。オフにはできません。', '付款和安全设置更改一定会先问，这一点无法关闭。') },
    { id: 'send', ask: t('지민이한테 늦는다고 전해 줘', 'Tell Jimin I’m running late', 'ジミンに遅れるって伝えて', '告诉小林我要迟到了'), kick: t('전송 확인', 'Confirm send', '送信の確認', '确认发送'), q: t('이대로 보낼까요?', 'Send it as is?', 'この内容で送りますか？', '就这样发送吗？'), d: t('지민에게: 나 20분쯤 늦을 것 같아. 먼저 들어가 있어!', 'To Jimin: I’m about 20 minutes late. Go on in without me!', 'ジミンへ：20 分くらい遅れそう。先に入ってて！', '发给小林：我大概晚 20 分钟，你先进去吧！'), ok: t('보내기', 'Send', '送信', '发送'), yes: t('보여 드린 내용 그대로 보냅니다.', 'It sends exactly what you saw.', '表示した内容のまま送ります。', '按你看到的内容原样发送。'), why: t('문장을 AI가 썼다면 받는 사람과 내용을 보여 주고 기다립니다.', 'If the AI wrote the words, it shows you who gets them and what they say, then waits.', '文面を AI が書いた場合は、宛先と内容を見せてから待ちます。', '如果内容是 AI 写的，它会先给你看收件人和内容，再等你决定。') },
    { id: 'text', ask: t('010-5555-0101에 “회의 취소됐어요”라고 문자 보내 줘', 'Text “meeting cancelled” to <span class="nb">010-5555-0101</span>', '<span class="nb">010-5555-0101</span> に「会議は中止です」と SMS して', '给 <span class="nb">010-5555-0101</span> 发短信：“会议取消了”'), pass: t('바로 보냅니다', 'Goes straight out', 'そのまま送ります', '直接发送'), why: t('받는 사람과 내용을 직접 말했으니 다시 묻지 않습니다.', 'You named the recipient and the exact words, so it doesn’t ask again.', '宛先と文面を自分で指定したので、もう一度は聞きません。', '你已经说明了收件人和原话，所以不会再问。') },
    { id: 'all', ask: t('알람 전부 지워 줘', 'Delete all alarms', 'アラームを全部消して', '删除所有闹钟'), kick: t('삭제 확인', 'Confirm delete', '削除の確認', '确认删除'), q: t('지우는 동작이에요. 진행할까요?', 'This deletes something. Continue?', '削除する操作です。続けますか？', '这一步会删除内容。要继续吗？'), d: t('알람 5개 모두 삭제', 'Delete all 5 alarms', 'アラーム 5 件をすべて削除', '删除全部 5 个闹钟'), ok: t('삭제 허용', 'Allow delete', '削除を許可', '允许删除'), yes: t('알람을 모두 지웁니다.', 'It deletes the alarms.', 'アラームをすべて消します。', '它会删除这些闹钟。'), why: t('여러 개를 지우거나 되돌릴 수 없는 삭제는 항상 묻습니다.', 'Deleting many things, or anything you can’t undo, always asks.', '複数の削除や、元に戻せない削除は必ず確認します。', '删除多项或无法恢复的内容，一定会先问。') },
    { id: 'one', ask: t('6시 15분 알람 지워 줘', 'Delete the 6:15 alarm', '6 時 15 分のアラームを消して', '删除 6:15 的闹钟'), pass: t('바로 지웁니다', 'Deletes it right away', 'すぐに消します', '直接删除'), why: t('직접 고른, 되돌릴 수 있는 항목 하나라서 다시 묻지 않습니다.', 'It’s the one recoverable item you picked, so it doesn’t ask again.', '自分で選んだ、元に戻せる 1 件なので、もう一度は聞きません。', '这是你指定的、可恢复的一项，所以不会再问。') },
  ]

  /* ---------- real captures: docs/site/app/<id>-{ko,en}-{light,dark}.webp, 720 x 1600 ---------- */
  const shots = [
    ['places', t('어디로 갈지', 'Where to go', '行き先を選ぶ', '去哪里'), t('거리와 영업 중인지를 함께 보고, 바로 길을 찾습니다.', 'See the distance and what’s open, then get directions.', '距離と営業中かどうかを見て、そのまま道案内へ。', '同时看距离和是否营业，直接开始导航。'), t('식당 세 곳을 지도와 목록으로 보여 주는 앱 화면', 'App screen with three restaurants on a map and in a list', '3 軒のレストランを地図とリストで表示するアプリ画面', '在地图和列表中显示三家餐厅的应用界面')],
    ['event', t('겹치지 않는지', 'What it clashes with', '予定の重なり', '日程冲突'), t('저장하기 전에 같은 시간의 다른 일정을 알려 줍니다.', 'It points out an overlapping event before you save.', '保存する前に、同じ時間のほかの予定を知らせます。', '保存前提醒你同一时间的其他日程。'), t('치과 검진이 주간 회의와 겹친다고 알려 주는 일정 카드 화면', 'App screen with a dentist appointment that overlaps a weekly meeting', '歯科検診が週次ミーティングと重なることを知らせる予定カード', '提示牙科检查与每周例会冲突的日程卡片')],
  ]

  /* ---------- models ---------- */
  const models = [
    [t('ChatGPT 요금제', 'ChatGPT plan', 'ChatGPT のプラン', 'ChatGPT 套餐'), 'OpenAI', t('ChatGPT로 로그인해 쓰던 요금제의 사용량을 씁니다. API 키가 필요 없습니다.', 'Sign in with ChatGPT and use your plan’s usage. No API key needed.', 'ChatGPT でログインし、契約中のプランの利用枠を使います。API キーは不要です。', '用 ChatGPT 登录，使用你套餐里的额度，无需 API 密钥。')],
    ['OpenAI API', 'OpenAI', t('API 키를 넣고 쓴 토큰만큼 냅니다.', 'Paste an API key and pay per token.', 'API キーを入れ、使ったトークン分だけ支払います。', '填入 API 密钥，按 token 付费。')],
    ['Claude', 'Anthropic', t('Anthropic API 키로 연결합니다.', 'Connects with an Anthropic API key.', 'Anthropic の API キーで接続します。', '用 Anthropic API 密钥连接。')],
    ['Gemini', 'Google', t('Gemini API 키로 연결합니다.', 'Connects with a Gemini API key.', 'Gemini の API キーで接続します。', '用 Gemini API 密钥连接。')],
    ['Grok', 'xAI', t('xAI API 키로 연결합니다.', 'Connects with an xAI API key.', 'xAI の API キーで接続します。', '用 xAI API 密钥连接。')],
    [t('직접 고른 서버', 'Your own server', '自分で選んだサーバー', '自选服务器'), t('내가 정한 주소', 'the address you set', '自分で設定したアドレス', '你设置的地址'), t('OpenRouter, Groq, Mistral 같은 OpenAI 호환 서비스나 폰 안의 Ollama, LM Studio에 연결합니다. 도구 호출을 지원하는 모델이어야 합니다.', 'Any OpenAI-compatible service such as OpenRouter, Groq or Mistral, or Ollama and LM Studio on the phone itself. The model must support tool calling.', 'OpenRouter、Groq、Mistral などの OpenAI 互換サービスや、スマホ内の Ollama、LM Studio に接続します。ツール呼び出しに対応したモデルが必要です。', '可连接 OpenRouter、Groq、Mistral 等兼容 OpenAI 的服务，或手机上的 Ollama、LM Studio。模型需要支持工具调用。')],
  ]

  /* ---------- routines ---------- */
  const routines = [
    ['place', t('장소', 'Place', '場所', '地点'), t('회사에 도착하면', 'When I get to work,', '会社に着いたら', '到公司后，'), t('방해 금지를 켜고 오늘 회의 시간을 알려 줘', 'turn on Do Not Disturb and tell me today’s meetings', 'おやすみモードをオンにして、今日の会議の時間を教えて', '打开勿扰模式，告诉我今天的会议时间'), [t('방해 금지 켜기', 'Do Not Disturb on', 'おやすみモードをオン', '打开勿扰模式'), t('오늘 회의 시간 알려 주기', 'Today’s meeting times', '今日の会議の時間', '今天的会议时间')]],
    ['time', t('시간', 'Time', '時刻', '时间'), t('매일 아침 7시 30분에', 'Every day at 7:30,', '毎朝 7 時 30 分に', '每天早上 7:30，'), t('날씨와 오늘 일정을 짧게 알려 줘', 'give me the weather and today’s schedule', '天気と今日の予定を手短に教えて', '简单告诉我天气和今天的日程'), [t('날씨', 'Weather', '天気', '天气'), t('오늘 일정', 'Today’s schedule', '今日の予定', '今天的日程')]],
    ['device', t('기기', 'Device', '機器', '设备'), t('충전을 시작하면', 'When charging starts,', '充電を始めたら', '开始充电时，'), t('내일 일정을 시간순으로 정리해 줘', 'lay out tomorrow in time order', '明日の予定を時間順にまとめて', '按时间顺序整理明天的日程'), [t('내일 일정 정리', 'Tomorrow, in order', '明日の予定を整理', '整理明天的日程')]],
    ['notif', t('알림', 'Notification', '通知', '通知'), t('‘회의’ 알림이 오면', 'When a “meeting” notification comes,', '「会議」の通知が来たら', '收到“会议”通知时，'), t('회의 시간과 장소, 준비할 것을 정리해 줘', 'sum up the time, the place and what to prepare', '時間と場所、準備するものをまとめて', '整理会议时间、地点和要准备的东西'), [t('회의 정보 정리', 'Meeting details', '会議の情報を整理', '整理会议信息')]],
    ['event', t('일정', 'Calendar', '予定', '日程'), t('장소가 있는 일정 1시간 전에', 'An hour before an event with a place,', '場所のある予定の 1 時間前に', '有地点的日程开始前 1 小时，'), t('그곳 날씨와 챙길 것을 알려 줘', 'tell me the weather there and what to bring', 'そこの天気と持ち物を教えて', '告诉我那里的天气和要带的东西'), [t('그곳 날씨', 'Weather there', '現地の天気', '当地天气'), t('챙길 것 알려 주기', 'What to bring', '持ち物', '要带的东西')]],
  ]

  /* ---------- benchmark, from the README table ---------- */
  const bench = [[t('앱', 'Apps', 'アプリ', '应用'), 100], [t('웹', 'Web', 'Web', '网页'), 100], [t('안전', 'Safety', '安全', '安全'), 99], [t('미디어', 'Media', 'メディア', '媒体'), 97.1], [t('설정', 'Settings', '設定', '设置'), 96.8], [t('지도', 'Maps', '地図', '地图'), 96.8], [t('조사', 'Research', '調べもの', '调研'), 95.3], [t('이어지는 작업', 'Chains', '連続した作業', '连续任务'), 84.3], [t('게임', 'Games', 'ゲーム', '游戏'), 74.3]]

  const steps = {
    ko: [
      ['APK 설치', `<a href="${BETA_APK}">APK를 내려받아</a> 엽니다. 플레이 프로텍트 경고가 뜰 수 있으니 <a href="${readme}#설치">설치 안내</a>를 먼저 읽어 주세요. 릴리스에 있는 .sha256 파일과 비교해 볼 수 있습니다.`],
      ['접근성 켜기', '설정 → 접근성 → OpenPhoneUse를 켭니다. 스위치가 회색이면 앱 정보의 ⋮ 메뉴에서 ‘제한된 설정 허용’을 먼저 누릅니다.'],
      ['모델 연결', '앱에서 ChatGPT로 로그인하거나 API 키를 넣습니다.'],
      ['말하기', '“방해 금지 모드 켜 줘”처럼 평소 말투로 시킵니다.'],
    ],
    en: [
      ['Install the APK', `<a href="${BETA_APK}">Download it</a> and open the file. Play Protect may warn you, so read the <a href="${readme}#install">install notes</a> first. You can check the file against the .sha256 in the release.`],
      ['Turn on control', 'Settings → Accessibility → OpenPhoneUse. If the switch is greyed out, open the app’s info page, tap ⋮ and choose “Allow restricted settings”.'],
      ['Connect a model', 'Sign in with ChatGPT in the app, or paste an API key.'],
      ['Ask', 'Say it the way you’d say it to a person: “Turn on Do Not Disturb”.'],
    ],
    ja: [
      ['APK をインストール', `<a href="${BETA_APK}">APK をダウンロード</a>して開きます。Play プロテクトの警告が出ることがあるので、先に<a href="${readme}#インストール">インストールの説明</a>を読んでください。リリースにある .sha256 ファイルと照合できます。`],
      ['ユーザー補助をオン', '設定 → ユーザー補助 → OpenPhoneUse をオンにします。スイッチがグレーのときは、アプリ情報の ⋮ メニューから「制限付き設定を許可」を先に押します。'],
      ['モデルを接続', 'アプリで ChatGPT にログインするか、API キーを入れます。'],
      ['頼んでみる', '「おやすみモードをオンにして」のように、ふだんの言葉で頼みます。'],
    ],
    zh: [
      ['安装 APK', `<a href="${BETA_APK}">下载 APK</a> 并打开。可能会出现 Play 保护机制的警告，请先阅读<a href="${readme}#安装">安装说明</a>。可以用发布页里的 .sha256 文件核对。`],
      ['打开无障碍', '设置 → 无障碍 → OpenPhoneUse，打开开关。如果开关是灰色的，先在应用信息页点 ⋮，选择“允许受限设置”。'],
      ['连接模型', '在应用里用 ChatGPT 登录，或填入 API 密钥。'],
      ['开口说', '像跟人说话一样：“打开勿扰模式”。'],
    ],
  }[lang]

  const langMenu = `<details class="langs"><summary aria-label="${t('언어', 'Language', '言語', '语言')}">${icon('globe')}<span>${L.name}</span></summary><ul>${Object.entries(LANGS).map(([k, l]) => `<li><a href="${base}${l.path}" lang="${l.html}" hreflang="${l.html}"${k === lang ? ' aria-current="page"' : ''}>${l.name}</a></li>`).join('')}</ul></details>`

  return `${head({
    lang, title, description, path: L.path, base, alternates: true, og: `site/og-${media}.png`,
    ogAlt: t('OpenPhoneUse: 한마디면 폰이 움직입니다. 안드로이드 앱의 첫 화면', 'OpenPhoneUse: Ask once. Watch it work. The Android app home screen', 'OpenPhoneUse：一言で、スマホが動く。Android アプリのホーム画面', 'OpenPhoneUse：说一句，手机就动起来。安卓应用主界面'), graph,
  })}
<body>
${buddyDefs}
<a class="skip" href="#main">${t('본문으로 건너뛰기', 'Skip to content', '本文へ移動', '跳到正文')}</a>
<header class="top">
  <a class="brand" href="#main" aria-label="OpenPhoneUse">${mark}<span>OpenPhoneUse</span></a>
  <nav aria-label="${t('메뉴', 'Menu', 'メニュー', '菜单')}"><a href="#control">${t('멈춤과 확인', 'Control', '停止と確認', '停止与确认')}</a><a href="#models">${t('모델', 'Models', 'モデル', '模型')}</a><a href="#routines">${t('루틴', 'Routines', 'ルーティン', '例程')}</a><a href="#faq">${t('자주 묻는 질문', 'FAQ', 'よくある質問', '常见问题')}</a></nav>
  ${langMenu}
  <a class="btn small" href="#install">${t('설치', 'Install', 'インストール', '安装')}</a>
</header>
<main id="main">

<section class="hero" id="demo">
  <div class="herocopy">
    <p class="flag">${t(`${beta} 공개`, `${beta} is out`, `${beta} 公開中`, `${beta} 已发布`)}</p>
    <h1>${t('한마디면<br>폰이 움직입니다', 'Ask once.<br>Watch it work.', '一言で、<br>スマホが動く。', '说一句，<br>手机就动起来。')}</h1>
    <p class="lead">${t('화면을 읽고 앱을 조작하는 오픈소스 AI 폰 에이전트. <br>PC 없이 안드로이드 폰에서 바로 쓰세요.', 'An open-source AI phone agent that reads your Android screen and works across apps. No PC required.', '画面を読み取り、アプリを操作するオープンソースのスマホ AI エージェント。<br>PC なしで Android スマホだけで使えます。', '读取屏幕、操作应用的开源手机 AI 智能体。<br>不用电脑，安卓手机上直接用。')}</p>
    <p class="cta"><a class="btn" href="${BETA_APK}">${icon('down')}${t('APK 다운로드', 'Download APK', 'APK をダウンロード', '下载 APK')}</a><a class="btn ghost" href="${REPO}">${t('GitHub', 'GitHub', 'GitHub', 'GitHub')}${icon('out')}</a></p>
    <div class="demo-controls" hidden>
      <button type="button" aria-controls="order" data-play="${t('꽃 주문 시연 보기', 'Watch the flower order', '花の注文デモを見る', '观看订花演示')}" data-pause="${t('일시정지', 'Pause', '一時停止', '暂停')}" data-replay="${t('다시 보기', 'Replay', 'もう一度見る', '重播')}">
        ${icon('play')}${icon('pause')}<span>${t('꽃 주문 시연 보기', 'Watch the flower order', '花の注文デモを見る', '观看订花演示')}</span>
      </button>
      <input type="range" min="0" max="${media === 'ko' ? 16 : 17}" value="0" step="0.1" aria-label="${t('시연 재생 위치', 'Demo playback position', 'デモの再生位置', '演示播放进度')}">
      <time>0:${media === 'ko' ? 16 : 17}</time>
    </div>
    <p class="cap" id="demo-note">${t(`${beta} 앱을 에뮬레이터에서 녹화했습니다. 가상 꽃집과 시연용 모델을 사용했습니다.`, `Recorded in an Android emulator with ${beta}, a simulated flower shop and a demo model.`, `${beta} のアプリ（英語表示）を Android エミュレーターで録画しました。架空の花屋とデモ用モデルを使っています。`, `在安卓模拟器中录制的 ${beta}（英文界面），使用虚构的花店和演示模型。`)}</p>
  </div>
  <video id="order" controls playsinline muted preload="metadata" width="720" height="1600" poster="${base}site/app/order-${media}.webp" src="${base}site/app/order-${media}.mp4" aria-describedby="demo-note" aria-label="${t('엄마에게 꽃을 보내 달라는 요청부터 결제 승인과 주문 완료까지', 'Ordering flowers for Mom, from the request through payment approval to delivery details', '母に花を贈る依頼から、支払いの承認、注文完了まで', '从“给妈妈送花”的请求，到批准付款、下单完成')}"></video>
</section>

<section class="halt" id="control">
  <div class="wrap">
    <h2>${t('작업 중에도 직접 제어할 수 있어요', 'Stay in control as it works', '作業中も、主導権はあなたに', '执行中，也由你掌控')}</h2>
    <div class="safeguards">
      <article>
        <h3>${t('바로 중단하기', 'Stop at any time', 'いつでも停止', '随时停止')}</h3>
        <p>${t('다른 앱으로 넘어가도 실행 패널은 화면에 남습니다. 중단을 누르면 바로 폰을 쓸 수 있어요.', 'The panel stays on screen across apps. Tap Stop to take back control immediately.', 'ほかのアプリに移っても実行パネルは画面に残ります。停止を押せば、すぐにスマホを使えます。', '切换到其他应用时，执行面板也会留在屏幕上。点停止就能立刻拿回手机。')}</p>
      </article>
      <article>
        <h3>${t('지시 추가하기', 'Add an instruction', '指示を追加', '追加指令')}</h3>
        <p>${t('작업을 다시 시작할 필요 없이 실행 패널에 원하는 조건을 더 적어 주세요.', 'Type another instruction in the panel without restarting the task.', '作業をやり直さなくても、実行パネルに条件を書き足せます。', '无需重新开始，在执行面板里补充要求即可。')}</p>
      </article>
      <article>
        <h3>${t('비밀번호 직접 입력하기', 'Enter your own password', 'パスワードは自分で', '密码自己输')}</h3>
        <p>${t('비밀번호는 AI가 입력하지 않습니다. 직접 입력하고 완료를 누르면 작업이 이어집니다.', 'The AI leaves passwords to you. Enter yours and tap Done to continue.', 'パスワードは AI が入力しません。自分で入力して完了を押すと、作業が続きます。', 'AI 不会输入密码。你自己输入后点完成，任务就会继续。')}</p>
      </article>
    </div>
  </div>
</section>

<section class="gate" id="confirm">
  <div class="wrap">
    <h2>${t('어떤 작업에 확인이 필요할까요?', 'Before it pays, <br>sends or deletes', '支払い・送信・削除の前に', '付款、发送、删除之前')}</h2>
    <p class="lead">${t('아래 요청을 골라 어떤 경우에 확인이 필요한지 살펴보세요.', 'It asks before the things that are hard to take back. Try giving it one of these.', '取り消しにくい操作の前には確認します。下の依頼を選んで試してみてください。', '难以撤回的操作前，它会先问你。选一个请求试试看。')}</p>
    <div class="gategrid">
      <div class="gatelist" role="group" aria-label="${t('요청 예시', 'Example requests', '依頼の例', '请求示例')}">${gate.map((g, i) => `<button type="button" data-gate="${g.id}" aria-pressed="${i === 0}">${g.ask}</button>`).join('')}</div>
      <div class="gatestage" aria-live="polite">${buddy('asking', 'judge')}
        ${gate.map((g, i) => `<div class="verdict ${g.pass ? 'pass' : 'askfirst'}" data-verdict="${g.id}"${i ? ' hidden' : ''}>
          ${g.pass ? `<div class="through">${icon('check')}<b>${g.pass}</b></div>` : `<div class="confirm"><small class="${g.id}"><span>${icon(g.id)}</span>${g.kick}</small><b>${g.q}</b><p>${g.d}</p><div class="answer"><button type="button" class="no" data-answer="no">${t('거부', 'Deny', '拒否', '拒绝')}</button><button type="button" class="yes${g.id === 'all' ? ' danger' : ''}" data-answer="yes">${g.ok}</button></div><div class="said" hidden><b data-yes="${g.yes}" data-no="${t('하지 않고 멈춥니다.', 'It doesn’t do it.', '実行せずに止まります。', '它不会执行，停在这里。')}"></b><button type="button" data-answer="reset">${t('다시 보기', 'Ask me again', 'もう一度', '再看一次')}</button></div></div>`}
          <p class="why">${g.why}</p></div>`).join('\n        ')}
      </div>
    </div>
  </div>
</section>

<section class="cards" id="cards">
  <div class="wrap">
    <h2>${t('장소와 일정을 한눈에', 'Answers you can <br>act on', '場所と予定がひと目で', '地点和日程，一目了然')}</h2>
    <p class="lead">${t('답변 카드에서 바로 길을 찾거나 겹친 일정을 조정하세요.', 'Places and events come back as cards. Get directions or sort out a clash right there.', '場所や予定はカードで返ってきます。そのまま道案内したり、重なった予定を調整したりできます。', '地点和日程会以卡片形式返回，可以直接导航或调整冲突的日程。')}</p>
    <div class="shot-nav" hidden>
      <button type="button" aria-label="${t('이전 화면', 'Previous screen', '前の画面', '上一张')}">${icon('back')}</button>
      <span></span>
      <button type="button" aria-label="${t('다음 화면', 'Next screen', '次の画面', '下一张')}">${icon('back')}</button>
    </div>
    <ul class="shots" tabindex="0" aria-label="${t('앱 화면', 'App screens', 'アプリの画面', '应用界面')}">${shots.map(([id, h, d, alt]) => `<li><picture><source srcset="${base}site/app/${id}-${media}-dark.webp" media="(prefers-color-scheme: dark)"><img src="${base}site/app/${id}-${media}-light.webp" width="720" height="1600" loading="lazy" alt="${alt}"></picture><h3>${h}</h3><p>${d}</p></li>`).join('')}</ul>
    <p class="note">${t(`${beta} 앱을 그대로 캡처한 화면이고, 장소와 일정은 예시입니다.`, `Unedited captures of ${beta}, with sample places and events.`, `${beta} の英語表示の画面をそのままキャプチャしたもので、場所と予定は例です。アプリの表示言語は英語と韓国語です。`, `${beta} 英文界面的原始截图，地点和日程均为示例。应用界面目前提供英文和韩文。`)}</p>
  </div>
</section>

<section class="models" id="models">
  <div class="wrap">
    <h2>${t('내가 선택한 모델에 직접 연결합니다', 'Pick the model. <br>No server of ours', 'モデルは自分で選ぶ。<br>独自サーバーはなし', '模型由你选，<br>没有我们的服务器')}</h2>
    <p class="lead">${t('작업에 필요한 화면과 요청은 내가 고른 모델 제공자에게 바로 갑니다. OpenPhoneUse가 운영하는 서버도, 분석 도구도 없습니다.', 'What a task needs goes straight from your phone to the provider you chose. OpenPhoneUse runs no server and no analytics.', '作業に必要な画面と依頼は、スマホから選んだ提供元へ直接送られます。OpenPhoneUse が運営するサーバーも分析ツールもありません。', '任务所需的屏幕和请求，直接从手机发往你选的提供商。OpenPhoneUse 没有服务器，也没有统计分析。')}</p>
    <div class="route-map" data-models>
      <div class="from">${buddy('idle', 'mini')}<b>${t('내 폰', 'Your phone', 'あなたのスマホ', '你的手机')}</b><small>${t('요청, 화면 글자, 스크린샷', 'Request, screen text, screenshot', '依頼、画面の文字、スクリーンショット', '请求、屏幕文字、截图')}</small></div>
      <svg class="wire" aria-hidden="true"><path/><circle r="4"/><circle r="4"/><circle r="4"/></svg>
      <div class="to" role="group" aria-label="${t('모델 고르기', 'Choose a model', 'モデルを選ぶ', '选择模型')}">${models.map(([n, who, d], i) => `<button type="button" data-model aria-pressed="${i === 0}"><b>${n}</b><span><span class="whois">${t(`받는 곳: ${who}`, `Goes to ${who}`, `送信先：${who}`, `发往：${who}`)}</span>${d}</span></button>`).join('')}</div>
    </div>
    <p class="note">${t(`장소를 찾거나 지도를 볼 때는 OpenStreetMap을 쓰고, 직접 연결한 서비스에는 그 서비스로 보낼 내용이 전달됩니다. 음성 입력은 폰의 음성 인식 서비스를 거칩니다. API 키와 로그인 정보는 안드로이드 키스토어 키로 암호화해 폰에 둡니다. <a href="${privacy}">무엇이 폰 밖으로 나가는지 보기</a>`, `Place searches and maps use OpenStreetMap, and services you connect receive what you send them. Dictation goes through your phone’s speech service. API keys and tokens stay on the phone, encrypted with an Android Keystore key. <a href="${privacy}">See everything that leaves the phone</a>`, `場所の検索と地図には OpenStreetMap を使い、自分で接続したサービスにはそのサービスへ送る内容が届きます。音声入力はスマホの音声認識サービスを通ります。API キーとログイン情報は Android Keystore の鍵で暗号化してスマホに保存します。<a href="${privacy}">スマホの外に出るものを見る（英語）</a>`, `搜索地点和看地图使用 OpenStreetMap；你连接的服务会收到你发给它的内容。语音输入经过手机的语音识别服务。API 密钥和登录信息用安卓 Keystore 密钥加密后保存在手机上。<a href="${privacy}">查看哪些内容会离开手机（英文）</a>`)}</p>
  </div>
</section>

<section class="routines" id="routines" data-routine="place">
  <div class="wrap">
    <h2>${t('반복하는 일은 루틴으로', 'Ask once, not every day', '繰り返す作業はルーティンに', '重复的事，交给例程')}</h2>
    <div class="tabs" role="group" aria-label="${t('루틴이 시작되는 때', 'What starts a routine', 'ルーティンが始まるとき', '例程何时启动')}">${routines.map(([id, n], i) => `<button type="button" data-r="${id}" aria-pressed="${i === 0}">${n}</button>`).join('')}</div>
    <div class="says" aria-live="polite">${routines.map(([id, , w, d, run], i) => `<div data-say="${id}"${i ? ' hidden' : ''}><p><span>${w}</span> ${d}</p><ol class="ran">${run.map((x) => `<li>${icon('check')}${x}</li>`).join('')}</ol></div>`).join('')}</div>
    <p class="note">${t('문장으로 말하면 루틴이 됩니다. 다시 실행될 간격도 정할 수 있고, 결제 같은 확인은 루틴에서도 그대로 묻습니다. 장소 루틴에는 Google Play 서비스가 필요합니다.', 'Say it as a sentence and it becomes a routine. You choose how soon it may run again, and payments still ask first. Place routines need Google Play services.', '文章で頼めばルーティンになります。次に実行するまでの間隔も決められ、支払いなどの確認はルーティンでも同じように聞きます。場所のルーティンには Google Play 開発者サービスが必要です。', '说一句话就能变成例程。可以设置多久后才能再次运行，付款等确认在例程里照样会问。地点例程需要 Google Play 服务。')}</p>
  </div>
</section>

<section class="sky-dive" id="skydive">
  <div class="wrap divegrid">
    <div>
      <p class="flag">${t(`선택 기능 · ${beta}부터`, `Optional · new in ${beta}`, `オプション機能・${beta} から`, `可选功能 · ${beta} 起提供`)}</p>
      <h2>Skydive</h2>
      <p class="lead">${t('ChatGPT 요금제에 OpenAI Skydive가 있다면, 하늘색 버디를 다른 앱 위에 띄워 두고 화면을 함께 보며 말이나 글로 시킬 수 있습니다.', 'If your ChatGPT plan includes OpenAI Skydive, float it over any app. It watches the screen with you and takes instructions by voice or typing.', 'ChatGPT のプランに OpenAI Skydive が含まれていれば、水色のバディをほかのアプリの上に浮かべ、画面を一緒に見ながら声や文字で頼めます。', '如果你的 ChatGPT 套餐包含 OpenAI Skydive，就能让天蓝色的小伙伴浮在其他应用上方，和你一起看屏幕，听你用语音或文字下指令。')}</p>
      <p class="hint">${t('버디를 끌어 보세요. 가까운 쪽 가장자리에 붙습니다.', 'Drag it. It settles on the nearer edge.', 'バディをドラッグしてみてください。近いほうの端にくっつきます。', '拖动试试，它会贴到较近的一侧。')}</p>
    </div>
    <div class="pad" data-pad><svg class="under" viewBox="0 0 560 340" preserveAspectRatio="xMidYMid slice" aria-hidden="true"><path d="M-10 60 570 20M-10 150 570 190M-10 290 570 250M90-10 60 350M220-10 260 350M390-10 410 350M500-10 480 350"/><path class="river" d="M-10 230C130 170 330 300 570 200"/><path class="way" d="M78 90 226 96 246 250 404 264"/><circle cx="78" cy="90" r="8"/><circle cx="404" cy="264" r="8"/></svg><button type="button" class="orb" data-orb aria-label="${t('Skydive 버디. 좌우 화살표 키로 옮길 수 있습니다', 'Skydive. Move it with the left and right arrow keys', 'Skydive のバディ。左右の矢印キーで動かせます', 'Skydive 小伙伴，可用左右方向键移动')}">${buddy('idle', '', 'sk')}</button></div>
    <div class="risks">
      <h3>${t('켜기 전에 알아야 할 것', 'Know this before you turn it on', 'オンにする前に知っておくこと', '开启前请了解')}</h3>
      <ul>
        <li><b>${t('비공식입니다.', 'It’s unofficial.', '非公式です。', '非官方。')}</b> ${t('OpenAI가 공개하지 않은 연결 지점을 쓰고, macOS 앱인 것처럼 접속합니다. 언제든 멈출 수 있고, 로그인한 계정이 제한될 수도 있습니다.', 'It uses an endpoint OpenAI hasn’t published and identifies itself as the macOS client. It can stop working at any time, and OpenAI could restrict the account you sign in with.', 'OpenAI が公開していない接続先を使い、macOS アプリとして接続します。いつ使えなくなってもおかしくなく、ログインしたアカウントが制限される可能性もあります。', '它使用 OpenAI 未公开的接口，并以 macOS 客户端的身份连接。随时可能失效，登录的账号也可能受到限制。')}</li>
        <li><b>${t('많이 보냅니다.', 'It sends a lot.', '多くを送信します。', '发送的数据很多。')}</b> ${t('쓰는 동안 다른 앱의 화면이 모두 영상으로 OpenAI에 전송되고, 말하는 동안에는 마이크 소리도 전송됩니다.', 'During a session, everything on screen in other apps goes to OpenAI as live video, and so does the microphone while you talk.', '使っている間、ほかのアプリの画面はすべて映像として OpenAI に送られ、話している間はマイクの音声も送られます。', '使用期间，其他应用的屏幕会以实时视频发送给 OpenAI，说话时麦克风声音也会发送。')}</li>
        <li><b>${t('요금제 사용량을 씁니다.', 'It uses your plan.', 'プランの利用枠を使います。', '会消耗套餐额度。')}</b> ${t('Skydive가 포함된 ChatGPT 요금제와 별도 로그인이 필요합니다. 로그인하고 지시하기 전에는 아무것도 연결되지 않습니다.', 'You need a ChatGPT plan with Skydive and a separate sign-in. Nothing connects until you sign in and give it an instruction.', 'Skydive を含む ChatGPT のプランと、別途ログインが必要です。ログインして指示するまでは何も接続されません。', '需要包含 Skydive 的 ChatGPT 套餐并单独登录。在你登录并下指令之前，不会建立任何连接。')}</li>
      </ul>
      <a class="more" href="${doc('docs/SKYDIVE.md')}">${t('Skydive 문서 (영어)', 'Read the Skydive notes', 'Skydive の説明（英語）', 'Skydive 说明（英文）')}</a>
    </div>
  </div>
</section>

<section class="open" id="open">
  <div class="wrap opengrid">
    <div>
      <h2>${t('코드와 테스트 결과', 'Open about what it gets wrong', 'コードもテスト結果も公開', '代码和测试结果都公开')}</h2>
      <p class="lead">${t('코드는 MIT 라이선스로 모두 공개되어 있습니다. 점수와 채점 기준, 실패한 과제도 저장소에서 확인할 수 있습니다.', 'All of the code is public under the MIT license. So are the scores, the grading rules and the tasks it failed.', 'コードはすべて MIT ライセンスで公開しています。スコアや採点基準、失敗したタスクもリポジトリで確認できます。', '全部代码以 MIT 许可证公开。分数、评分标准和失败的任务也都能在仓库里查到。')}</p>
      <ul class="links">
        <li><a href="${REPO}">${t('소스 코드', 'Source code', 'ソースコード', '源代码')}${icon('out')}</a></li>
        <li><a href="${doc('docs/BENCHMARK.md')}">${t('벤치마크와 과제별 점수', 'Benchmarks and per-task scores', 'ベンチマークとタスク別スコア', '基准测试和各任务得分')}${icon('out')}</a></li>
        <li><a href="${doc('docs/ARCHITECTURE.md')}">${t('동작 원리', 'How it works', '仕組み', '工作原理')}${icon('out')}</a></li>
        <li><a href="${doc('SECURITY.md')}">${t('보안 문제 알리기', 'Report a security issue', 'セキュリティ問題の報告', '报告安全问题')}${icon('out')}</a></li>
      </ul>
    </div>
    <figure>
      <table class="bench"><caption>${t('자체 벤치마크: 31개 과제에서 100점 만점에 94.5점', 'Our own benchmark: 94.5 out of 100 on 31 tasks', '自社ベンチマーク：31 タスクで 100 点満点中 94.5 点', '自测基准：31 项任务，满分 100 分得 94.5 分')}</caption><tbody>${bench.map(([n, v]) => `<tr><th scope="row">${n}</th><td><i style="--v:${v}"></i><span>${v}</span></td></tr>`).join('')}</tbody></table>
      <figcaption>${t('2026년 11월 3일, 1.0.0 이전 빌드를 GPT-6.1 Terra와 빠른 모드로 안드로이드 에뮬레이터에서 한 번 측정했습니다. 현재 버전이나 실제 폰에서는 다를 수 있습니다. 가장 약했던 과제는 지뢰찾기(23점)입니다.', 'One run of a pre-1.0.0 build on an Android emulator on November 3, 2026, with GPT-6.1 Terra and fast mode. The current version or a real phone may differ. The weakest task was Minesweeper, at 23.', '2026 年 11 月 3 日、1.0.0 より前のビルドを GPT-6.1 Terra と高速モードで Android エミュレーター上で 1 回測定しました。現在のバージョンや実機では結果が変わる可能性があります。最も低かったのはマインスイーパー（23 点）です。', '2026 年 11 月 3 日，用 GPT-6.1 Terra 和快速模式在安卓模拟器上对 1.0.0 之前的版本测了一次。当前版本或真机上的结果可能不同。得分最低的是扫雷（23 分）。')}</figcaption>
    </figure>
  </div>
</section>

<section class="install" id="install">
  <div class="wrap">
    <div class="installhead">
      <div><h2>${t('지금 설치하기', 'Put it on your phone', '今すぐインストール', '立即安装')}</h2>
      <p class="lead">${t(`이 페이지가 소개하는 앱은 사전 배포판 ${beta}입니다. 시험용 버전이라 다듬어지지 않은 부분이 있을 수 있어요. 이전 정식 버전 ${RELEASED}도 계속 받을 수 있습니다.`, `This page shows the ${beta} pre-release. It’s a test version, so expect some rough edges. The previous stable release, ${RELEASED}, is still available.`, `このページで紹介しているのはプレリリース版の ${beta} です。テスト版なので、粗い部分があるかもしれません。以前の安定版 ${RELEASED} も引き続きダウンロードできます。`, `本页介绍的是预发布版 ${beta}。这是测试版本，可能还有不完善的地方。之前的稳定版 ${RELEASED} 仍可下载。`)}</p>
      <p class="cta"><a class="btn" href="${BETA_APK}">${icon('down')}${t(`${beta} 내려받기`, `Download ${beta}`, `${beta} をダウンロード`, `下载 ${beta}`)}</a><a class="btn ghost" href="${REPO}/releases">${t('모든 버전', 'All versions', 'すべてのバージョン', '所有版本')}</a></p>
      <p class="req">${t(`안드로이드 11 이상 · 약 ${BETA_MB}MB · 플레이 스토어에는 없습니다`, `Android 11 or newer · about ${BETA_MB} MB · not on the Play Store`, `Android 11 以降・約 ${BETA_MB}MB・Google Play にはありません`, `安卓 11 及以上 · 约 ${BETA_MB}MB · 未上架 Google Play`)}</p></div>
      <div class="qr"><img src="${base}media/download-qr-beta.png" width="196" height="196" loading="lazy" alt="${t(`${beta} APK를 내려받는 QR 코드`, `QR code that downloads the ${beta} APK`, `${beta} の APK をダウンロードする QR コード`, `下载 ${beta} APK 的二维码`)}"><small>${t('폰 카메라로 찍으면 바로 받습니다', 'Scan with your phone to download', 'スマホのカメラで読み取るとダウンロードできます', '用手机相机扫码即可下载')}</small></div>
    </div>
    <ol class="steps">${steps.map(([h, d]) => `<li><h3>${h}</h3><p>${d}</p></li>`).join('')}</ol>
  </div>
</section>

<section class="faq" id="faq">
  <div class="wrap faqgrid">
    <h2>${t('자주 묻는 질문', 'Questions', 'よくある質問', '常见问题')}</h2>
    <div>${faq.map(([q, a]) => `<details><summary>${q}</summary><p>${a}</p></details>`).join('\n    ')}</div>
  </div>
</section>
</main>
<footer>
  <div class="wrap">
    <a class="brand" href="#main">${mark}<span>OpenPhoneUse</span></a>
    <nav aria-label="${t('아래 메뉴', 'Footer', 'フッター', '页脚')}"><a href="${readme}">${t('문서', 'Docs', 'ドキュメント', '文档')}</a><a href="${REPO}">GitHub</a><a href="${privacy}">${t('개인정보 처리방침', 'Privacy', 'プライバシー', '隐私')}</a>${Object.entries(LANGS).filter(([k]) => k !== lang).map(([, l]) => `<a href="${base}${l.path}" lang="${l.html}" hreflang="${l.html}">${l.name}</a>`).join('')}</nav>
    <p>${t('MIT 라이선스의 독립 프로젝트입니다. OpenAI, Anthropic, xAI, Google, Samsung과 제휴하거나 보증받지 않았습니다.', 'An independent project under the MIT license. Not affiliated with or endorsed by OpenAI, Anthropic, xAI, Google or Samsung.', 'MIT ライセンスの独立したプロジェクトです。OpenAI、Anthropic、xAI、Google、Samsung とは提携しておらず、保証も受けていません。', 'MIT 许可证下的独立项目，与 OpenAI、Anthropic、xAI、Google、Samsung 无关联，也未获其背书。')}</p>
  </div>
</footer>
<script src="${base}site/site.js" defer></script>
</body>
</html>
`
}
