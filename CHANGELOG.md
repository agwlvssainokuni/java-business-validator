# 変更履歴

## 0.0.1（2026-12-20）

### 機能

- 2 つの項目の関係を、型付きの値で書くルール：`rule(first, second, id, description, (a, b) -> ...)`。どちらかが null なら評価しない
- 項目の組の重複を、項目を並べて書くルール：`unique(id, description, first, rest...)`。キーは値の組の `List`。どれかが null なら評価しない
- 子の定義を組み込むときの ID の接頭辞：`include(field, spec, idPrefix)`・`each(field, spec, idPrefix)`。同じ子の定義を複数の項目に組み込める

### 付属

- ユーザーガイド（`docs/user-guide.md`）

## 0.0.0（2026-12-20）

最初のリリース。

### 機能

- 検査の定義 `ValidationSpec` を Builder で組み立て、1 回の実行ごとのセッション `ValidationSession` で対象を検査して、違反の一覧（`Violation`）を得る。違反は例外にせず値として返す。ルールの判定が例外を投げたときだけ `ValidationRuleException`
- ルール：1 項目の検査（`check`）、対象全体の検査（`rule` と `on`）、必須（`required`）、対象の間の重複（`unique`。項目、またはキーの関数）
- 修飾：警告（`warning`）、固定のメッセージ（`message`）
- 条件付きのまとまり（`when`）。`on` で条件に関わる項目を示すと、その項目が失敗しているか値が null なら条件を評価しない
- 失敗した項目：ある項目にエラーが出たら、その項目に関わる後のルールを評価しない（連鎖したエラーを出さない）
- 重複は、エラーなしで検査を終えた対象のキーだけを数える。重複のルールはほかのルールのあとに評価する
- 違反の値（`Violation#value`）：`check` の値や重複のキー。メッセージを呼び出し側で作り直すための材料
- 定義の再利用（`include(spec)`）と、子の対象の検査（`include(field, spec)`・`each(field, spec)`）。子の違反は `lines[0].itemCode`・`明細 1 行目: …` の形で親の違反にする
- ルールの説明の一覧（`rules()`・`RuleDescriptor`・`RuleKind`）と、その Markdown の表（`RuleTable`）

### 付属

- テストの補助 `business-validator-assertj`（`cherry.bizval.assertj`）：違反をルールの ID で照合する AssertJ の補助
- 仕様書（`docs/spec.md`）
