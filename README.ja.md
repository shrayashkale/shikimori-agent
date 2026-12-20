<p align="center"><a href="README.md">English</a> · <a href="README.ko.md">한국어</a> · <b>日本語</b> · <a href="README.zh-CN.md">简体中文</a></p>

<p align="center">
  <picture>
    <source media="(prefers-reduced-motion: reduce) and (prefers-color-scheme: dark)" srcset="docs/media/readme/hero-still-ja-dark.webp">
    <source media="(prefers-reduced-motion: reduce)" srcset="docs/media/readme/hero-still-ja-light.webp">
    <source media="(prefers-color-scheme: dark)" srcset="docs/media/readme/hero-ja-dark.webp">
    <img src="docs/media/readme/hero-ja-light.webp" alt="OpenPhoneUse：話すだけで、スマホが動く。寝る準備を頼むと、ダークモードとサイレントモードをオンにし、画面を暗くして、6 時 40 分のアラームまで自動で設定します。" width="100%">
  </picture>
</p>

<h1 align="center">OpenPhoneUse：Android 向けオープンソースのスマホ AI エージェント</h1>

<p align="center">
  <b>OpenPhoneUse は、AI が Android スマホを代わりに操作してくれる、無料のオープンソースアプリです。</b><br>
  やりたいことを普段の言葉で伝えるだけ。画面を読み、タップや入力をして、アプリを行き来しながら最後までやり遂げます。<br>
  こうしたアプリは phone use（フォンユース）や mobile use（モバイルユース）エージェントとも呼ばれます。PC、root、ADB は不要です。
</p>

<p align="center">
  <a href="https://github.com/joungminsung/OpenPhoneUse/releases/download/v1.0.0-beta.1/OpenPhoneUse-v1.0.0-beta.1.apk"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/media/readme/download-ja-dark.webp"><img src="docs/media/readme/download-ja-light.webp" alt="Android 版 OpenPhoneUse をダウンロード" height="56"></picture></a>
</p>

<!-- RELEASE 1.0.0: 1.0.0 を公開したら、この行とインストールのバージョンの段落を削除してください。 -->
<p align="center"><sub>ボタンからはプレリリース版の <b>1.0.0 Beta 1</b>（OpenPhoneUse-v1.0.0-beta.1.apk）をダウンロードできます。以前の安定版が必要なら <a href="https://github.com/joungminsung/OpenPhoneUse/releases/download/v0.0.10/OpenPhoneUse.apk">0.0.10 をダウンロード</a>。</sub></p>

<p align="center"><sub>Android 11 以上 · 無料、MIT ライセンス · <a href="#インストール">インストール方法</a> · <a href="https://joungminsung.github.io/OpenPhoneUse/">ウェブサイト</a></sub></p>

## 一度頼めば、最後まで

人と同じように画面を見て操作します。専用の連携がなくても、いつものアプリでそのまま使えます。

<p align="center">
  <picture><source media="(prefers-color-scheme: dark)" srcset="docs/media/readme/prices-ja-dark.webp"><img src="docs/media/readme/prices-ja-light.webp" alt="AirPods Pro 3 の価格を比べてと頼むと、3 つの店を調べてリンク付きの価格表を返します。" width="264"></picture>
  <picture><source media="(prefers-color-scheme: dark)" srcset="docs/media/readme/bigger-ja-dark.webp"><img src="docs/media/readme/bigger-ja-light.webp" alt="父のスマホだから全部大きくしてと頼むと、文字と画面の表示を最大にします。" width="264"></picture>
  <picture><source media="(prefers-color-scheme: dark)" srcset="docs/media/readme/sunset-ja-dark.webp"><img src="docs/media/readme/sunset-ja-light.webp" alt="日没の 30 分前にアラームをかけてと頼むと、日の入りを調べてアラームを設定します。" width="264"></picture>
</p>

- **価格を比べる。** Amazon、Best Buy、Walmart の価格を調べ、リンク付きの表と一番安い店を答えます。
- **家族のスマホを設定する。** 必要な設定を探し、文字と表示を最大にして、太字もオンにします。
- **調べて、そのまま実行する。** 今日の日の入りを確かめてから、アラームをかけます。

電車やバスで一番早い行き方を聞いたり、YouTube の通知を全部オフにしてもらったりもできます。声でも文字でも頼めます。覚えてと伝えたことは覚えておきます。

<sub>例は<a href="docs/BENCHMARK.md">テストに使っているタスク</a>を短くしたものです。</sub>

## 実際のアプリの画面

母に花を贈ってと頼むと、花屋を開き、支払いの前に止まって確認し、いつ届くかを知らせます。

