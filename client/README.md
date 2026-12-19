# WhiteChat 3.0

コマンド補完と日本語入力を1つのクライアントJARにまとめました。以前の `WhiteChat-*.jar`、`we-chat-suggestions-*.jar`、`japanese-chat-input-*.jar` を `mods` から外し、`WhiteChat-1.7.10-3.0.jar` を入れてください。

Windowsではチャット、鉄床、クリエイティブ検索、看板で日本語入力を使えます。Google日本語入力を使う場合は `Win + Space` で選びます。変換中は下線付きのプレビューが表示され、Tab・Enter・Escは変換に使われます。変換が終わるとTabでコマンド補完を使えます。チャットを閉じるとIMEをゲームウィンドウから切り離します。

変換候補の配置では、入力行を避ける範囲をWindowsのIMEへ渡します。

文字を入力・削除したときは手元の候補をすぐ絞り込みます。該当する候補が手元にない場合は、サーバーの応答が届くまで以前の候補を薄く表示します。

Minecraft 1.7.10のForgeクライアント用です。UniMixinsが導入済みのクライアントで、JARを `mods` に入れます。WorldEditの拡張補完はサーバー側のWorldEdit 6.1 RTMに依存します。日本語入力はクライアントだけで動作します。

`//set black` などの入力中に、入力欄の上に候補が表示されます。Tabを押すたびに次の候補を入力欄に反映し、Shift＋Tabで前の候補に戻ります。上下キーはチャット履歴を移動します。Escで一覧を閉じ、Enterで入力欄のコマンドを送信します。

`//se` から `//set`、`//schem lo` から `load`、`//paste -` から `-m` や `-e` を補完できます。`//set`、`//replace`、`//copy -m`、`//cut -m`、`//paste -m` ではブロック名と対応する状態を補完します。例は `birch_slab[type=` です。候補の表示には1.7.10のTab補完通信を使用します。

通常の `/` コマンドにも対応します。入力欄に続きの文字を薄く表示し、候補は入力中の引数の近くに出ます。候補はクリックでも入力でき、一覧の上でホイールを回すと、一度に表示できる10行より先も見られます。WorldEditの長い候補一覧には同梱のサーバープラグインを使います。候補の内容や利用できる引数は接続先のサーバーに依存します。

ソースのビルドにはPython 3、JDK 9以降のjavac、Forge 1.7.10、UniMixins、JNA 5.17.0のJARが必要です。

```powershell
python client/build.py --forge path/to/forge.jar --unimixins path/to/unimixins.jar --jna path/to/jna-5.17.0.jar --output client/build/WhiteChat-1.7.10-3.0.jar
```

`--minecraft` で1.7.10クライアントJARを、`--java8` でJava 8の実行ファイルを指定すると、実クライアントのメソッド照合と回帰チェックを実行します。


3.0では「日本語入力」タブで入力方式を選択でき、「通知」タブで正式リリースの通知を切り替えられます。詳細は [v3.0 リリースノート](../docs/releases/3.0.md) を参照してください。
