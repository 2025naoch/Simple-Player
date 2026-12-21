# Simple Player

端末内の音楽ファイルを再生するAndroidアプリです。YouTube Music連携・オンライン音源取得機能はありません。

## GitHub ActionsでAPKを作る（PCへのAndroid SDK手動インストール不要）

1. ZIPを展開します。
2. GitHubで新しいリポジトリを作成します。
3. 展開したフォルダー内の全ファイルと `.github` フォルダーを、リポジトリの `main` ブランチへアップロードします。
4. GitHubリポジトリの **Actions** タブを開きます。
5. **Build Simple Player APK** を選び、**Run workflow** を押します。
6. ビルド成功後、実行結果ページ下部の **Artifacts** から `SimplePlayer-debug-apk` をダウンロードします。
7. ZIPを展開すると `app-debug.apk` が入っています。

GitHub Actionsがクラウド上でJava・Android SDK・Gradleを準備します。PCへのAndroid SDK手動インストールは不要です。GitHubアカウントとインターネット接続は必要です。

## 現在の実装
- 端末内の音楽ファイル一覧
- 再生・一時停止・前後の曲への移動
- Media3によるバックグラウンド再生とメディア通知
- Android 13以降の音楽アクセス権限