<p align="center">
  <picture><source media="(prefers-reduced-motion: reduce)" srcset="docs/media/readme/app-running-en-light.webp"><img src="docs/media/readme/app-demo-en.webp" alt="OpenPhoneUse の画面録画：依頼を入力すると、エージェントが花屋を開き、支払いの前に確認し、注文して結果を知らせる。" width="264"></picture>
  <picture><source media="(prefers-color-scheme: dark)" srcset="docs/media/readme/app-chat-en-dark.webp"><img src="docs/media/readme/app-chat-en-light.webp" alt="チャットで完了したタスク：春の花束を注文し、明日の午前 11 時に届く。" width="264"></picture>
</p>

<sub>ここと次のセクションのスマホ画面は、エミュレーターで撮影した 1.0.0 Beta 1 の実際の画面です（アプリの表示は英語と韓国語のため、ここでは英語表示）。花屋は架空で、答えているのはデモ用のモデルなので、実際のモデルの速さや性能を示すものではありません。このページのほかの絵はイラストです。</sub>

## 決めるのは、いつもあなた

<p align="center">
  <picture><source media="(prefers-color-scheme: dark)" srcset="docs/media/readme/app-confirm-en-dark.webp"><img src="docs/media/readme/app-confirm-en-light.webp" alt="支払い前の確認画面：拒否（Deny）と支払いを許可（Allow payment）のボタン" width="264"></picture>
  <picture><source media="(prefers-color-scheme: dark)" srcset="docs/media/readme/app-running-en-dark.webp"><img src="docs/media/readme/app-running-en-light.webp" alt="Chrome で作業中のエージェントと、画面に出ている停止（Stop）ボタン" width="264"></picture>
</p>

- **支払いの前に確認します。** 支払いやセキュリティ設定の変更だと認識すると必ず確認し、この確認はオフにできません。ただし、名前を読み取れないボタンなど、認識できないこともあります。買い物や銀行のアプリでは動きを見守ってください。
- **削除や送信の前にも確認します。** 例外は、元に戻せるもの 1 件の削除を頼んだ場合と、宛先と文面をそのまま指定した場合です。送信の確認は設定でオフにできますが、ウェブページなど外部の文章を読んだあとは、オフでも確認します。
- **いつでも止められます。** 作業中は停止ボタンが画面に出たままです。
- **パスワードはあなたが入力します。** スマホをあなたに渡して待ちます。

**ユーザー補助の権限でできること**

OpenPhoneUse が画面の内容を読み、代わりにタップできるようになります。強い権限ですが、これがないとスマホを操作できません。Android の設定でいつでもオフにできます。

**スマホの外に送られるもの**

- **あなたが選んだ AI プロバイダーへ：** メッセージ、作業中の画面の文字とスクリーンショット、そして写真、ファイル名、連絡先、予定、SMS、通知、位置情報、保存したメモリーなど、タスクに必要なもの。
- **OpenStreetMap へ：** 場所の検索語と、表示している地図の範囲。
- **スマホの音声認識サービスへ：** 音声入力で話した内容。機種によってはオンラインのサービスです。
- **あなたが接続したサービスへ：** そのサービスに送る内容。
- **私たちへ：** 何も届きません。サーバーがありません。

