<h1 align="center">Bambua</h1>

<p align="center"><b>お金のことが、はっきり整理されてわかる。</b><br>
Android 向けの個人家計アプリです。シンプルで使いやすく、機能がそろったオープンソースソフトウェアで、オフラインで動きます。
Bambua は Hanry Franco（H3yK0）によるオープンソースの家計管理アプリのフォークとして始まり、
その後 Bambua ブランドとして改名・再設計・拡張されました。</p>

<p align="center">
  <a href="../../README.md">English</a> ·
  <a href="README.pt-BR.md">Português</a> ·
  <a href="README.es.md">Español</a> ·
  <a href="README.fr.md">Français</a> ·
  <a href="README.de.md">Deutsch</a> ·
  <a href="README.it.md">Italiano</a> ·
  <b>日本語</b> ·
  <a href="README.ko.md">한국어</a> ·
  <a href="README.zh-CN.md">中文</a> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

<p align="center">
  <img src="../../fastlane/metadata/android/ja-JP/images/phoneScreenshots/1.png" width="19%" alt="ホーム">
  <img src="../../fastlane/metadata/android/ja-JP/images/phoneScreenshots/2.png" width="19%" alt="かんたん記録">
  <img src="../../fastlane/metadata/android/ja-JP/images/phoneScreenshots/6.png" width="19%" alt="Saldito">
</p>

> 出典：Hanry Franco（H3yK0）のプロジェクトを基盤とし、AGPL-3.0 でライセンスされています。[NOTICE](../../NOTICE) を参照してください。
> この翻訳は AI の助けを借りて作成しました。日本語で気になる表現があれば [issue を開いてください](https://github.com/DR-Vexhive-SG/bambua/issues)。

## できること

- **入力でも音声でも記録。** 「昼食 12.50 デビット」や「テレビ 500 クレジットカード 10回払い」のように入力または話すだけ。Bambua が金額・カテゴリ・口座・日付・分割回数を理解します。確認して保存するだけです。
- **月末予測。** 今のペースで月末にいくら残るか、1日あたりいくら使えるかがわかります。
- **口座と振替。** 現金・銀行・ウォレットを1か所にまとめ、口座間の振替もできます（v0.1 の「caja」）。
- **CSV エクスポート**（Coach システムとの連携用の固定フォーマット）：`Fecha;Tipo;Descripción;Categoría;Cuenta;Destino;Tarjeta;Cuota;Importe;Nota;Deuda`。
- **銀行明細の取込。** OFX・CSV・表計算（XLSX）・PDF に対応。取り込む前に一覧を確認できます。
- **初回起動時の同意**（コロンビアの個人データ保護法である法律 1581、habeas data）：導入画面で、何が端末に残り、Saldito を有効にした場合に何が送られるかを説明し、明示的な同意を求めます。「コロンビア風の口調」の切り替えもあります（既定は親しみやすい中立な口調）。
- **Saldito、お金のアシスタント（任意）。** 自分の言葉で質問すると変更案を提示します。画面で確認するまでは何も書き込まれず、確認画面では各変更がどの口座・カテゴリ・取引に影響するかがわかります。有効にするまでオフです。無料プランは1日2件の提案、Saldito Pro は1日10件（Google Play のサブスクリプション）です。
- **クレジットカード、借入、計画、予算、目標、投資**（いずれも 元のベース から引き継いだ機能）。
- **10言語とお好みの通貨。** 英語、ポルトガル語、スペイン語、フランス語、ドイツ語、イタリア語、日本語、韓国語、中国語、ヒンディー語。
- **Material You**、ライト／ダークテーマ、滑らかなアニメーション。

## プライバシー

- 財務データは端末内に留まります。**インターネットを使うのは Saldito だけで、しかも有効にした場合だけです。**
- **Saldito が送るもの：** 入力した内容と、家計の集計サマリー（状態、カバーできる月数、週の残高と収入、継続日数）、カテゴリと目標の名前、各口座の種類です。口座名やカード名、取引内容、メモは送りません。Bambua のサーバーはこれを AI モデルの提供事業者を使って処理し、内容は保存しません。残るのは利用回数のカウンターだけで、30日間です。
- 登録不要、広告なし、トラッキングなし、アナリティクスなし。Pro サブスクリプションに使う Google Play Billing ライブラリは、本来 Google へ利用状況を送るログ機能を外してビルドしています。
- 指紋・顔認証・端末の画面ロックでロックできます。
- **自動バックアップ**：端末内のフォルダーまたはお使いのクラウドに、毎日・毎週・毎月。
- 音声入力は端末にインストールされた音声認識を使い、画面で同意した場合だけ有効になります。入力はいつでも使えます。
- Bambua は習慣を整理・分析し、アドバイスします。**融資は行わず、会計士やファイナンシャルアドバイザーの代わりにはなりません。**

## ソースからビルドする

必要なもの：JDK 21 と Android SDK（プラットフォーム 36）。

```bash
./gradlew assembleDebug      # デバッグ APK
./gradlew assembleRelease    # リリース APK（キーストアがなければ未署名）
./gradlew cleanTestDebugUnitTest testDebugUnitTest --no-build-cache   # 自動テスト（本当に実行されます）
```

（`testDebugUnitTest` だけだと "up-to-date" や "from cache" と返ってきて、何も実行されないことがよくあります。）

パッケージ：`com.bambua.app`。ライセンス：[AGPL-3.0](../../LICENSE)。Bambua のソースコードは AGPL-3.0 のもとで公開され続ける必要があります。自分の鍵で署名するには、`keystore/keystore.properties` に `storeFile`、`storePassword`、`keyAlias`、`keyPassword` を記述します（公開しないでください）。

### コードの構成

| フォルダー | 内容 |
|---|---|
| `domain/` | Android に依存しないルール：残高、予測、お金の流れ、フレーズ解析、Coach 向け CSV エクスポート（`CoachCsv.kt`） |
| `importer/` | 明細の読み取り（OFX、CSV、XLSX、PDF） |
| `data/` | データベース（Room）、設定、バックアップ、既定のカテゴリ、Saldito クライアント |
| `ui/` | Jetpack Compose と Material 3 の画面（導入時の同意、Saldito とその確認シート） |
| `notify/` | リマインダー（WorkManager） |

元のプロジェクトのドキュメント（PRD、ビジュアルガイド、明細の取込）は [docs/](../) にあり、ポルトガル語で書かれています。

Saldito の AI エンジンはこのリポジトリにはありません。アプリが通信するのは Bambua のサーバーだけで、モデル提供事業者の鍵はサーバーが保持しています。プロンプトとサーバーは運営者の独自コンポーネントです。

## ライセンス

Copyright © 2026 Hanry Franco（元のコード）。変更部分 © 2026 Bambua の運営者。

このプログラムはフリーソフトウェアです。Free Software Foundation が公表した [GNU Affero General Public License](../../LICENSE) のバージョン 3、または（任意で）それ以降のバージョンの条件のもとで、再配布や改変を行えます。有用であることを期待して配布されますが、**いかなる保証もありません**。

### サードパーティコンポーネント

このリポジトリのソースコードは AGPL-3.0 です。Google Play で公開される APK には、**Google Play Billing Library**（© Google LLC、独自ライセンスである Android Software Development Kit License に基づく）もリンクされています。これは任意の Saldito Pro サブスクリプションのためだけに使われます。Bambua のコードの一部ではなく、このリポジトリには含まれません。ビルド時に Gradle がダウンロードします。API の利用状況を Google に送るログ機能はビルドから除外しています。詳しくは [NOTICE](../../NOTICE) を参照してください。
