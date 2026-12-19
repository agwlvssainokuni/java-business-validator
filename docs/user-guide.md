# 業務チェック ユーザーガイド

業務上の検査（項目の値の条件、項目間の関係、条件付きの必須、対象の間の重複）を宣言的に書いて評価する、小さなフレームワークの使い方をまとめたものです。
振る舞いの厳密な定義は [仕様書](spec.md) にあります。

- [1. できること](#1-できること)
- [2. 導入](#2-導入)
- [3. クイックスタート](#3-クイックスタート)
- [4. 用語](#4-用語)
- [5. 項目を宣言する](#5-項目を宣言する)
- [6. ルールを書く](#6-ルールを書く)
- [7. 条件で分ける](#7-条件で分ける)
- [8. 評価のしくみ](#8-評価のしくみ)
- [9. 違反を使う](#9-違反を使う)
- [10. 定義を再利用する・明細を検査する](#10-定義を再利用する明細を検査する)
- [11. バッチと Web での使い方](#11-バッチと-web-での使い方)
- [12. 例外](#12-例外)
- [13. 業務チェックの一覧を作る](#13-業務チェックの一覧を作る)
- [14. 試験での使い方](#14-試験での使い方)
- [15. 困ったときは](#15-困ったときは)
- [16. 対象外のこと](#16-対象外のこと)

---

## 1. できること

| 課題 | このフレームワークでの解決 |
| --- | --- |
| NG の行を飛ばして最後まで処理したい（バッチの取り込み） | 違反を例外にせず、値（`Violation` の一覧）として返す。エラーのある対象だけを飛ばせる |
| 1 つの項目の誤りから、関連するエラーが続けて出る（「顧客が存在しない」のあとに「顧客の属性が〜」） | ある項目にエラーが出たら、その項目に関わる後のルールを評価しない |
| 項目間の関係や、条件付きの必須を書きたい | `rule(...).on(...)` で項目間の関係を、`when(...)` と `required(...)` で条件付きの必須を書く |
| ファイルや明細の中の重複を検出したい | `unique(...)` で、検査した対象の間でキーが重ならないことを検査する |
| エラーにはしないが知らせたい | `warning()` で警告にする。警告だけの対象は処理する |
| 明細の各行や、住所などの部分を、共通の定義で検査したい | `each(...)`・`include(...)` で子の定義を組み込む |
| 試験や集計でメッセージの文言に依存したくない | ルールに ID を付け、ID で照合する |
| 設計書に業務チェックの一覧を載せたい | `rules()` と `RuleTable.markdown(...)` で、定義から一覧を作る |

単項目の形の検査（型の変換、桁数、書式など）は対象外です。Bean Validation などで先に検査してから、このフレームワークで業務チェックを行う使い方を想定しています。

## 2. 導入

- Java 25 以上
- 依存ライブラリ：JSpecify（null 注釈）だけ
- 試験の補助（`business-validator-assertj`）は、加えて AssertJ に依存します

現時点では Maven リポジトリに公開していません。[GitHub のリリース](https://github.com/agwlvssainokuni/java-business-validator/releases)から JAR を取得するか、
リポジトリを取得してビルドしてください。

```
./gradlew build
# build/libs/business-validator-<バージョン>.jar
# assertj/build/libs/business-validator-assertj-<バージョン>.jar（試験の補助）
# （ソースと Javadoc の JAR も同じ場所にできる）
```

JAR だけを取得した場合は、依存ライブラリをアプリケーション側で追加してください。

```kotlin
dependencies {
    implementation(files("libs/business-validator-0.0.0.jar"))
    implementation("org.jspecify:jspecify:1.0.1")

    testImplementation(files("libs/business-validator-assertj-0.0.0.jar"))
    testImplementation("org.assertj:assertj-core:3.27.7")
}
```

パッケージは `cherry.bizval`（試験の補助は `cherry.bizval.assertj`）です。

## 3. クイックスタート

検査の対象と、その項目を宣言します。

```java
record Order(String orderNo, LocalDate orderDate, String customerCode, BigDecimal amount,
        @Nullable LocalDate from, @Nullable LocalDate to) {}

static final Field<Order, String> ORDER_NO = Field.of("orderNo", "受注番号", Order::orderNo);
static final Field<Order, LocalDate> ORDER_DATE = Field.of("orderDate", "受注日", Order::orderDate);
static final Field<Order, String> CUSTOMER = Field.of("customerCode", "顧客コード", Order::customerCode);
static final Field<Order, BigDecimal> AMOUNT = Field.of("amount", "金額", Order::amount);
static final Field<Order, LocalDate> FROM = Field.of("from", "開始日", Order::from);
static final Field<Order, LocalDate> TO = Field.of("to", "終了日", Order::to);
```

ルールを並べて、検査の定義を組み立てます。

```java
ValidationSpec<Order> spec = ValidationSpec.<Order>builder()
        .check(ORDER_DATE, "order-date.not-future", "業務日付以前であること", d -> !d.isAfter(businessDate))
        .check(AMOUNT, "amount.positive", "正の数であること", a -> a.signum() > 0)
        .check(CUSTOMER, "customer.exists", "登録済みの顧客であること", customers::contains)
        .rule(FROM, TO, "period.order", "開始日が終了日以前であること", (from, to) -> !from.isAfter(to))
        .unique(ORDER_NO, "order-no.unique", "ファイル内で重複しないこと")
        .build();
```

1 回の実行ごとにセッションを作り、対象を 1 件ずつ検査します。

```java
ValidationSession<Order> session = spec.newSession();
for (Order order : orders) {
    List<Violation> violations = session.validate(order);
    if (Violation.hasErrors(violations)) {
        // NG：飛ばして、理由を記録する
        violations.forEach(v -> log.warn("{} {} {}", v.ruleId(), v.fields(), v.message()));
        continue;
    }
    // OK（警告があれば知らせる）：処理する
}
```

金額が 0 の受注なら、次の違反が返ります。

```
ruleId   = amount.positive
fields   = [amount]
severity = ERROR
message  = 金額が条件（正の数であること）に合いません: 0
value    = 0
```

## 4. 用語

| 用語 | 意味 |
| --- | --- |
| 対象 | 検査するオブジェクト（上の例では `Order`） |
| 項目 | 対象の 1 つの値。名前・表示名・取り出し方を持つ（`Field`） |
| ルール | 1 つの検査。ID・説明・関わる項目・重さを持つ |
| 定義 | ルールの並び（`ValidationSpec`）。不変で、共有してよい |
| セッション | 1 回の実行の検査（`ValidationSession`）。重複の検査のために、検査した対象のキーを覚える |
| 違反 | ルールに合わなかったことの記録（`Violation`） |
| 重さ | エラー（対象を処理しない）か警告（処理するが知らせる） |
| 失敗した項目 | 1 件の対象の評価の中で、エラーの違反に関わった項目 |

## 5. 項目を宣言する

項目は `Field.of(名前, 表示名, 取り出し方)` で作り、定数にしておきます。

```java
static final Field<Order, LocalDate> ORDER_DATE = Field.of("orderDate", "受注日", Order::orderDate);
```

| 構成要素 | 使われ方 |
| --- | --- |
| 名前 | 違反の `fields` に入る。失敗した項目の判定にも使う。同じ対象の型の項目の間で重ならないようにする |
| 表示名 | メッセージとルールの説明に出る |
| 取り出し方 | 対象から値を取り出す。値がなければ `null` を返してよい |

Web の画面と結びつけるなら、名前を入力の項目名（フォームや JSON のプロパティ名）と揃えておくと便利です。

## 6. ルールを書く

### 6.1 ルールの種類

| メソッド | 用途 | 評価しないとき |
| --- | --- | --- |
| `check(項目, ID, 説明, 値の条件)` | 1 項目の値の検査 | 値が `null` |
| `rule(項目1, 項目2, ID, 説明, (値1, 値2) -> 条件)` | 2 つの項目の関係 | どちらかの値が `null` |
| `rule(ID, 説明, 対象の条件).on(項目...)` | 3 つ以上の項目の関係など、対象全体の検査 | `on` で示した項目のどれかの値が `null` |
| `required(項目, ID, 説明)` | 値があること | — |
| `unique(項目, ID, 説明)` | 検査した対象の間で、項目の値が重ならないこと | 値が `null` |
| `unique(ID, 説明, 項目1, 項目2...)` | 項目の値の組が重ならないこと | どれかの値が `null` |
| `unique(ID, 説明, キーの関数).on(項目...)` | 加工した値など、任意のキーが重ならないこと | キーが `null` |

```java
.check(CUSTOMER, "customer.exists", "登録済みの顧客であること", customers::contains)
.rule(FROM, TO, "period.order", "開始日が終了日以前であること", (from, to) -> !from.isAfter(to))
.rule("amount.sum", "小計と税額の和が合計であること",
        o -> o.subtotal().add(o.tax()).equals(o.total())).on(SUBTOTAL, TAX, TOTAL)
.required(NOTE, "note.required", "区分が B なら備考が必須")
.unique(ORDER_NO, "order-no.unique", "ファイル内で重複しないこと")
.unique("customer-date.unique", "顧客と受注日の組が重複しないこと", CUSTOMER, ORDER_DATE)
```

- **ID** は定義の中で一意にします（`when` や組み込みの中も含めて）。試験や集計はこの ID で照合します。`項目.観点` の形（`amount.positive`）にすると読みやすくなります。
- **説明** はメッセージに「条件（説明）」の形で出ます。「〜であること」の形で書くと、メッセージが自然になります。
- 値が `null` の項目のルールは評価しません。必須かどうかは `required`（または単項目の検査）で確かめます。そのため `check` の条件の中では、値が `null` でないものとして書けます。
- 2 つの項目の関係は、項目を並べる `rule(項目1, 項目2, …)` で書くのがおすすめです。条件には `null` でない値が型付きで渡るので、`@Nullable` の値を参照する静的検査（NullAway など）の警告が出ません。
- 対象全体を受け取る `rule` で `on` を省くと、関わる項目のないルールになります（常に評価し、違反の `fields` は空）。`on` で項目を示すと、その項目が `null` のときに評価しなくなり、違反を項目に結びつけられます。
- 項目の組の重複は、項目を並べる `unique(ID, 説明, 項目1, 項目2…)` で書くのがおすすめです。キー（と違反の値）は値の組の `List` で、どれかが `null` なら評価しません。

### 6.2 修飾

修飾は、直前に加えたルールにかかります。

| メソッド | 効果 |
| --- | --- |
| `.on(項目...)` | 関わる項目を示す（`rule` と、キーの関数で作った `unique` だけ） |
| `.warning()` | 警告にする（既定はエラー） |
| `.message("…")` | メッセージを固定の文にする |

```java
.check(ORDER_DATE, "order-date.current-month", "業務日付と同じ月であること",
        d -> YearMonth.from(d).equals(YearMonth.from(businessDate)))
.warning()
.check(AMOUNT, "amount.limit", "上限以下であること", a -> a.compareTo(limit) <= 0)
.message("金額が上限を超えています。分割して登録してください")
```

### 6.3 実行ごとに変わる値を取り込む

業務日付や、先読みしたマスタなど、実行ごとに変わる値は、定義を組み立てるときにルールへ取り込みます。定義の組み立ては軽いので、実行（または要求）ごとに組み立てて構いません。

```java
static ValidationSpec<Order> spec(LocalDate businessDate, Set<String> customers) {
    return ValidationSpec.<Order>builder()
            .check(ORDER_DATE, "order-date.not-future", "業務日付以前であること", d -> !d.isAfter(businessDate))
            .check(CUSTOMER, "customer.exists", "登録済みの顧客であること", customers::contains)
            .build();
}
```

## 7. 条件で分ける

`when(説明, 条件, 中のルール)` で、条件が成り立つときだけ評価するルールのまとまりを書きます。入れ子にできます。

```java
.when("区分が返品", o -> o.kind() == Kind.RETURN, b -> b
        .required(ORIGINAL_NO, "original-no.required", "返品なら元受注番号が必須")
        .check(ORIGINAL_NO, "original-no.exists", "登録済みの受注であること", registered::contains))
```

条件は、そのままでは失敗した項目に関わらず評価します。条件が項目の値を使うなら、`when(...)` の直後に `.on(項目...)` を付けてください。その項目が失敗しているか値が `null` なら、条件を評価せず、中のルールも評価しません。

```java
.check(CUSTOMER, "customer.exists", "登録済みの顧客であること", customers::containsKey)
.when("顧客が法人", o -> customers.get(o.customerCode()).corporate(), b -> b
        .required(CORPORATE_NO, "corporate-no.required", "法人なら法人番号が必須"))
.on(CUSTOMER)   // 顧客コードがエラーなら、条件（マスタの参照）を評価しない
```

## 8. 評価のしくみ

1 件の対象は、次の順に評価します。

1. ルールを宣言した順に評価します。`when` の中は、その位置で評価します。
2. 重複のルール（`unique`）だけは、ほかのルールのあとに評価します。
3. エラーが 1 件もなければ、重複のルールのキーをセッションに覚えます。

### 8.1 失敗した項目

ある項目にエラーが出たら、その項目に関わる後のルールは評価しません。警告ではそうしません。

```java
.check(ORDER_DATE, "order-date.not-future", "業務日付以前であること", d -> !d.isAfter(businessDate))
.check(ORDER_DATE, "order-date.within-year", "業務日付から 1 年以内であること",
        d -> !d.isBefore(businessDate.minusYears(1)))
.check(ORDER_DATE, "order-date.workday", "営業日であること", bizcal::isWorkday)
```

受注日が未来なら `order-date.not-future` だけが出て、後の 2 つは評価しません。この性質を使うと、前のルールで値の範囲を確かめてから、範囲の外で例外を投げる問い合わせ（業務カレンダーの有効範囲など）を後のルールで行えます。

`rule(...).on(A, B)` がエラーになると、`A` と `B` の両方が失敗した項目になります。

### 8.2 重複の数え方

- 重複を数えるのは、**エラーなしで検査を終えた対象のキーだけ**です。先に来た対象が別の理由でエラーなら、後に来た同じキーの対象は重複になりません（その対象を登録できるようにするため）。
- 警告だけの対象のキーは覚えます。
- キーは `equals`・`hashCode` で比べます。項目の組なら `unique(ID, 説明, 項目1, 項目2…)` を使います。
- セッションどうしは独立しています。別のセッションとは、覚えたキーを共有しません。

| 順 | 受注番号 | ほかのエラー | 結果 |
| --- | --- | --- | --- |
| 1 | A001 | 金額が 0 | `amount.positive`（A001 は覚えない） |
| 2 | A001 | なし | 違反なし（A001 を覚える） |
| 3 | A001 | なし | `order-no.unique` |

## 9. 違反を使う

### 9.1 違反の中身

| 構成要素 | 内容 |
| --- | --- |
| `ruleId` | ルールの ID |
| `fields` | 違反に関わる項目名（ルールの項目の順）。項目に結びつかないルールでは空 |
| `severity` | `ERROR` または `WARNING`。`isError()` でも確かめられる |
| `message` | メッセージ |
| `value` | 違反の値。`check` は項目の値、重複のルールはキー。`rule`・`required` では `null` |

`Violation.hasErrors(violations)` で、一覧にエラーがあるか（対象を処理しないか）を確かめます。

違反は対象の位置（CSV の行番号など）を持ちません。呼び出し側で、行と違反の一覧を組にして扱ってください。

### 9.2 メッセージの形

| 種類 | メッセージ |
| --- | --- |
| `check` | `{表示名}が条件（{説明}）に合いません: {値}` |
| `rule` | `{表示名}が条件（{説明}）に合いません`（項目がなければ `条件（{説明}）に合いません`） |
| `required` | `{表示名}がありません（{説明}）` |
| `unique` | `{表示名}が条件（{説明}）に合いません: {キー}`（項目がなければ `条件（{説明}）に合いません: {キー}`） |

表示名は、関わる項目の表示名を `・` でつないだものです（例：`開始日・終了日が条件（…）に合いません`）。

メッセージは日本語で固定です。ほかの言語で出したいときは、ルールの ID・違反の値（`value`）・ルールの説明（[13 章](#13-業務チェックの一覧を作る)）から、呼び出し側でメッセージを作ってください。

### 9.3 Bean Validation の結果と一緒に扱う

単項目の検査の結果も、値を持たない 4 引数のコンストラクタで `Violation` に変換すると、NG の理由の出力を 1 か所で扱えます。

```java
Violation v = new Violation(
        path + "." + annotationName,          // ルールの ID（例：amount.NotNull）
        List.of(path), Severity.ERROR, constraintViolation.getMessage());
```

## 10. 定義を再利用する・明細を検査する

### 10.1 同じ型の定義を組み込む

`include(定義)` で、共通のルールの定義をその位置に組み込みます。組み込んだルールは、その位置で宣言したものとして評価します。

```java
static final ValidationSpec<Order> COMMON = ValidationSpec.<Order>builder()
        .required(CUSTOMER, "customer.required", "必須")
        .check(CUSTOMER, "customer.format", "8 桁であること", c -> c.length() == 8)
        .build();

ValidationSpec<Order> spec = ValidationSpec.<Order>builder()
        .include(COMMON)
        .check(AMOUNT, "amount.positive", "正の数であること", a -> a.signum() > 0)
        .build();
```

### 10.2 明細を検査する

`each(明細の項目, 子の定義)` で、明細の各行を子の定義で検査します。

```java
static final Field<Line, String> ITEM = Field.of("itemCode", "商品コード", Line::itemCode);
static final Field<Line, Integer> QTY = Field.of("quantity", "数量", Line::quantity);
static final Field<Order, List<Line>> LINES = Field.of("lines", "明細", Order::lines);

static final ValidationSpec<Line> LINE = ValidationSpec.<Line>builder()
        .required(ITEM, "item.required", "必須")
        .check(QTY, "qty.positive", "正の数であること", q -> q > 0)
        .unique(ITEM, "item.unique", "受注の中で重複しないこと")
        .build();

ValidationSpec<Order> spec = ValidationSpec.<Order>builder()
        .each(LINES, LINE)
        .rule("lines.count", "明細が 100 行以内であること", o -> o.lines().size() <= 100).on(LINES)
        .build();
```

2 行目の数量が 0 なら、次の違反が返ります。

```
ruleId  = qty.positive
fields  = [lines[1].quantity]       （添字は 0 始まり）
message = 明細 2 行目: 数量が条件（正の数であること）に合いません: 0   （行は 1 始まり）
```

- 子の重複のルールは、**親 1 件の中で**数えます（「同じ受注の中で商品が重複しない」）。受注をまたぐ重複は、親の側で `unique(...)` のキーの関数を使って書きます。
- どれかの行にエラーがあれば、親の項目（`lines`）が失敗した項目になります。上の例では、明細にエラーがあれば `lines.count` を評価しません。
- 一覧が `null` なら評価しません。`null` の行は飛ばします。

### 10.3 部分（住所など）を検査する

`include(項目, 子の定義)` で、項目の値（部分の対象）を、その型の定義で検査します。

```java
static final Field<Order, Address> ADDRESS = Field.of("address", "住所", Order::address);

ValidationSpec<Order> spec = ValidationSpec.<Order>builder()
        .include(ADDRESS, ADDRESS_SPEC)   // 違反は address.zip、「住所: 郵便番号が…」の形になる
        .build();
```

部分の対象は親 1 件につき 1 つなので、重複のルールを含む定義は組み込めません。

### 10.4 ルールの ID と接頭辞

子のルールの ID は、そのまま使います。親の定義の ID と重なると、組み立てのときに `IllegalArgumentException` になります。

同じ子の定義を 2 か所で組み込む（請求先住所と配送先住所に同じ住所の定義を使うなど）と ID が重なるので、3 つ目の引数に ID の接頭辞を指定します。子のルールの ID が `接頭辞.ID` になります。

```java
.include(BILLING, ADDRESS_SPEC, "billing")     // billing.zip.format など
.include(SHIPPING, ADDRESS_SPEC, "shipping")   // shipping.zip.format など
.each(LINES, LINE, "lines")                    // lines.item.required など
```

接頭辞は、違反の `ruleId`、ルールの説明（`rules()`）の `id`、ID の重なりの検査のすべてに付きます。

## 11. バッチと Web での使い方

| | バッチ（ファイルの取り込みなど） | Web アプリ（画面の入力・API の要求） |
| --- | --- | --- |
| 定義 | 実行ごとに組み立てる（業務日付・先読みしたマスタを取り込む） | 不変でスレッドセーフなので、アプリ全体で共有してよい。要求ごとに変わる値を取り込むなら、要求ごとに組み立てる |
| セッション | 1 回の実行に 1 つ。行を順に検査する | **要求ごとに 1 つ作る。** スレッドセーフでないので、要求をまたいで共有しない |
| 重複 | 1 ファイルの中の重複 | 1 回の要求の中の重複（明細の行の重複は `each` の子の定義で）。要求をまたいだ重複は、DB の一意制約や、登録済みのキーを見る `check` で検査する |
| 違反 | NG の行を飛ばし、理由を NG ファイルに出す | `fields` で入力の項目に結びつけて画面に出す。エラーがあれば登録しない。警告は確認を求めるなどに使う |
| 判定の例外 | 異常終了 | サーバーの誤り（HTTP 500 など）。入力の誤り（400 など）とは区別する |

## 12. 例外

### 12.1 組み立てのとき

定義の誤りは、組み立てのときに例外になります。

| 例外 | 原因 |
| --- | --- |
| `IllegalArgumentException("ルールの ID が重なっています: …")` | ID が、すでに加えたルール（`when`・組み込みの中を含む）と重なる |
| `IllegalArgumentException("ルールの ID が空です")` など | ID・説明・メッセージ・ID の接頭辞が空白だけ |
| `IllegalStateException("直前がルールではありません")` | 修飾の前にルールがない、または直前が `when`・`include`・`each`（`when` の直後の `on` は可） |
| `IllegalStateException("ルール … には on(...) で項目を示せません")` | 項目が決まっているルール（`check`・`required`・項目を並べる `rule`・`unique`）に `on` を付けた |
| `IllegalArgumentException("項目で組み込む定義に重複のルールがあります: …")` | `include(項目, 定義)` の定義に `unique` がある |

### 12.2 評価のとき

ルールの判定や条件が例外を投げたら、データの誤りではなくプログラムの誤りとして、`ValidationRuleException` を投げます（原因は `getCause()`）。

| メッセージ | 起きた場所 |
| --- | --- |
| `ルール … の判定が例外を投げました` | `check`・`required`・`rule` の判定、`unique` のキーの取り出し |
| `ルール … の項目の取り出しが例外を投げました` | `rule` の、`on` で示した項目の値の取り出し |
| `条件「…」の判定が例外を投げました` | `when` の条件 |
| `条件「…」の項目の取り出しが例外を投げました` | `when` の、`on` で示した項目の値の取り出し |
| `項目 … の取り出しが例外を投げました` | `each`・`include(項目, …)` の子の対象の取り出し |

例外を投げたときは、その対象の評価をやめ、セッションの状態（覚えたキー）は変えません。`Error` は包みません。

## 13. 業務チェックの一覧を作る

`spec.rules()` で、すべてのルールの説明（`RuleDescriptor`）を、宣言した順に得られます。

| 構成要素 | 内容 |
| --- | --- |
| `id` | ルールの ID |
| `kind` | 種類（`CHECK`・`RULE`・`REQUIRED`・`UNIQUE`） |
| `fields` | 関わる項目の**表示名**（子の定義のルールは `明細の商品コード` の形） |
| `conditions` | ルールを囲む `when` の説明（外側から順） |
| `description` | ルールの説明 |
| `severity` | 重さ |

`RuleTable.markdown(spec.rules())` で、そのまま設計書に貼れる Markdown の表になります。

```
| ID | 種類 | 項目 | 条件 | 説明 | 重さ |
|---|---|---|---|---|---|
| order-date.not-future | 値 | 受注日 |  | 業務日付以前であること | エラー |
| order-date.current-month | 値 | 受注日 |  | 業務日付と同じ月であること | 警告 |
| period.order | 関係 | 開始日・終了日 |  | 開始日が終了日以前であること | エラー |
| original-no.required | 必須 | 元受注番号 | 区分が返品 | 返品なら元受注番号が必須 | エラー |
| order-no.unique | 重複 | 受注番号 |  | ファイル内で重複しないこと | エラー |
```

バッチの `help` の出力に使うこともできます。

## 14. 試験での使い方

違反は、メッセージではなく ルールの ID で照合します。試験の補助 `business-validator-assertj` を使うと、簡潔に書けます。

```java
import static cherry.bizval.assertj.ViolationAssertions.assertThatViolations;

@Test
void 金額が0ならエラー() {
    assertThatViolations(spec.newSession().validate(order(BigDecimal.ZERO)))
            .containsExactlyRuleIds("amount.positive")
            .violation("amount.positive").isError().hasFields("amount").hasValue(BigDecimal.ZERO);
}

@Test
void 前月の受注は警告だけ() {
    assertThatViolations(spec.newSession().validate(lastMonthOrder))
            .hasNoErrors()
            .warnings().containsExactlyRuleIds("order-date.current-month");
}
```

| メソッド | 確かめること |
| --- | --- |
| `hasNoViolations()` / `hasNoErrors()` / `hasErrors()` | 違反がない / エラーがない（警告はよい） / エラーがある |
| `containsExactlyRuleIds(...)` | 違反の ID が、この順でちょうどこれだけ |
| `containsRuleIds(...)` / `doesNotContainRuleIds(...)` | これらの ID の違反がある / ない |
| `errors()` / `warnings()` | エラー / 警告だけに絞って続けて照合する |
| `violation(id)` | その ID の違反がちょうど 1 件あり、その違反を続けて照合する |
| `hasFields(...)`・`isError()`・`isWarning()`・`hasValue(...)`・`hasMessage(...)` | 1 件の違反の項目・重さ・値・メッセージ |

失敗したときは、実際の違反の一覧（ID・項目・重さ・メッセージ）をメッセージに出します。

**業務日付を固定する**：定義を組み立てるメソッドに業務日付を引数で渡すようにしておけば（[6.3](#63-実行ごとに変わる値を取り込む)）、試験では固定の日付を渡せます。

## 15. 困ったときは

| 症状 | 原因と対処 |
| --- | --- |
| 期待した違反が出ない | 同じ項目の前のルールがエラーになっていないか（[8.1](#81-失敗した項目)）。値が `null` ではないか（`null` ならルールを評価しない）。`when` の条件や `on` の項目を確かめる |
| 2 件目でも重複にならない | 1 件目が別の理由でエラーになっていないか（エラーの対象のキーは覚えない）。セッションを対象ごとに作り直していないか |
| Web で重複を検出できない | セッションは要求ごとに作るので、要求をまたいだ重複は検出できない。DB の一意制約か、登録済みのキーを見る `check` を使う |
| `rule` の条件で `NullPointerException` から `ValidationRuleException` になる | 条件で使う項目を `on(...)` で示していない。示した項目が `null` なら評価しなくなる。2 項目なら、項目を並べる `rule(項目1, 項目2, …)` を使う |
| `unique` のキーの関数で `ValidationRuleException` になる | `List.of(...)` に `null` を渡している（`List.of` は `null` を受け付けない）。項目の組なら、項目を並べる `unique(ID, 説明, 項目1, 項目2…)` を使う |
| `ルールの ID が重なっています` | 同じ ID を 2 回使っている。`include`・`each` で組み込んだ定義の ID も含む。同じ子の定義を 2 か所で使うときは、ID の接頭辞を指定する（[10.4](#104-ルールの-id-と接頭辞)） |
| `直前がルールではありません` | `warning()`・`message(...)` を `when`・`include`・`each` の直後に付けた。修飾は中のルールに付ける |
| `ルール … には on(...) で項目を示せません` | `check`・`required`・項目の `unique` は項目が決まっている。項目間の関係なら `rule(...).on(...)` を使う |
| NullAway などで、`rule` の条件の中の `@Nullable` の値の参照を警告される | `on(...)` で示した項目は `null` でないときだけ評価されるが、静的検査には伝わらない。2 項目なら項目を並べる `rule(項目1, 項目2, …)` を使う。3 項目以上なら `Objects.requireNonNull` を挟むか、警告を抑止する |

## 16. 対象外のこと

- 単項目の形の検査（型の変換、桁数、書式など）。Bean Validation などを使ってください
- 対象の位置（CSV の行番号など）の管理
- メッセージの多言語化（材料は違反の値とルールの説明から得られます）
- 永続化・DB・ファイル・フレームワーク（Spring など）との連携
- 並行な検査（セッションはスレッドセーフではありません。定義は共有できます）
