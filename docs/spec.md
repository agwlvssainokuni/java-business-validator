# 業務チェックのフレームワーク 仕様書

この文書は、業務チェックのフレームワーク（以下「フレームワーク」）の仕様である。この文書だけを読んで、同じ公開 API と同じ観察可能な振る舞い（返す違反・メッセージ・例外とそのメッセージ）を持つものを、ゼロから作れることを目指す。

- パッケージは `cherry.bizval`。テストの補助は `cherry.bizval.assertj`（[14 章](#14-テストの補助cherrybizvalassertj)）。
- 当初の実装から変えた点と加えた機能は、[12 章](#12-当初の実装との違い) にまとめた。

---

## 1. 目的と範囲

### 1.1 目的

業務上の検査（項目の値の条件、項目間の関係、条件付きの必須、対象の間の重複）を、宣言的に書いて評価するための小さなフレームワークを提供する。

- 検査の定義（`ValidationSpec<T>`）を Builder で組み立てる。定義は不変で、共有してよい。
- 1 回の実行ごとにセッション（`ValidationSession<T>`）を作り、対象を 1 件ずつ検査して、違反の一覧（`List<Violation>`）を得る。
- **違反は例外にせず、値として返す。** 呼び出し側は、違反のある対象を飛ばして処理を続けられる（バッチで NG の行を飛ばして最後まで処理する、など）。
- ルールに ID を付ける。テストや集計は、メッセージではなく ID で照合する。
- ルールの判定が例外を投げた場合だけは、データの誤りではなくプログラムの誤りとして例外にする。

### 1.2 範囲

| 含む | 含まない |
|---|---|
| 検査の定義の組み立てと評価 | 単項目の形の検査（型の変換、桁数、書式など。Bean Validation などに任せる） |
| 1 項目のルール、項目間のルール、条件付きのルール、必須、対象の間の重複 | 対象の位置（CSV の行番号など）の管理。呼び出し側が結びつける |
| 子の対象（明細の各行、住所などの部分）の検査と、定義の再利用 | メッセージの多言語化（メッセージは日本語で固定。違反の値を材料に、呼び出し側で作り直せる） |
| エラーと警告の区別 | 永続化・DB・ファイル・フレームワーク（Spring など）との連携 |
| ルールの説明の一覧と、その Markdown の表（ドキュメントを作るため） | 並行な検査（セッションはスレッドセーフでない） |
| 違反を照合するテストの補助（別の成果物） | |

### 1.3 用語

| 用語 | 意味 |
|---|---|
| 対象 | 検査するオブジェクト。型 `T` |
| 項目 | 対象の 1 つの値。名前・表示名・取り出し方を持つ（`Field<T, V>`） |
| ルール | 1 つの検査。ID・説明・種類・関わる項目・重さを持つ |
| 定義 | ルールの並び（`ValidationSpec<T>`） |
| セッション | 1 回の実行の検査。重複の検査のための状態を持つ（`ValidationSession<T>`） |
| 違反 | ルールに合わなかったことの記録（`Violation`） |
| 重さ | エラー（対象を処理しない）か警告（処理するが知らせる）（`Severity`） |
| 失敗した項目 | 1 件の対象の評価の中で、エラーの違反に関わった項目 |
| 子の対象 | 対象の項目の値として持つ、別の型の対象。明細の各行（`each`）や、住所などの部分（項目を指定した `include`） |
| 子の定義 | 子の対象を検査する定義（`ValidationSpec<C>`） |

### 1.4 使える場面

フレームワークは JDK と JSpecify だけに依存し、実行の形（CLI・Web）、DI コンテナ、入出力の形式を前提にしない。バッチでも Web アプリでも使える。

| | バッチ（ファイルの取り込みなど） | Web アプリ（画面の入力・API の要求） |
|---|---|---|
| 定義（`ValidationSpec`） | 実行ごとに組み立てる（業務日付・先読みしたマスタを取り込む） | 不変でスレッドセーフなので、アプリ全体で共有してよい。要求ごとに変わる値（業務日付・ログインした利用者など）を取り込むなら、要求ごとに組み立てる |
| セッション（`ValidationSession`） | 1 回の実行に 1 つ。対象（行）を順に検査する | **要求ごとに 1 つ作る。** スレッドセーフでないので、要求をまたいで共有しない |
| 重複の検査（`unique`） | 1 ファイルの中の重複 | 1 回の要求の中の重複。明細の行の重複は、`each` の子の定義の `unique` で検査する（親 1 件の中で数える）。**要求をまたいだ重複は検出できない**ので、DB の一意制約や、登録済みのキーを見る `check` で検査する |
| 違反の使い方 | NG の対象を飛ばし、理由を NG ファイルに出す | 違反の `fields`（項目名）で入力の項目に結びつけて、画面に出す。子の対象の違反は `lines[0].itemCode` のような道筋になる。エラーがあれば登録しない。警告は確認を求めるなどに使える |
| 判定の例外（`ValidationRuleException`） | 異常終了 | サーバーの誤り（HTTP 500 など）。入力の誤り（400 など）とは区別する |

- 違反の `fields` は `Field` の名前（子の対象では道筋）で、画面の入力の項目名とは限らない。画面に結びつけるなら、`Field` の名前を入力の項目名（フォームや JSON のプロパティ名）とそろえるか、呼び出し側で対応づける。
- メッセージは日本語で固定する（[1.2](#12-範囲)）。多言語の画面で使うなら、ルールの ID・違反の値（`value`）・ルールの説明（`rules()`）からメッセージを作る仕組みを呼び出し側に置く。

---

## 2. プロジェクトとビルド

| 項目 | 内容 |
|---|---|
| 言語 | Java 25（switch のパターンマッチ、無名の変数 `_`、`List#getLast` を使う） |
| ビルド | Gradle（Kotlin DSL）。本体 `business-validator` と、サブプロジェクト `business-validator-assertj`（ディレクトリ `assertj/`） |
| 本体の依存 | JDK と JSpecify（`org.jspecify:jspecify`。`api` で公開する）だけ |
| テストの補助の依存 | 本体と AssertJ（どちらも `api`） |
| null の扱い | すべてのパッケージに `@NullMarked`。null を取りうる箇所だけ `@Nullable` |
| 静的検査 | Error Prone と NullAway（`OnlyNullMarked=true`、`JSpecifyMode=true`）。`-Xlint:all -Werror` |
| テスト | JUnit Jupiter、AssertJ、ArchUnit |
| カバレッジ | JaCoCo。本体で行 95%・分岐 90% を下限とする（`check` に含める） |
| ミューテーションテスト | PIT を直接実行する（`./gradlew pitest`）。本体が対象。時間がかかるので `check` には含めない |

ArchUnit で次を検査する。

- `cherry.bizval` のクラスは、`java..`・`org.jspecify..`・`cherry.bizval..` のクラスだけに依存する。
- すべてのクラスのパッケージに `@NullMarked` がある。

---

## 3. 公開 API の一覧

| 型 | 種類 | 公開 | 役割 |
|---|---|---|---|
| `Severity` | enum | public | 違反の重さ |
| `RuleKind` | enum | public | ルールの種類 |
| `Field<T, V>` | record | public | 項目 |
| `Violation` | record | public | 違反 |
| `RuleDescriptor` | record | public | ルールの説明 |
| `RuleTable` | final class | public（コンストラクタは非公開） | ルールの説明の Markdown の表 |
| `ValidationSpec<T>` | final class | public（コンストラクタは非公開） | 定義 |
| `ValidationSpecBuilder<T>` | final class | public（コンストラクタは非公開） | 定義の組み立て |
| `ValidationSession<T>` | final class | public（コンストラクタは非公開） | 1 回の実行の検査 |
| `ValidationRuleException` | final class（`RuntimeException`） | public（コンストラクタは非公開） | ルールの判定が例外を投げた |

ルールの内部の表現（ルール、条件付きのまとまり、組み込んだまとまり、子の対象の検査）は公開しない。実装の形は自由とする（[11.2](#112-内部の表現の例)に例を示す）。

テストの補助（`cherry.bizval.assertj`）の API は [14 章](#14-テストの補助cherrybizvalassertj) に示す。

---

## 4. `Severity` と `RuleKind`

### 4.1 `Severity`

```java
public enum Severity { ERROR, WARNING }
```

| 値 | 意味 |
|---|---|
| `ERROR` | エラー。対象は処理しない（NG） |
| `WARNING` | 警告。対象は処理するが、知らせる |

ルールの重さの既定は `ERROR`。

### 4.2 `RuleKind`

```java
public enum RuleKind { CHECK, RULE, REQUIRED, UNIQUE }
```

| 値 | 作るメソッド | 意味 |
|---|---|---|
| `CHECK` | `check` | 1 項目の値の検査 |
| `RULE` | `rule` | 対象全体の検査（項目間の関係など） |
| `REQUIRED` | `required` | 値があること |
| `UNIQUE` | `unique`（2 種類とも） | 検査した対象の間で、キーが重ならないこと |

---

## 5. `Field<T, V>`

```java
public record Field<T, V>(String name, String label, Function<? super T, ? extends @Nullable V> getter) {
    public static <T, V> Field<T, V> of(String name, String label, Function<? super T, ? extends @Nullable V> getter);
    public @Nullable V get(T target);
}
```

| 構成要素 | 意味 |
|---|---|
| `name` | 項目名。違反の `fields` に入る。失敗した項目の判定にも使う |
| `label` | 表示名。メッセージとルールの説明に出す |
| `getter` | 対象から値を取り出す関数。値がなければ `null` を返す |

- `of` はコンストラクタと同じ。
- `get(target)` は `getter.apply(target)` を返す。
- コンストラクタの検査（この順）：

  | 条件 | 例外 |
  |---|---|
  | `name` が null | `NullPointerException("name")` |
  | `label` が null | `NullPointerException("label")` |
  | `getter` が null | `NullPointerException("getter")` |
  | `name` が空白だけ（`isBlank`） | `IllegalArgumentException("項目名が空です")` |
  | `label` が空白だけ | `IllegalArgumentException("表示名が空です: " + name)` |

- 同じ対象の型の項目の間で、`name` は重ならないこと（検査はしない。重なると、失敗した項目の判定で同じ項目として扱われる）。
- 定数で宣言して使うことを想定する。

  ```java
  static final Field<Order, LocalDate> ORDER_DATE = Field.of("orderDate", "受注日", Order::orderDate);
  ```

---

## 6. `Violation`

```java
public record Violation(String ruleId, List<String> fields, Severity severity, String message, @Nullable Object value) {
    public Violation(String ruleId, List<String> fields, Severity severity, String message);
    public boolean isError();
    public static boolean hasErrors(List<Violation> violations);
}
```

| 構成要素 | 意味 |
|---|---|
| `ruleId` | ルールの ID |
| `fields` | 違反に関わる項目名（ルールの項目の順）。項目に結びつかないルールでは空。子の対象の違反では道筋（[8.6](#86-子の対象の検査)） |
| `severity` | 重さ |
| `message` | メッセージ（[9 章](#9-メッセージ)） |
| `value` | 違反の値。`check` は項目の値、重複のルールはキー。`rule`・`required` では `null`。`message(...)` でメッセージを固定しても入る。呼び出し側でメッセージを作り直す（多言語化など）ための材料 |

- コンストラクタ：`ruleId`・`severity`・`message` が null なら `NullPointerException`（メッセージはそれぞれ `"ruleId"`・`"severity"`・`"message"`）。`fields` は `List.copyOf` で写す（null や null の要素は `NullPointerException`）。`value` は null でよい。
- 4 引数のコンストラクタは、`value` を `null` にして 5 引数のコンストラクタを呼ぶ（Bean Validation の結果を変換するときなど、値を持たない違反を作るため）。
- `isError()`：`severity == ERROR`。
- `hasErrors(violations)`：エラーが 1 件以上あれば true。
- 対象の位置（行番号など）は持たない。呼び出し側が結びつける。
- `equals`・`hashCode` は record の既定（テストで違反を値として比べられる。`value` も比べる）。

---

## 7. 定義の組み立て（`ValidationSpecBuilder<T>`）

`ValidationSpec.<T>builder()` で Builder を得る。メソッドはすべて、この Builder 自身を返す（`build()` を除く）。

### 7.1 ルールを加えるメソッド

| メソッド | 種類 | 関わる項目 | 判定 |
|---|---|---|---|
| `<V> check(Field<T, V> field, String id, String description, Predicate<? super V> test)` | `CHECK` | `field` | 値が null なら評価しない。`test.test(値)` が false なら違反 |
| `rule(String id, String description, Predicate<? super T> test)` | `RULE` | 直後の `on(...)` で示す（既定は無し） | 関わる項目のどれかの値が null なら評価しない。`test.test(対象)` が false なら違反 |
| `<A, B> rule(Field<T, A> first, Field<T, B> second, String id, String description, BiPredicate<? super A, ? super B> test)` | `RULE`（型付き） | `first`・`second`（この順） | どちらかの値が null なら評価しない。`test.test(1 つ目の値, 2 つ目の値)` が false なら違反 |
| `required(Field<T, ?> field, String id, String description)` | `REQUIRED` | `field` | 値が null なら違反 |
| `unique(Field<T, ?> field, String id, String description)` | `UNIQUE`（項目） | `field` | キーは項目の値（[8.4](#84-重複のルール)） |
| `unique(String id, String description, Function<? super T, ?> key)` | `UNIQUE`（キーの関数） | 直後の `on(...)` で示す（既定は無し） | キーは `key.apply(対象)`（[8.4](#84-重複のルール)） |
| `@SafeVarargs public final unique(String id, String description, Field<T, ?> first, Field<T, ?>... rest)` | `UNIQUE`（項目の組） | `first`・`rest`（この順） | キーは項目の値の組（[8.4](#84-重複のルール)） |

- `description`（ルールの説明）は、メッセージに「条件（説明）」の形で出る。「〜であること」の形で書くことを想定する。
- 引数の検査：

  | 条件 | 例外 |
  |---|---|
  | `id` が null | `NullPointerException("ルールの ID")` |
  | `id` が空白だけ | `IllegalArgumentException("ルールの ID が空です")` |
  | `description` が null | `NullPointerException("ルールの説明")` |
  | `description` が空白だけ | `IllegalArgumentException("ルールの説明が空です")` |
  | `check`・`rule` の `test` が null | `NullPointerException("test")` |
  | `unique` の `key` が null | `NullPointerException("key")` |
  | 項目の組の `unique` の `first` が null | `NullPointerException("first")` |
  | 項目の組の `unique` の `rest` の要素が null | `NullPointerException("rest")` |
  | `field`・型付きの `rule` の `first`・`second` が null | `NullPointerException` |
  | ID が、すでに加えたルール（`when`・`include`・`each` の内外を問わず、同じ定義の中）と重なる | `IllegalArgumentException("ルールの ID が重なっています: " + id)` |

  `id` と `description` の検査は、`check` などの種類ごとの検査（`test`・`key`・`first`・`rest`）のあとに行う。

- 型付きの `rule` は、対象全体を受け取る `rule(...).on(first, second)` と同じ評価をするが、条件に null でない型付きの値を渡す（条件の中で `@Nullable` の値を参照しないので、静的検査の警告が出ない）。

### 7.2 まとまりを加えるメソッド

| メソッド | 効果 |
|---|---|
| `when(String description, Predicate<? super T> condition, Consumer<ValidationSpecBuilder<T>> body)` | 条件付きのまとまり。`condition` が成り立つときだけ、中のルールを評価する |
| `include(ValidationSpec<T> spec)` | 同じ型の定義のルールを、この位置に組み込む |
| `<C> include(Field<T, ? extends C> field, ValidationSpec<C> spec)` | 項目の値（部分の対象）を、子の定義で検査する（[8.6](#86-子の対象の検査)） |
| `<C> each(Field<T, ? extends List<? extends @Nullable C>> field, ValidationSpec<C> spec)` | 明細（子の対象の一覧）の各行を、子の定義で検査する（[8.6](#86-子の対象の検査)） |
| `<C> include(Field<T, ? extends C> field, ValidationSpec<C> spec, String idPrefix)` | `include(field, spec)` と同じ。子のルールの ID に接頭辞を付ける |
| `<C> each(Field<T, ? extends List<? extends @Nullable C>> field, ValidationSpec<C> spec, String idPrefix)` | `each(field, spec)` と同じ。子のルールの ID に接頭辞を付ける |

- `when` は、新しい子の Builder を作って `body` に渡し、子に加えたルールのまとまりを、この Builder の末尾に加える。入れ子にできる。子の Builder は、ID の集合をこの Builder と共有する。
- `include(spec)` は、`spec` のルールを、この位置で宣言したものとして評価する（失敗した項目・重複の状態を共有する）。`rules()` にも、この位置に並ぶ。
- `include(field, spec)` と `each` は、子の対象を子の定義で検査し、子の違反を親の違反にする。子のルールの ID は、接頭辞を指定しなければそのまま使い、指定すれば `idPrefix + "." + 子のルールの ID` にする（違反の `ruleId`・`rules()` の `id`・ID の重なりの検査のすべて）。
- 組み込む定義の ID（接頭辞を付けたあとの ID）は、すべて（`when`・`include`・`each` の中も含めて）この定義の ID と重なってはならない。同じ子の定義を 2 か所で組み込むには、それぞれに違う接頭辞を指定する。
- 引数の検査：

  | 条件 | 例外 |
  |---|---|
  | `when` の `description`・`condition` が null | `NullPointerException("description")`・`NullPointerException("condition")` |
  | `idPrefix` が null | `NullPointerException("ID の接頭辞")`（`field`・`spec` の検査より先） |
  | `idPrefix` が空白だけ | `IllegalArgumentException("ID の接頭辞が空です")`（`field`・`spec` の検査より先） |
  | `include`・`each` の `field` が null | `NullPointerException("field")` |
  | `include`・`each` の `spec` が null | `NullPointerException("spec")`（`field` の検査のあと） |
  | `include(field, spec)` の `spec` のルールの説明（`spec.rules()`）に、種類が `UNIQUE` のものがある | `IllegalArgumentException("項目で組み込む定義に重複のルールがあります: " + id)`（`rules()` の順で最初のもの。`id` は子の定義の中の ID で、接頭辞は付けない。ID の重なりの検査より先） |
  | 組み込む定義のルールの ID が、すでに加えたルールと重なる | `IllegalArgumentException("ルールの ID が重なっています: " + id)`（組み込む定義の宣言の順で最初のもの） |

- `include`・`each` で例外を投げたときは、何も加えない（ID の集合も変えない）。
- 部分の対象は親 1 件につき 1 つなので、重複のルールは意味を持たない。そのため `include(field, spec)` では、重複のルールを含む定義を拒む。

### 7.3 直前の要素への修飾

| メソッド | 効果 |
|---|---|
| `@SafeVarargs public final on(Field<T, ?>... fields)` | 直前のルールの関わる項目、または直前の `when` の条件に関わる項目を、`fields`（この順）に置き換える。0 個でもよい |
| `warning()` | 直前のルールの重さを `WARNING` にする |
| `message(String message)` | 直前のルールのメッセージを、`message` に固定する |

- 「直前の要素」は、この Builder に最後に加えた要素。
- `on`：直前の要素が `when` のまとまりなら、その条件に関わる項目を置き換える（[8.3](#83-評価の手順)）。ルールなら、そのルールの関わる項目を置き換える。どちらでもない（要素がない、または `include`・`each` のまとまり）なら `IllegalStateException("直前がルールではありません")`。
- `on` を使えるルールは、対象全体を受け取る `rule` と、キーの関数で作った `unique` だけ（型付きの `rule` と項目の組の `unique` は、項目が決まっているので使えない）。ほかのルールでは `IllegalStateException("ルール " + id + " には on(...) で項目を示せません")`。
- `warning`・`message`：直前の要素がルールでなければ（要素がない、または `when`・`include`・`each` のまとまり）`IllegalStateException("直前がルールではありません")`。
- `message` の検査：null なら `NullPointerException("メッセージ")`、空白だけなら `IllegalArgumentException("メッセージが空です")`。
- `fields` の要素が null なら `NullPointerException`。
- 修飾は何度でも重ねられる（`on` は置き換え、`warning` は何度呼んでも同じ、`message` は最後の指定が効く）。

### 7.4 `build()`

- `ValidationSpec<T>` を返す。定義は、その時点の要素の並びを写したもので、あとから Builder を変えても影響しない。
- ルールが 0 件でもよい（違反は常に空）。

---

## 8. 評価

### 8.1 `ValidationSpec<T>`

```java
public static <T> ValidationSpecBuilder<T> builder();
public ValidationSession<T> newSession();
public List<RuleDescriptor> rules();
```

- 不変で、スレッドセーフ。複数のセッションを作ってよい。セッションどうしは独立している（重複の検査の状態を共有しない）。

### 8.2 `ValidationSession<T>`

```java
public List<Violation> validate(T target);
```

- `target` が null なら `NullPointerException("target")`。
- 違反の一覧を、評価した順に返す。違反がなければ空。返す一覧は変更できない。
- スレッドセーフではない。1 回の実行の中で、対象を 1 件ずつ順に検査する。

### 8.3 評価の手順

1 件の対象について、次の手順で評価する。

1. **宣言した順に歩く。** 定義の要素を先頭から順に見る。
   - ルール（重複のルールを除く）なら、その場で評価する（下の 3.）。
   - 重複のルールなら、評価を後回しにする（後回しの一覧に、出会った順に加える）。
   - `when` のまとまりなら、次の順に確かめ、成り立てば中の要素を同じ手順で歩く。成り立たなければ中の要素は（重複のルールも含めて）すべて飛ばす。
     1. 条件に関わる項目（`on`）のどれかが失敗した項目なら、成り立たない（条件を評価しない）。
     2. 条件に関わる項目のどれかの値が null なら、成り立たない（条件を評価しない）。
     3. 条件を評価する。
   - `include(spec)` のまとまりなら、中の要素を同じ手順で歩く。
   - `include(field, spec)`・`each` なら、その場で子の対象を検査する（[8.6](#86-子の対象の検査)）。
2. **重複のルールを評価する**（[8.4](#84-重複のルール)）。後回しにした順に評価する。
3. **ルールの評価**
   1. ルールの関わる項目のどれかが、この対象の評価の中ですでに「失敗した項目」なら、評価しない。
   2. 種類ごとに判定する（[7.1](#71-ルールを加えるメソッド) の表）。
      - `check`：項目の値が null なら評価しない（違反なし）。
      - `rule`（型付きを含む）：関わる項目のどれかの値が null なら評価しない。関わる項目がなければ常に評価する。
      - `required`：値が null なら違反。
   3. 違反なら、違反を一覧に加える。違反の重さがエラーなら、ルールの関わる項目をすべて「失敗した項目」に加える。警告では加えない。
4. **キーを覚える。** この対象の違反（子の対象の違反を含む）にエラーが 1 件もなければ（警告だけ、または違反なし）、評価した重複のルールのキー（null でないもの）を、ルールごとにセッションに覚える。

**この手順の意図**

- ある項目にエラーが出たら、その項目に関わる後のルールは評価しない。「顧客が存在しない」のあとに「顧客の属性が〜」が続けて出るような、連鎖したエラーを出さない。また、前のルールで値の範囲を確かめてから、範囲の外で例外を投げる問い合わせ（業務カレンダーの有効範囲など）を後のルールで行う、という書き方ができる。
- 値が null の項目のルールは評価しない。必須かどうかは、単項目の検査か `required` の役目とする。
- `when` の条件そのものは、関わる項目を `on` で示さなければ、失敗した項目に関わらず評価する。条件の中で null の値や失敗した項目を扱うのは書く側の責任とし、`on` で示せば、連鎖を防ぐ考え方を条件にも広げられる。

### 8.4 重複のルール

検査した対象の間で、キーが重ならないことを検査する。

- キーは、`unique(Field, ...)` なら項目の値、`unique(id, description, key)` なら `key.apply(対象)`、`unique(id, description, first, rest...)` なら項目の値を項目の順に並べた変更できない `List`（どれかの値が null ならキーは null）。キーは `equals`・`hashCode` で比べる。
- 評価（[8.3](#83-評価の手順) の 2.）：
  1. ルールの関わる項目のどれかが失敗した項目なら、評価しない。
  2. キーを取り出す。null なら評価しない（覚えもしない）。関わる項目の値が null かどうかは確かめない（`rule` と違う）。
  3. そのルールについてセッションが覚えているキーの中に、同じキーがあれば違反（値はキー）。
- **覚えるのは、エラーなしで検査を終えた対象のキーだけ**（[8.3](#83-評価の手順) の 4.）。先に来た対象が別の理由でエラーなら、後に来た同じキーの対象は重複にしない。後に来た対象がエラーなしで終われば、そのキーを覚える。
- 重複の違反を出した対象は、それ自体がエラー（重さが既定の `ERROR` の場合）なので、キーを覚え直さない（すでに覚えている）。重複のルールを `warning()` にした場合は、警告だけならキーを覚える（すでに覚えているので変わらない）。
- 重複のルールは、ほかのルールのあとに評価する。宣言の位置は、`when` の条件の評価と、`rules()` の並びにだけ効く。

### 8.5 例外

ルールの判定や条件の評価で `RuntimeException` が出たら、`ValidationRuleException` に包んで投げる（原因 `getCause()` に元の例外）。`Error` は包まない。

| 起きた場所 | メッセージ |
|---|---|
| `check`・`required` の値の取り出しと判定、`rule` の判定（型付きの `rule` の値の取り出しを含む）、重複のルールのキーの取り出し（項目の組の値の取り出しを含む） | `"ルール " + id + " の判定が例外を投げました"` |
| `rule`（型付きを含む）の、関わる項目の値の取り出し（null の確認） | `"ルール " + id + " の項目の取り出しが例外を投げました"` |
| `when` の、条件に関わる項目の値の取り出し（null の確認） | `"条件「" + description + "」の項目の取り出しが例外を投げました"` |
| `when` の条件 | `"条件「" + description + "」の判定が例外を投げました"` |
| `include(field, spec)`・`each` の、子の対象（一覧）の取り出し | `"項目 " + name + " の取り出しが例外を投げました"`（`name` は親の項目名） |

- 子の定義のルールや条件が例外を投げたときは、子の評価が投げた `ValidationRuleException` をそのまま投げる（メッセージは子のルールの ID や条件の説明）。
- 例外を投げたら、その対象の評価をやめる。セッションの状態（覚えたキー）は変えない。
- `ValidationRuleException` は `RuntimeException` を継承する final クラス。コンストラクタは公開しない（メッセージと原因を取る）。`serialVersionUID` は `1L`。

### 8.6 子の対象の検査

`include(field, spec)`（部分）と `each(field, spec)`（明細）は、親の対象の項目の値を子の対象として、子の定義で検査する。

1. 親の項目（`field`）が、この対象の評価の中ですでに失敗した項目なら、評価しない。
2. 子の対象を取り出す。部分なら項目の値、明細なら項目の値（一覧）。値が null なら評価しない。一覧が空なら違反はない。
3. 子の定義の新しいセッションを作る（親の対象 1 件ごと、`include`・`each` の要素ごと）。明細の子の重複のルールは、親 1 件の中で数える。
4. 子の対象を順に（明細なら一覧の順に）、そのセッションで検査する（[8.3](#83-評価の手順) の手順。子の中の失敗した項目は、子の対象 1 件ごと）。一覧の null の要素は飛ばす（添字は数える）。
5. 子の違反を、次のように親の違反にして、違反の一覧に加える。
   - **道筋**：部分なら `親の項目名`、明細なら `親の項目名[添字]`（添字は 0 始まり）。
   - `fields`：子の違反の `fields` の各要素を `道筋.子の項目名` にする。子の違反の `fields` が空なら `[道筋]`。
   - `message`：部分なら `親の表示名 + ": " + 子のメッセージ`、明細なら `親の表示名 + " " + (添字 + 1) + " 行目: " + 子のメッセージ`。
   - `ruleId`：子の違反の ID。接頭辞を指定していれば `idPrefix + "." + 子の違反の ID`。
   - `severity`・`value` は子の違反のまま。
6. 加えた違反にエラーが 1 件でもあれば、親の項目を失敗した項目に加える（子の道筋の項目名は加えない）。

- 子の違反のエラーは親の対象のエラーなので、親の重複のルールのキーを覚えるかどうかにも効く（[8.3](#83-評価の手順) の 4.）。
- 例：

  | 定義 | 対象 | 違反 |
  |---|---|---|
  | `each(LINES, lineSpec)`（`LINES` は `lines`・「明細」、子に `check(QTY, "qty.positive", "正の数であること", ...)`） | 2 行目の数量 `0` | `fields = [lines[1].quantity]`、`message = 明細 2 行目: 数量が条件（正の数であること）に合いません: 0`、`value = 0` |
  | `include(ADDRESS, addressSpec)`（`ADDRESS` は `address`・「住所」、子に `required(CITY, "city.required", "必須")`） | 市区町村 null | `fields = [address.city]`、`message = 住所: 市区町村がありません（必須）` |

---

## 9. メッセージ

`message(...)` で固定していなければ、次の形で作る。

- **表示名**：ルールの関わる項目の表示名を、ルールの項目の順に `・`（中黒）でつないだもの。
- **値**：違反の値を `String.valueOf` で文字列にしたもの。`check` は項目の値、重複のルールはキー。

| 種類 | 関わる項目あり | 関わる項目なし |
|---|---|---|
| `check` | `{表示名}が条件（{説明}）に合いません: {値}` | —（必ず項目がある） |
| `rule`（型付きを含む） | `{表示名}が条件（{説明}）に合いません` | `条件（{説明}）に合いません` |
| `required` | `{表示名}がありません（{説明}）` | —（必ず項目がある） |
| 重複 | `{表示名}が条件（{説明}）に合いません: {値}` | `条件（{説明}）に合いません: {値}` |

項目の組の重複の値は、値の組（`List`）を `String.valueOf` で文字列にしたもの（例：`[A, 1]`）。

子の対象の違反では、子のメッセージ（固定のメッセージを含む）の先頭に位置を付ける（[8.6](#86-子の対象の検査)）。

例：

| 定義 | 対象 | メッセージ |
|---|---|---|
| `check(CODE, "code.length", "3 文字であること", ...)` | コード `AB` | `コードが条件（3 文字であること）に合いません: AB` |
| `rule("period.order", "開始日が終了日以前であること", ...).on(FROM, TO)` | | `開始日・終了日が条件（開始日が終了日以前であること）に合いません` |
| `required(NOTE, "note.required", "区分が B なら備考が必須")` | 備考 null | `備考がありません（区分が B なら備考が必須）` |
| `unique(CODE, "code.unique", "重複しないこと")` | 2 件目のコード `A` | `コードが条件（重複しないこと）に合いません: A` |

---

## 10. ルールの説明

### 10.1 `rules()` と `RuleDescriptor`

```java
public record RuleDescriptor(String id, RuleKind kind, List<String> fields, List<String> conditions, String description, Severity severity) {}
```

| 構成要素 | 意味 |
|---|---|
| `id` | ルールの ID |
| `kind` | ルールの種類 |
| `fields` | 関わる項目の**表示名**（違反の `fields` は項目名なので、違うことに注意） |
| `conditions` | ルールを囲む `when` の説明。外側から順。なければ空 |
| `description` | ルールの説明 |
| `severity` | 重さ |

- `rules()` は、すべてのルールの説明を、宣言した順（`when`・`include` の中は、その位置で展開）に返す。重複のルールも宣言した位置に並ぶ（評価の順とは違う）。
- `include(field, spec)`・`each` の子のルールは、その位置に、子の定義の `rules()` の順に並べる。
  - `fields`：子の説明の `fields` の各要素を `親の表示名 + "の" + 子の表示名` にする。空なら `[親の表示名]`。
  - `conditions`：この位置の条件のあとに、子の説明の `conditions` を続ける。
  - `id`：子の説明の ID。接頭辞を指定していれば `idPrefix + "." + 子の説明の ID`。
  - `kind`・`description`・`severity` は子の説明のまま。
- コンストラクタは `fields`・`conditions` を `List.copyOf` で写す。
- 返す一覧は変更できない。
- 業務チェックの一覧（設計書・`help` の出力など）を作るために使う。

### 10.2 `RuleTable`

```java
public static String markdown(List<RuleDescriptor> rules);
```

ルールの説明を Markdown の表にする。

- 1 行目は `| ID | 種類 | 項目 | 条件 | 説明 | 重さ |`、2 行目は `|---|---|---|---|---|---|`。3 行目から、`rules` の順に 1 行ずつ `| {ID} | {種類} | {項目} | {条件} | {説明} | {重さ} |`。各行の末尾に改行（`\n`）を付ける。ルールがなければ 2 行だけ。
- 種類：`CHECK` は `値`、`RULE` は `関係`、`REQUIRED` は `必須`、`UNIQUE` は `重複`。
- 項目：`fields` を `・` でつなぐ。条件：`conditions` を ` > ` でつなぐ。
- 重さ：`ERROR` は `エラー`、`WARNING` は `警告`。
- ID・項目・条件・説明のセルでは、`|` を `\|` にし、改行（`\R`）を空白にする。

例：

```
| ID | 種類 | 項目 | 条件 | 説明 | 重さ |
|---|---|---|---|---|---|
| code.length | 値 | コード |  | 3 文字であること | エラー |
| name.required | 必須 | 名前 | 外 > 内 | 必須 | エラー |
```

---

## 11. 設計の判断

### 11.1 判断と理由

| 判断 | 理由 |
|---|---|
| 違反を例外にせず返す | NG の対象を飛ばして処理を続けられるようにする。1 件の対象のすべての違反を集めて報告できる |
| 判定の例外だけは例外にする | データの誤りとプログラムの誤りを区別する。プログラムの誤りで処理を続けると、誤った結果を量産する |
| 項目を型付きの定数（`Field`）で参照する | 名前と型の取り違えをコンパイル時に防ぎ、表示名を 1 か所で持つ。Java のメソッド参照からは名前を取れないため、名前を明示する |
| 修飾を直前の要素にかける | ルールを 1 行で宣言し、必要なときだけ修飾を足せる書き味にする（引数の仕様の Builder などと同じ） |
| 定義とセッションを分ける | 重複の検査には状態が要る。不変の定義と 1 回の実行の状態を分ければ、定義を安全に共有できる |
| 実行ごとに定義を組み立ててよい | 業務日付や先読みしたマスタなど、実行ごとに変わる値をルールに取り込める。組み立ては軽い |
| 失敗した項目の後のルールを評価しない | 連鎖したエラーを防ぐ。前のルールで範囲を確かめてから、範囲の外で例外を投げる問い合わせを後のルールで行える |
| `when` の条件にも関わる項目を示せる | 失敗した項目や null の値で分岐しないようにし、連鎖を防ぐ考え方を条件にも広げる。示さなければ従来どおり常に評価する |
| 重複は「エラーなしで終えた対象」だけを数える | 1 周の評価で済む。先の対象が別の理由で NG のとき、後の対象まで NG にしない（登録できる分を最大にする） |
| 重複のルールを最後に評価する | 同じ対象のほかのエラーが確定してから、キーを数えるかどうかを決めるため |
| メッセージを日本語で固定し、違反に値を持たせる | 習作の範囲では多言語化は不要。メッセージを変えたいときは `message(...)` で固定する。多言語化などで作り直したいときのために、材料（値）を違反に入れる |
| 子の対象の違反の項目名を `lines[0].itemCode` の形にする | JSON や Bean Validation のプロパティの道筋と同じ形にし、画面の入力の項目に結びつけやすくする。メッセージの行番号は人が読むので 1 始まりにする |
| 子の重複は親 1 件の中で数える | 「同じ受注の中で商品が重複しない」を自然に書ける。親をまたぐ重複は、親の側の `unique`（キーの関数）で書く |
| 子のルールの ID を既定ではそのまま使い、接頭辞を指定できる | テストや集計で、子の定義を単独で使うときと同じ ID で照合できる。同じ子の定義を 2 か所で組み込むとき（請求先住所と配送先住所など）だけ、接頭辞で ID を分ける |
| 項目間のルールと項目の組の重複を、項目を並べて書ける | 対象全体を受け取る書き方では、条件やキーの関数の中で `@Nullable` の値を参照することになり、静的検査の警告や、`List.of` に null を渡す誤りを招く。項目を並べれば、null の扱いと関わる項目をフレームワークが決める |
| 子にエラーがあれば親の項目を失敗した項目にする | 「明細の行数」のような、親の項目に関わる後のルールで、連鎖したエラーを出さない |
| テストの補助を別の成果物にする | 本体の依存を JDK と JSpecify だけに保つ |

### 11.2 内部の表現の例

公開しない内部の表現は自由だが、現行の実装は次の形をとる。

- `sealed interface Node<T> permits Rule, Node.When, Node.Group, Nested`
  - `record When<T>(String description, Predicate<? super T> condition, List<Field<T, ?>> fields, List<Node<T>> children)`：条件付きのまとまり。`fields` は `on` で示した条件に関わる項目。
  - `record Group<T>(List<Node<T>> children)`：`include(spec)` で組み込んだまとまり。
  - `final class Rule<T>`：ID・説明・種類（`RuleKind`）・関わる項目・重さ・固定のメッセージ・判定の関数・項目を置き換えられるか。修飾は写しを作って置き換える（`withFields`・`withSeverity`・`withMessage`）。
  - `final class Nested<T, C>`：親の項目・明細か・子の対象の一覧を取り出す関数・子の定義。部分は値を 1 要素の一覧にして、明細と同じ仕組みで評価する。
- Builder は要素の可変の一覧と、ID の集合（`when` の子の Builder と共有）を持つ。
- セッションは、重複のルールの ID ごとに、覚えたキーの集合（`Map<String, Set<Object>>`）を持つ。1 件の評価の中では、違反の一覧・失敗した項目名の集合・後回しにした重複のルール・重複のルールごとのキーを持つ。

---

## 12. 当初の実装との違い

この仕様は、当初の実装の振る舞いを基にしているが、次の点は意図して変えた・加えた。

### 12.1 変えた点

| 点 | 当初の実装 | この仕様 |
|---|---|---|
| 関わる項目のない重複のルール（キーの関数で作り、`on` を付けない）のメッセージ | `が条件（{説明}）に合いません: {値}`（先頭に「が」が残る） | `条件（{説明}）に合いません: {値}` |
| ID・説明・メッセージが空白のときの例外のメッセージ | `ルールの IDが空です` など（空白がない） | `ルールの ID が空です`・`ルールの説明が空です`・`メッセージが空です` |
| `validate(null)` | 項目の取り出しで落ち、`ValidationRuleException`（または `NullPointerException`）になる | `NullPointerException("target")` |
| `Violation` の構成要素 | `ruleId`・`fields`・`severity`・`message` | `value` を加えた（4 引数のコンストラクタは残す） |
| `RuleDescriptor` の構成要素 | `id`・`fields`・`conditions`・`description`・`severity` | `kind` を加えた（`id` の次） |
| `when` の直後の `on(...)` | `IllegalStateException("直前がルールではありません")` | 条件に関わる項目を示す |

### 12.2 加えた機能

| 機能 | 節 |
|---|---|
| 違反の値（`Violation#value`） | [6](#6-violation) |
| ルールの種類（`RuleKind`・`RuleDescriptor#kind`） | [4.2](#42-rulekind)・[10.1](#101-rules-と-ruledescriptor) |
| `when` の条件に関わる項目（`when(...).on(...)`） | [7.3](#73-直前の要素への修飾)・[8.3](#83-評価の手順) |
| 定義の組み込み（`include(spec)`） | [7.2](#72-まとまりを加えるメソッド) |
| 子の対象の検査（`include(field, spec)`・`each`） | [7.2](#72-まとまりを加えるメソッド)・[8.6](#86-子の対象の検査) |
| ルールの説明の Markdown の表（`RuleTable`） | [10.2](#102-ruletable) |
| テストの補助（`cherry.bizval.assertj`） | [14](#14-テストの補助cherrybizvalassertj) |
| 型付きの値で書く項目間のルール（`rule(first, second, ...)`） | [7.1](#71-ルールを加えるメソッド) |
| 項目の組の重複（`unique(id, description, first, rest...)`） | [7.1](#71-ルールを加えるメソッド)・[8.4](#84-重複のルール) |
| 子のルールの ID の接頭辞（`include(field, spec, idPrefix)`・`each(field, spec, idPrefix)`） | [7.2](#72-まとまりを加えるメソッド)・[8.6](#86-子の対象の検査) |

### 12.3 もとの仕様書からの訂正

もとの仕様書の 8.5 の表は、「関わる項目の値の取り出し（null の確認）」が起きる場所に「キーの関数で作った重複のルール」を含めていたが、8.4 の評価の手順にも、当初の実装にも、その確認はない。8.4 と実装に合わせて、表から外した（キーの関数で作った重複のルールは、関わる項目の値が null でも評価し、キーが null のときだけ評価しない）。

---

## 13. テストの観点

最低限、次を確かめる。

### 13.1 ルールの種類

| 観点 | 期待 |
|---|---|
| `check` が合う | 違反なし |
| `check` が合わない | 違反 1 件。`ruleId`・`fields`（項目名）・`ERROR`・既定のメッセージ・値 |
| `check` の値が null | 評価しない（違反なし） |
| `rule` に `on` で 2 項目 | 違反の `fields` が 2 項目（順どおり）。メッセージの表示名が `・` でつながる |
| `rule` の関わる項目のどれかが null | 評価しない |
| `rule` に関わる項目がない | メッセージが `条件（{説明}）に合いません` |
| 型付きの `rule` | 合わなければ違反（`fields` は 2 項目）。どちらかが null なら評価しない。`on` は `IllegalStateException` |
| `required` の値が null | `{表示名}がありません（{説明}）` |

### 13.2 失敗した項目

| 観点 | 期待 |
|---|---|
| 項目のエラーの後の、同じ項目の `check`・`rule` | 評価しない |
| 項目のエラーの後の、ほかの項目のルール | 評価する |
| 項目の警告の後の、同じ項目のルール | 評価する |
| `rule` のエラー | 関わる項目すべてが失敗した項目になる |

### 13.3 条件付き

| 観点 | 期待 |
|---|---|
| 条件が成り立たない | 中のルール（重複のルールを含む）を評価しない |
| 条件が成り立つ | 中のルールを、その位置で評価する |
| 入れ子の `when` | 外側から順に条件を評価する |
| `on` で示した項目が失敗した項目 | 条件を評価せず、中を評価しない |
| `on` で示した項目の値が null | 条件を評価せず、中を評価しない |
| `on` で示した項目の警告 | 条件を評価する |
| `on` を重ねる | 置き換える |

### 13.4 重複

| 観点 | 期待 |
|---|---|
| 同じキーの 2 件目 | 2 件目だけ違反（値はキー） |
| 先の対象がほかの理由でエラー | 後の同じキーの対象は違反にならず、そのキーを覚える（3 件目は違反） |
| 先の対象が警告だけ | キーを覚える（後の同じキーは違反） |
| 重複のルールを先に宣言し、同じ項目のほかのルールでエラー | 重複のルールは評価しない（ほかのルールのあとに評価するため） |
| キーが null | 評価せず、覚えない |
| 複数の項目の組のキー（`unique(id, description, key).on(...)`） | 組が同じときだけ違反 |
| 項目の組の重複（`unique(id, description, first, rest...)`） | 組が同じときだけ違反（値は組の `List`）。どれかが null なら評価せず覚えない |
| 別のセッション | 覚えたキーを共有しない |

### 13.5 組み立て

| 観点 | 期待 |
|---|---|
| `message(...)` | メッセージが固定の文になる（値は入る） |
| `check` の後の `on` | `IllegalStateException` |
| `when` の後の `warning()`・`message(...)` | `IllegalStateException("直前がルールではありません")` |
| `include`・`each` の後の修飾（`on` を含む） | `IllegalStateException("直前がルールではありません")` |
| 最初の修飾（ルールがない） | `IllegalStateException("直前がルールではありません")` |
| `when`・`include`・`each` の内外で ID が重なる | `IllegalArgumentException`（メッセージに ID）。何も加えない |
| `build()` の後に Builder を変える | 作った定義は変わらない |

### 13.6 例外

| 観点 | 期待 |
|---|---|
| 判定が例外を投げる | `ValidationRuleException`。メッセージに ID、原因に元の例外 |
| 条件が例外を投げる | `ValidationRuleException`。メッセージに条件の説明 |
| 条件に関わる項目の取り出しが例外を投げる | `ValidationRuleException`。`条件「…」の項目の取り出しが例外を投げました` |
| 子の対象の取り出しが例外を投げる | `ValidationRuleException`。`項目 … の取り出しが例外を投げました` |
| 子のルールが例外を投げる | 子のルールの ID の `ValidationRuleException` |
| `Error` | 包まない |
| 例外の後のセッション | 覚えたキーは変わっていない |

### 13.7 ルールの説明

| 観点 | 期待 |
|---|---|
| `rules()` | 宣言した順。`kind` は種類。`fields` は表示名。`when` の中のルールは `conditions` に条件の説明。`warning()` のルールは `WARNING` |
| `include` の中のルール | その位置に展開。条件は外側の条件 |
| 子のルール | `fields` が `親の表示名の子の表示名`（項目がなければ親の表示名）。`conditions` が外側の条件と子の条件 |
| `RuleTable.markdown` | 見出し・区切り・行。種類と重さの日本語。`|` と改行の置き換え。ルールがなければ見出しだけ |

### 13.8 子の対象

| 観点 | 期待 |
|---|---|
| 明細の違反 | `fields` が `lines[添字].子の項目名`、メッセージが `明細 n 行目: …`、値は子の値 |
| 部分の違反 | `fields` が `address.子の項目名`、メッセージが `住所: …` |
| 項目のない子のルール | `fields` が道筋だけ |
| 明細の子の重複 | 親 1 件の中で数える（別の親では数えない） |
| 子のエラー | 親の項目が失敗した項目になる（後のルールを評価しない）。警告ではならない |
| 親の項目がすでに失敗した項目 | 子を評価しない |
| 値が null・空の一覧・null の行 | 評価しない・違反なし・その行を飛ばす |
| 重複のルールを含む定義を `include(field, spec)` | `IllegalArgumentException` |
| ID の接頭辞 | 違反の ID・ルールの説明の ID が `接頭辞.子の ID`。同じ子の定義を違う接頭辞で 2 か所に組み込める。接頭辞を付けた ID で重なりを検査する |

### 13.9 アーキテクチャ

| 観点 | 期待 |
|---|---|
| 依存 | `java..`・`org.jspecify..`・`cherry.bizval..` だけ（ArchUnit） |
| null の扱い | すべてのパッケージに `@NullMarked`（ArchUnit） |

---

## 14. テストの補助（`cherry.bizval.assertj`）

サブプロジェクト `business-validator-assertj` の公開 API。違反をルールの ID で照合する AssertJ の補助。

```java
public final class ViolationAssertions {
    public static ViolationsAssert assertThatViolations(List<Violation> actual);
    public static ViolationAssert assertThatViolation(Violation actual);
}
```

### 14.1 `ViolationsAssert`（違反の一覧）

`AbstractAssert<ViolationsAssert, List<Violation>>` を継承する。照合のメソッドは、この照合を返す（`errors()`・`warnings()`・`violation(...)` を除く）。

| メソッド | 成り立つ条件 | 失敗のメッセージ（先頭） |
|---|---|---|
| `hasNoViolations()` | 違反がない | `違反がないことを期待しましたが、違反がありました: ` |
| `hasNoErrors()` | エラーがない（警告はあってよい） | `エラーがないことを期待しましたが、エラーがありました: ` |
| `hasErrors()` | エラーが 1 件以上ある | `エラーがあることを期待しましたが、エラーがありませんでした: ` |
| `containsExactlyRuleIds(String...)` | 違反のルールの ID が、この順でちょうどこれだけ | `違反のルールの ID が {期待} であることを期待しましたが、{実際} でした: ` |
| `containsRuleIds(String...)` | これらの ID の違反がある（順とほかの違反は問わない） | `違反のルールの ID に {ない ID} が含まれることを期待しましたが、ありませんでした: ` |
| `doesNotContainRuleIds(String...)` | これらの ID の違反がない | `違反のルールの ID に {ある ID} が含まれないことを期待しましたが、ありました: ` |
| `errors()` | — | エラーの違反だけに絞った `ViolationsAssert` を返す |
| `warnings()` | — | 警告の違反だけに絞った `ViolationsAssert` を返す |
| `violation(String ruleId)` | その ID の違反がちょうど 1 件 | `ルール {ID} の違反がちょうど 1 件あることを期待しましたが、{件数} 件でした: `。成り立てば、その違反の `ViolationAssert` を返す |

失敗のメッセージの末尾には、違反の一覧を `[{ruleId}{fields}({severity}): {message}, ...]` の形で付ける。

### 14.2 `ViolationAssert`（1 件の違反）

`AbstractAssert<ViolationAssert, Violation>` を継承する。

| メソッド | 成り立つ条件 | 失敗のメッセージ |
|---|---|---|
| `hasRuleId(String)` | ルールの ID が等しい | `ルールの ID が {期待} であることを期待しましたが、{実際} でした` |
| `hasFields(String...)` | 項目名が、この順でちょうどこれだけ | `ルール {ID} の項目が {期待} であることを期待しましたが、{実際} でした` |
| `isError()`・`isWarning()`・`hasSeverity(Severity)` | 重さが等しい | `ルール {ID} の重さが {期待} であることを期待しましたが、{実際} でした` |
| `hasValue(@Nullable Object)` | 値が `Objects.equals` で等しい | `ルール {ID} の値が {期待} であることを期待しましたが、{実際} でした` |
| `hasMessage(String)` | メッセージが等しい | `ルール {ID} のメッセージが「{期待}」であることを期待しましたが、「{実際}」でした` |

---

## 付録 A. 使い方の例

```java
record Order(String orderNo, LocalDate orderDate, String customerCode, Kind kind,
        BigDecimal amount, @Nullable String originalNo, @Nullable LocalDate from, @Nullable LocalDate to) {}

static final Field<Order, String> ORDER_NO = Field.of("orderNo", "受注番号", Order::orderNo);
static final Field<Order, LocalDate> ORDER_DATE = Field.of("orderDate", "受注日", Order::orderDate);
static final Field<Order, String> CUSTOMER = Field.of("customerCode", "顧客コード", Order::customerCode);
static final Field<Order, BigDecimal> AMOUNT = Field.of("amount", "金額", Order::amount);
static final Field<Order, String> ORIGINAL_NO = Field.of("originalNo", "元受注番号", Order::originalNo);
static final Field<Order, LocalDate> FROM = Field.of("from", "開始日", Order::from);
static final Field<Order, LocalDate> TO = Field.of("to", "終了日", Order::to);

// 実行ごとに組み立てる（業務日付や、先読みしたマスタを取り込む）
static ValidationSpec<Order> spec(LocalDate businessDate, Set<String> customers, Set<String> registered) {
    return ValidationSpec.<Order>builder()
            // 先に範囲を確かめ、範囲の外ならこの項目の後のルールを評価しない
            .check(ORDER_DATE, "order-date.not-future", "業務日付以前であること", d -> !d.isAfter(businessDate))
            .check(ORDER_DATE, "order-date.within-year", "業務日付から 1 年以内であること",
                    d -> !d.isBefore(businessDate.minusYears(1)))
            .check(ORDER_DATE, "order-date.current-month", "業務日付と同じ月であること",
                    d -> YearMonth.from(d).equals(YearMonth.from(businessDate)))
            .warning()
            .check(AMOUNT, "amount.positive", "正の数であること", a -> a.signum() > 0)
            .check(CUSTOMER, "customer.exists", "登録済みの顧客であること", customers::contains)
            .rule("period.order", "開始日が終了日以前であること", o -> !o.from().isAfter(o.to())).on(FROM, TO)
            .when("区分が返品", o -> o.kind() == Kind.RETURN, b -> b
                    .required(ORIGINAL_NO, "original-no.required", "返品なら元受注番号が必須"))
            .check(ORDER_NO, "order-no.not-registered", "登録済みでないこと", n -> !registered.contains(n))
            .unique(ORDER_NO, "order-no.unique", "ファイル内で重複しないこと")
            .build();
}

ValidationSession<Order> session = spec(businessDate, customers, registered).newSession();
for (Order order : orders) {
    List<Violation> violations = session.validate(order);
    if (Violation.hasErrors(violations)) {
        // NG：飛ばして、理由を記録する（行番号などは呼び出し側で結びつける）
        continue;
    }
    // OK（警告があれば知らせる）：処理する
}
```

明細と部分の例：

```java
static final Field<Line, String> ITEM = Field.of("itemCode", "商品コード", Line::itemCode);
static final Field<Order, List<Line>> LINES = Field.of("lines", "明細", Order::lines);
static final Field<Order, Address> ADDRESS = Field.of("address", "住所", Order::address);

static final ValidationSpec<Line> LINE = ValidationSpec.<Line>builder()
        .required(ITEM, "item.required", "必須")
        .unique(ITEM, "item.unique", "受注の中で重複しないこと")
        .build();

ValidationSpec<Order> spec = ValidationSpec.<Order>builder()
        .each(LINES, LINE)                         // 違反の項目名は lines[0].itemCode など
        .include(ADDRESS, ADDRESS_SPEC)            // 違反の項目名は address.zip など
        .when("顧客が法人", o -> o.corporate(), b -> b
                .required(CORPORATE_NO, "corporate-no.required", "法人なら法人番号が必須"))
        .on(CUSTOMER)                              // 顧客にエラーがあれば分岐しない
        .build();
```

## 付録 B. 呼び出し側での組み合わせ（参考）

フレームワークの範囲の外だが、たとえば次のように組み合わせて使う。

- CSV の 1 行 → DTO（項目はすべて文字列）→ Bean Validation で単項目の検査 → Model（型付き）→ このフレームワークで業務チェック → DB、の順に処理する。
- Bean Validation の結果（`ConstraintViolation`）も同じ `Violation` に変換し（値を持たない 4 引数のコンストラクタ）、NG の理由の出力を 1 か所で扱う（ルールの ID は「項目名.制約の注釈の名前」）。
- 行番号は、`Violation` に入れず、呼び出し側が行と違反の一覧を組にして扱う。
