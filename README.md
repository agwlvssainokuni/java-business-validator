# business-validator

業務上の検査（項目の値の条件、項目間の関係、条件付きの必須、対象の間の重複）を、宣言的に書いて評価するための小さなフレームワーク。
使い方は [ユーザーガイド](docs/user-guide.md)、仕様は [docs/spec.md](docs/spec.md)。

- 検査の定義（`ValidationSpec<T>`）を Builder で組み立てる。定義は不変で、共有してよい。
- 1 回の実行ごとにセッション（`ValidationSession<T>`）を作り、対象を 1 件ずつ検査して、違反の一覧（`List<Violation>`）を得る。
- 違反は例外にせず、値として返す。ルールの判定が例外を投げたときだけ、プログラムの誤りとして `ValidationRuleException` を投げる。
- JDK と JSpecify だけに依存する。

## 使い方

```java
static final Field<Order, LocalDate> ORDER_DATE = Field.of("orderDate", "受注日", Order::orderDate);
static final Field<Order, String> ORDER_NO = Field.of("orderNo", "受注番号", Order::orderNo);
static final Field<Order, LocalDate> FROM = Field.of("from", "開始日", Order::from);
static final Field<Order, LocalDate> TO = Field.of("to", "終了日", Order::to);
static final Field<Order, String> ORIGINAL_NO = Field.of("originalNo", "元受注番号", Order::originalNo);

ValidationSpec<Order> spec = ValidationSpec.<Order>builder()
        .check(ORDER_DATE, "order-date.not-future", "業務日付以前であること", d -> !d.isAfter(businessDate))
        .rule(FROM, TO, "period.order", "開始日が終了日以前であること", (from, to) -> !from.isAfter(to))
        .when("区分が返品", o -> o.kind() == Kind.RETURN, b -> b
                .required(ORIGINAL_NO, "original-no.required", "返品なら元受注番号が必須"))
        .unique(ORDER_NO, "order-no.unique", "ファイル内で重複しないこと")
        .build();

ValidationSession<Order> session = spec.newSession();
for (Order order : orders) {
    List<Violation> violations = session.validate(order);
    if (Violation.hasErrors(violations)) {
        continue; // NG：飛ばして、理由を記録する
    }
    // OK（警告があれば知らせる）：処理する
}
```

評価の規則：

1. ルールは宣言した順に評価する。ただし、重複のルール（`unique`）は、ほかのルールのあとに評価する。
2. ある項目にエラーが出たら、その項目に関わる後のルールは評価しない（警告ではそうしない）。
3. 値が `null` の項目のルールは評価しない（`required` を除く）。
4. `when` の条件が成り立たなければ、中のルールは評価しない。`when(...).on(fields)` で条件に関わる項目を示すと、その項目が失敗しているか値が `null` なら、条件を評価せず中も評価しない。
5. 重複の判定に使うのは、エラーなしで検査を終えた対象のキーだけ。

## 定義の再利用と明細

- `include(spec)`：同じ型の定義のルールを、その位置に組み込む。
- `include(ADDRESS, addressSpec)`：項目の値（部分の対象）を、その型の定義で検査する。違反の項目名は `address.zip`、メッセージは `住所: …`。
- `each(LINES, lineSpec)`：明細の各行を、子の定義で検査する。違反の項目名は `lines[0].itemCode`（添字は 0 始まり）、メッセージは `明細 1 行目: …`。子の重複のルールは親 1 件の中で数える。
- `include(BILLING, addressSpec, "billing")` のように ID の接頭辞を指定すると、子のルールの ID が `billing.…` になり、同じ子の定義を複数の項目に組み込める。

子のどこかにエラーがあれば、親の項目（`address`・`lines`）を失敗した項目にする。

## 業務チェックの一覧

`spec.rules()` でルールの説明（ID・種類・項目・条件・説明・重さ）を宣言した順に得られる。`RuleTable.markdown(spec.rules())` で Markdown の表にできる。

## テストの補助

サブプロジェクト `business-validator-assertj`（`assertj/`、パッケージ `cherry.bizval.assertj`）は、違反をルールの ID で照合する AssertJ の補助。本体の依存を JDK と JSpecify だけに保つため分けている。

```java
import static cherry.bizval.assertj.ViolationAssertions.assertThatViolations;

assertThatViolations(session.validate(order))
        .containsExactlyRuleIds("order-date.not-future", "amount.positive")
        .violation("amount.positive").isError().hasFields("amount").hasValue(BigDecimal.ZERO);
assertThatViolations(session.validate(other)).hasNoErrors().warnings().containsExactlyRuleIds("order-date.current-month");
```

## ビルド

```sh
./gradlew build
```

Java 25。Error Prone と NullAway で静的検査し、ArchUnit で依存（`java..`・`org.jspecify..`・`cherry.bizval..` だけ）を検査する。

ミューテーションテストは `./gradlew pitest`（`build/reports/pitest`）。時間がかかるので `check` には含めず、CI では毎週と手動で実行する。

## ライセンス

[Apache License 2.0](LICENSE)
