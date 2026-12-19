# WhiteChat

**Minecraft 1.7.10にコマンド補完と日本語入力を追加する、Forge用のクライアントModです。**

Command autocompletion and Japanese IME support for Minecraft 1.7.10 Forge.

[最新版をダウンロード / Download](https://github.com/WhiteJapan/White-Chat/releases/latest) · [不具合を報告 / Report an issue](https://github.com/WhiteJapan/White-Chat/issues)

https://github.com/user-attachments/assets/ec62a0f4-9e6d-444d-95e4-15b7a8880d76


[v2.3 の変更点 / Release notes](docs/releases/2.3.md) · [v3.0 プレリリース / Prerelease](https://github.com/WhiteJapan/White-Chat/releases/tag/v3.0) · [v3.0 の変更点 / Release notes](docs/releases/3.0.md)

## 主な機能

- **絵文字** — 「絵文字」タブで予測変換を切り替えられます。

- **コマンド補完** — `/` や `//` から始まるコマンドを入力すると、候補がチャット欄の上に表示されます。
- **日本語入力（Windows）** — チャット、鉄床の名前欄、クリエイティブの検索欄、看板で使えます。変換中の文字は入力欄に下線付きで表示され、候補ウィンドウはカーソル付近に表示されます。

## 対応環境

| 項目 | 対応 |
| --- | --- |
| Minecraft | Java Edition 1.7.10 |
| Modローダー | Forge 10.13.4.1614 |
| Java | Java 8 |
| 前提Mod | [UniMixins 0.3.1](https://modrinth.com/mod/unimixins/version/SeOh2lEZ) |
| 日本語入力 | WindowsのIME。Google日本語入力も選択できます。 |

コマンドの候補や使える引数は接続先によって変わります。WorldEditのブロック状態やフラグなどの拡張補完は、接続先のWorldEditの実装に依存します。



## 使い方

コマンド補完と日本語入力は、最新版のMinecraftと同じような感覚で使えます。

## ライセンス

WhiteChatのソースコードは [MITライセンス](LICENSE) で提供します。同梱のJNAには [JNAのライセンス](https://github.com/java-native-access/jna/blob/5.17.0/LICENSE) が適用されます。

同梱の [Twemoji](https://github.com/jdecked/twemoji) 画像は Twitter, Inc. および貢献者によるもので、[CC BY 4.0](client/resources/META-INF/whitechat-emoji-attribution.txt) が適用されます。

