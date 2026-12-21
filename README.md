# Simple Player

端末内の音楽ファイルを再生するAndroidアプリの最小プロジェクトです。

## 特徴
- 端末内音楽ライブラリの読み込み
- Media3 ExoPlayerによる再生
- MediaSessionServiceによるバックグラウンド再生
- 通知・ロック画面のメディア操作連携
- シャッフル・1曲リピート
- YouTube Music連携なし、オンライン音楽再生なし

## APK作成
GitHubへプロジェクトをアップロードし、Actionsの「Build Simple Player APK」を実行します。
成功後、Artifactsから `SimplePlayer-debug-apk` をダウンロードします。

## 注意
これはバックグラウンド再生の土台を含む初期版です。端末やAndroidバージョンによる実機テストが必要です。