AI は間違えることがあり、どんなチェックもすべては防げません。大事なアカウントで使うときは、動きを見守ってください。[プライバシーポリシー（英語）](docs/PRIVACY.md) · [安全チェックの仕組み](docs/ARCHITECTURE.md#safety) · [セキュリティの問題を報告](SECURITY.md)

## AI は自分で選べる

<p align="center">
  <picture><source media="(prefers-color-scheme: dark)" srcset="docs/media/readme/models-ja-dark.webp"><img src="docs/media/readme/models-ja-light.webp" alt="使う AI を選ぶ：ChatGPT、Claude、Gemini、Grok、OpenRouter、Ollama" width="100%"></picture>
</p>

お使いの ChatGPT プランでログインするか、OpenAI、Claude、Gemini、Grok、[その他のサービス](docs/MODELS.md)の API キーを使います。タスクに必要な内容は、スマホからそのプロバイダーへ直接送られます。OpenPhoneUse のアカウントも、サーバーも、利用状況の分析もなく、コードは MIT ライセンスで公開しています。

## 一度頼めば、次からは自動で

<p align="center">
  <picture><source media="(prefers-color-scheme: dark)" srcset="docs/media/readme/routines-ja-dark.webp"><img src="docs/media/readme/routines-ja-light.webp" alt="ルーティン：会社に着いたら消音にして。時刻、場所、通知、デバイス、予定をきっかけに始められます。" width="100%"></picture>
</p>

*「会社に着いたら消音にして」* と頼むと、ルーティンになります。時刻、場所、通知、デバイスの接続、予定の前をきっかけに始められます。

## Skydive：画面を見せながら、声で頼む

<p align="center">
  <picture><source media="(prefers-color-scheme: dark)" srcset="docs/media/readme/skydive-ja-dark.webp"><img src="docs/media/readme/skydive-ja-light.webp" alt="地図の上に浮かぶ Skydive が、そこを拡大してという声を聞き、その場所を丸で囲む" width="100%"></picture>
</p>

お使いの ChatGPT プランに OpenAI Skydive が含まれていれば、ほかのアプリの上に浮かべて、声や文字で頼めます。画面をリアルタイムで見ながら操作します。

> [!WARNING]
> **OpenPhoneUse の Skydive は非公式の機能です。** OpenAI が公開していない接続を使います。いつ使えなくなってもおかしくなく、**ログインしたアカウントを OpenAI が制限する可能性もあります。** セッション中は、ほかのアプリの画面がライブ映像として OpenAI に送られ、話している間はマイクの音声も送られます。

使うかどうかは自由です。ログインして指示を出すまで、何も接続しません。支払いや削除かどうかは画面の文字だけで判断するので、目を離さないでください。[Skydive を使う前にお読みください](docs/SKYDIVE.md)

## インストール

<!-- RELEASE 1.0.0 -->
このページは **1.0.0** を紹介しています。最初のテスト版 **1.0.0 Beta 1** をプレリリースとして公開しました：[OpenPhoneUse-v1.0.0-beta.1.apk をダウンロード](https://github.com/joungminsung/OpenPhoneUse/releases/download/v1.0.0-beta.1/OpenPhoneUse-v1.0.0-beta.1.apk)（[チェックサム](https://github.com/joungminsung/OpenPhoneUse/releases/download/v1.0.0-beta.1/OpenPhoneUse-v1.0.0-beta.1.apk.sha256)、[リリースノート](https://github.com/joungminsung/OpenPhoneUse/releases/tag/v1.0.0-beta.1)）。Skydive と新しいデザインが入っています。テスト版なので、粗いところがあるかもしれません。

上のボタンと QR コードからもこのベータを入手できます。以前の安定版 **0.0.10** は画面が異なり、Skydive はありません：[0.0.10 をダウンロード](https://github.com/joungminsung/OpenPhoneUse/releases/download/v0.0.10/OpenPhoneUse.apk)。

<table>
<tr>
<td align="center" width="150"><a href="https://github.com/joungminsung/OpenPhoneUse/releases/download/v1.0.0-beta.1/OpenPhoneUse-v1.0.0-beta.1.apk"><img src="docs/media/download-qr-beta.png" alt="OpenPhoneUse の APK をダウンロードする QR コード" width="130"></a></td>
<td><b>スマホでは：</b><a href="https://github.com/joungminsung/OpenPhoneUse/releases/download/v1.0.0-beta.1/OpenPhoneUse-v1.0.0-beta.1.apk">APK をダウンロード</a>します。<br><b>パソコンでは：</b>スマホのカメラでコードを読み取ります。<br><sub>1.0.0 Beta 1（プレリリース）。<a href="https://github.com/joungminsung/OpenPhoneUse/releases">すべてのバージョンとチェックサム</a></sub></td>
</tr>
</table>

1. **ダウンロードしたファイルを開き、** Android に聞かれたらインストールを許可します。
2. **画面の操作を許可します。** **設定 → ユーザー補助 → OpenPhoneUse** をオンにします。
3. **AI をつなぎます。** アプリの設定で **Continue with ChatGPT** を選ぶか、API キーを貼り付けます。
4. **頼んでみます。** まずは *「サイレントモードをオンにして」* から。

<details>
<summary><b>スイッチがグレーのとき、警告が出たとき</b></summary>

- **ユーザー補助のスイッチがグレーになっている。** Android 13 以降では、Play ストア以外から入れたアプリでよく起こります。**設定 → アプリ → OpenPhoneUse → ⋮ → 制限付き設定を許可** を選んでから、もう一度オンにしてください。
- **アプリのスキャンを勧める表示や、有害なアプリをブロックしたという警告が出る。** Google Play プロテクトが表示することがあります。Google は理由を示しませんが、OpenPhoneUse が強い権限を求めるのは事実です。ダウンロードした APK と同じリリースにある `.sha256` ファイル（ベータ版なら `OpenPhoneUse-v1.0.0-beta.1.apk.sha256`）とファイルを照合する、ソースを読む、[自分でビルドする](CONTRIBUTING.md#set-up-your-machine)といった方法で確かめ、ご自身で判断してください。続ける場合はそのままインストールする項目を選び、Play プロテクトはオンのままにしてください。
- **アプリがインストールされなかったと表示される。** 以前のテストビルドがあれば、先に削除してください。

</details>

## よくある質問

### OpenPhoneUse とは何ですか？
OpenPhoneUse は、AI エージェントが Android スマホを代わりに操作する、無料のオープンソースアプリです。やりたいことを伝えると、画面を読み、タップや入力をし、アプリを切り替えながら終わらせます。

### PC、root、ADB、Shizuku は必要ですか？
いいえ。OpenPhoneUse はスマホだけで動きます。Android のユーザー補助の権限を 1 つオンにして、AI をつなぐだけです。[マクロ、ADB、root を使う方法との違い](docs/ARCHITECTURE.md#compared-with-other-ways-to-automate-android)

### OpenPhoneUse の料金はいくらですか？
アプリは無料です。AI の利用料は、選んだプロバイダーに支払います。ChatGPT でログインするとプランの利用枠を使い、API キーは使った分だけ請求されます。[モデルと料金](docs/MODELS.md)

### どんなアプリで使えますか？
ゲームや地図を含む、ほとんどのアプリで使えます。一部の銀行、チケット、決済アプリのように画面のキャプチャを禁止しているアプリは操作せず、その部分はご自身で行うよう伝えます。

### AI にスマホを操作させても安全ですか？
実際のスマホを動かす AI なので、間違えることがあります。支払いやセキュリティ設定の変更だと認識すれば先に確認し、パスワードは入力せず、停止を押せば止まります。それでも危険な操作を見落とすことがあるため、大事なアカウントでは見守ってください。

### OpenPhoneUse は iPhone や Google Play ストアにもありますか？
どちらにもありません。OpenPhoneUse は Android 11 以上に対応し、GitHub からインストールします。

<details>
<summary><b>ほかの質問</b></summary>

### AI スマホエージェント（スマホを操作する AI）とは何ですか？
AI スマホエージェントは、人と同じようにアプリを使ってスマホの作業を終わらせる AI です。画面を見て、何をタップし何を入力するかを決め、結果を確かめることを、終わるまで繰り返します。モバイルユース（mobile use）エージェント、phone use エージェントとも呼ばれます。

### Android スマホを操作できるオープンソースの AI エージェントはありますか？
はい。OpenPhoneUse は、自分のスマホにあるアプリを直接操作するオープンソース（MIT）の Android アプリで、使う AI モデルも選べます。スマホの画面で作業するので電源が入っている必要があり、通話用の電話番号は持っていません。

### OpenPhoneUse の Skydive とは何ですか？
Skydive は、ChatGPT のプランに OpenAI Skydive が含まれている人向けの、OpenPhoneUse 1.0.0 のオプション機能です。どのアプリの上にも浮かべておけて、話したり入力したりすると、画面をリアルタイムで見ながら作業します。非公式の機能なので、いつ使えなくなってもおかしくありません。[Skydive を使う前にお読みください](docs/SKYDIVE.md)

### どの AI モデルが使えますか？
ChatGPT、Claude、Gemini、Grok と、OpenRouter や Groq などの OpenAI 互換サービスが使えます。Ollama のように、スマホで動かすモデルサーバーも使えます。ツール呼び出しに対応したモデルが必要です。

### 作業中にスマホを使えますか？
OpenPhoneUse は裏に隠れてではなく、目の前の画面で作業します。分割画面なら、残り半分で別のアプリを使えます。進み具合は小さなウィンドウに表示されます。

### OpenPhoneUse はどのくらい速いですか？
タスク、AI モデル、スマホによって変わります。手順ごとにモデルの返事を待つため、いくつものアプリをまたぐ作業は、設定を 1 つ変えるより時間がかかります。実行ごとの日付、ビルド、端末、モデルを明記したテスト結果は[ベンチマーク](docs/BENCHMARK.md)にあります（英語）。

### どの言語に対応していますか？
アプリのメニューは英語と韓国語です。依頼は日本語でもでき、エージェントは依頼された言語で答えるよう指示されています。

</details>

## 開発者の方へ

OpenPhoneUse は Kotlin と Jetpack Compose で作られています。Issue とプルリクエストを歓迎します。以下の文書は英語です。

[アーキテクチャ](docs/ARCHITECTURE.md) · [ビルドと貢献](CONTRIBUTING.md) · [ベンチマーク](docs/BENCHMARK.md) · [モデル](docs/MODELS.md) · [変更履歴](CHANGELOG.md) · [セキュリティ](SECURITY.md) · [引用](CITATION.cff)

## ライセンス

[MIT](LICENSE)。OpenPhoneUse は独立したプロジェクトで、OpenAI、Anthropic、xAI、Google、Samsung とは提携しておらず、その承認も受けていません。ご自身のアカウントで、ご自身の責任でお使いください。
