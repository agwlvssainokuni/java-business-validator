/*
 * Copyright 2026 agwlvssainokuni
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package cherry.bizval;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

/**
 * 検査の定義（{@link ValidationSpec}）を組み立てる。
 *
 * <p>ルールは宣言した順に評価する。修飾（{@link #on}・{@link #warning()}・{@link #message(String)}）は、直前に加えたルールにかかる。
 *
 * <pre>{@code
 * ValidationSpec<Trade> spec = ValidationSpec.<Trade>builder()
 *         .check(TRADE_DATE, "trade-date.workday", "営業日であること", bizcal::isWorkday)
 *         .rule("period.order", "開始日が終了日以前であること", t -> !t.from().isAfter(t.to())).on(FROM, TO)
 *         .when("区分が返品", t -> t.kind() == Kind.RETURN, b -> b
 *                 .required(ORIGINAL_NO, "return.original-no", "返品なら元伝票番号が必須"))
 *         .check(TRADE_DATE, "trade-date.current-month", "当月であること", ...).warning()
 *         .unique(TRADE_NO, "trade-no.unique", "ファイル内で重複しないこと")
 *         .build();
 * }</pre>
 *
 * @param <T> 検査の対象の型
 */
public final class ValidationSpecBuilder<T> {

    /** ルールの ID（入れ子の {@code when} の中と共有して、重なりを検出する）。 */
    private final Set<String> ids;
    private final List<Node<T>> nodes = new ArrayList<>();

    ValidationSpecBuilder() {
        this(new HashSet<>());
    }

    private ValidationSpecBuilder(Set<String> ids) {
        this.ids = ids;
    }

    /**
     * 1 項目の値を検査するルールを加える。値が {@code null} なら評価しない。
     *
     * @param field 項目
     * @param id ルールの ID
     * @param description ルールの説明（メッセージに出す。「〜であること」の形で書く）
     * @param test 値が条件に合うか
     * @param <V> 値の型
     * @return この Builder
     */
    public <V> ValidationSpecBuilder<T> check(Field<T, V> field, String id, String description, Predicate<? super V> test) {
        return add(Rule.check(field, id, description, test));
    }

    /**
     * 対象全体を検査するルール（項目間の関係など）を加える。関わる項目は直後の {@link #on} で示す。
     * 関わる項目のどれかの値が {@code null} なら評価しない。
     *
     * @param id ルールの ID
     * @param description ルールの説明
     * @param test 対象が条件に合うか
     * @return この Builder
     */
    public ValidationSpecBuilder<T> rule(String id, String description, Predicate<? super T> test) {
        return add(Rule.rule(id, description, test));
    }

    /**
     * 2 つの項目の関係を検査するルールを加える。関わる項目は {@code first}・{@code second}（この順）。
     * どちらかの値が {@code null} なら評価しない。条件には、{@code null} でない値を渡す。
     *
     * <pre>{@code
     * .rule(FROM, TO, "period.order", "開始日が終了日以前であること", (from, to) -> !from.isAfter(to))
     * }</pre>
     *
     * <p>種類は {@link RuleKind#RULE}。項目が決まっているので、{@link #on} は付けられない。
     *
     * @param first 1 つ目の項目
     * @param second 2 つ目の項目
     * @param id ルールの ID
     * @param description ルールの説明
     * @param test 2 つの値が条件に合うか
     * @param <A> 1 つ目の値の型
     * @param <B> 2 つ目の値の型
     * @return この Builder
     */
    public <A, B> ValidationSpecBuilder<T> rule(Field<T, A> first, Field<T, B> second, String id, String description,
            BiPredicate<? super A, ? super B> test) {
        return add(Rule.rule(first, second, id, description, test));
    }

    /**
     * 値があることを検査するルールを加える（業務で決まる必須。条件付きの必須は {@link #when} の中で使う）。
     *
     * @param field 項目
     * @param id ルールの ID
     * @param description ルールの説明
     * @return この Builder
     */
    public ValidationSpecBuilder<T> required(Field<T, ?> field, String id, String description) {
        return add(Rule.required(field, id, description));
    }

    /**
     * 検査した対象の間で、項目の値が重ならないことを検査するルールを加える。
     *
     * <p>重複の判定に使うのは、エラーなしで検査を終えた対象の値だけ（先に来た対象が別の理由でエラーなら、後の対象は重複にしない）。
     * 重複のルールは、ほかのルールのあとに評価する。値が {@code null} なら評価しない。
     *
     * @param field 項目
     * @param id ルールの ID
     * @param description ルールの説明
     * @return この Builder
     */
    public ValidationSpecBuilder<T> unique(Field<T, ?> field, String id, String description) {
        return add(Rule.unique(field, id, description));
    }

    /**
     * 検査した対象の間で、キーが重ならないことを検査するルールを加える（複数の項目の組など）。関わる項目は直後の {@link #on} で示す。
     *
     * @param id ルールの ID
     * @param description ルールの説明
     * @param key 対象からキーを取り出す関数（{@code equals} で比べる。{@code null} なら評価しない）
     * @return この Builder
     * @see #unique(Field, String, String)
     */
    public ValidationSpecBuilder<T> unique(String id, String description, Function<? super T, ?> key) {
        return add(Rule.unique(id, description, key));
    }

    /**
     * 検査した対象の間で、項目の値の組が重ならないことを検査するルールを加える。関わる項目は並べた項目（この順）。
     *
     * <pre>{@code
     * .unique("customer-date.unique", "顧客と受注日の組が重複しないこと", CUSTOMER, ORDER_DATE)
     * }</pre>
     *
     * <p>キーは項目の値の組（{@link List}。違反の値もこの組）。どれかの値が {@code null} なら評価しない（覚えもしない）。
     * 項目が決まっているので、{@link #on} は付けられない。
     *
     * @param id ルールの ID
     * @param description ルールの説明
     * @param first 1 つ目の項目
     * @param rest 2 つ目以降の項目
     * @return この Builder
     * @see #unique(String, String, Function)
     */
    @SafeVarargs
    @SuppressWarnings("NullableProblems") // 項目の一覧の受け渡しを IntelliJ が誤検知する（NullAway の JSpecify モードでは問題ない）
    public final ValidationSpecBuilder<T> unique(String id, String description, Field<T, ?> first, Field<T, ?>... rest) {
        Objects.requireNonNull(first, "first");
        // 可変引数の配列をほかのメソッドに渡すと javac が警告する（-Xlint:varargs）ので、1 つずつ写す
        List<Field<T, ?>> fields = new ArrayList<>(rest.length + 1);
        fields.add(first);
        for (Field<T, ?> field : rest) {
            fields.add(Objects.requireNonNull(field, "rest"));
        }
        return add(Rule.unique(id, description, fields));
    }

    /**
     * 条件が成り立つときだけ評価するルールのまとまりを加える。
     *
     * @param description 条件の説明
     * @param condition 条件
     * @param body まとまりの中のルールを加える処理
     * @return この Builder
     */
    @SuppressWarnings("NullableProblems") // 項目の一覧の受け渡しを IntelliJ が誤検知する（NullAway の JSpecify モードでは問題ない）
    public ValidationSpecBuilder<T> when(
            String description, Predicate<? super T> condition, Consumer<ValidationSpecBuilder<T>> body) {
        Objects.requireNonNull(description, "description");
        Objects.requireNonNull(condition, "condition");
        ValidationSpecBuilder<T> child = new ValidationSpecBuilder<>(ids);
        body.accept(child);
        nodes.add(new Node.When<>(description, condition, List.of(), child.nodes));
        return this;
    }

    /**
     * ほかの定義のルールを、この位置に組み込む（共通のルールの再利用）。
     *
     * <p>組み込んだルールは、ここで宣言したものとして評価し、{@link ValidationSpec#rules()} にも並ぶ。
     * 組み込んだルールの ID は、この定義のルールの ID と重なってはならない。
     * 組み込んだルールは 1 つのまとまりとして扱うので、直後に修飾（{@link #on}・{@link #warning()}・{@link #message(String)}）は付けられない。
     *
     * @param spec 組み込む定義
     * @return この Builder
     * @throws IllegalArgumentException ルールの ID が重なる場合
     */
    public ValidationSpecBuilder<T> include(ValidationSpec<T> spec) {
        Objects.requireNonNull(spec, "spec");
        return addAll(spec.nodes(), new Node.Group<>(spec.nodes()));
    }

    /**
     * 項目の値（部分の対象）を、その型の定義で検査する（住所など、複数の対象に共通する部分の再利用）。
     *
     * <p>値が {@code null}、または項目がすでに失敗した項目なら評価しない。部分の違反は、項目名を
     * {@code 項目名.部分の項目名}、メッセージを {@code 表示名: 部分のメッセージ} にして返す
     * （部分のルールに項目がなければ、項目名は {@code 項目名}）。部分にエラーがあれば、項目を失敗した項目にする。
     * 部分の対象は親 1 件につき 1 つなので、重複のルールを含む定義は組み込めない。
     *
     * @param field 部分の対象を取り出す項目
     * @param spec 部分の定義
     * @param <C> 部分の対象の型
     * @return この Builder
     * @throws IllegalArgumentException ルールの ID が重なる、または定義に重複のルールがある場合
     */
    public <C> ValidationSpecBuilder<T> include(Field<T, ? extends C> field, ValidationSpec<C> spec) {
        return includePart(field, spec, null);
    }

    /**
     * 項目の値（部分の対象）を、その型の定義で検査する。部分のルールの ID に接頭辞を付ける
     * （同じ部分の定義を、複数の項目に組み込むため。例：請求先住所と配送先住所）。
     *
     * <p>部分のルールの ID は {@code idPrefix + "." + 部分のルールの ID} になる（違反の ID・ルールの説明・ID の重なりの検査のすべて）。
     * ほかは {@link #include(Field, ValidationSpec)} と同じ。
     *
     * @param field 部分の対象を取り出す項目
     * @param spec 部分の定義
     * @param idPrefix ID の接頭辞
     * @param <C> 部分の対象の型
     * @return この Builder
     * @throws IllegalArgumentException 接頭辞が空、ルールの ID が重なる、または定義に重複のルールがある場合
     */
    public <C> ValidationSpecBuilder<T> include(Field<T, ? extends C> field, ValidationSpec<C> spec, String idPrefix) {
        return includePart(field, spec, requireIdPrefix(idPrefix));
    }

    private <C> ValidationSpecBuilder<T> includePart(
            Field<T, ? extends C> field, ValidationSpec<C> spec, @Nullable String idPrefix) {
        Objects.requireNonNull(field, "field");
        Objects.requireNonNull(spec, "spec");
        for (RuleDescriptor rule : spec.rules()) {
            if (rule.kind() == RuleKind.UNIQUE) {
                throw new IllegalArgumentException("項目で組み込む定義に重複のルールがあります: " + rule.id());
            }
        }
        Nested<T, C> nested = Nested.part(field, spec, idPrefix);
        return addAll(List.of(nested), nested);
    }

    /**
     * 明細（子の対象の一覧）の各行を、子の定義で検査する。
     *
     * <p>一覧が {@code null}、または項目がすでに失敗した項目なら評価しない（{@code null} の行は飛ばす）。
     * 親の対象 1 件ごとに子のセッションを作るので、子の重複のルールは親 1 件の中で数える。
     * 子の違反は、項目名を {@code 項目名[添字].子の項目名}（添字は 0 始まり）、メッセージを
     * {@code 表示名 n 行目: 子のメッセージ}（n は 1 始まり）にして返す（子のルールに項目がなければ、項目名は
     * {@code 項目名[添字]}）。どれかの行にエラーがあれば、項目を失敗した項目にする。
     *
     * @param field 明細の一覧を取り出す項目
     * @param spec 子の定義
     * @param <C> 子の対象の型
     * @return この Builder
     * @throws IllegalArgumentException ルールの ID が重なる場合
     */
    public <C> ValidationSpecBuilder<T> each(Field<T, ? extends List<? extends @Nullable C>> field, ValidationSpec<C> spec) {
        return addEach(field, spec, null);
    }

    /**
     * 明細（子の対象の一覧）の各行を、子の定義で検査する。子のルールの ID に接頭辞を付ける
     * （同じ子の定義を、複数の項目に組み込むため）。
     *
     * <p>子のルールの ID は {@code idPrefix + "." + 子のルールの ID} になる（違反の ID・ルールの説明・ID の重なりの検査のすべて）。
     * ほかは {@link #each(Field, ValidationSpec)} と同じ。
     *
     * @param field 明細の一覧を取り出す項目
     * @param spec 子の定義
     * @param idPrefix ID の接頭辞
     * @param <C> 子の対象の型
     * @return この Builder
     * @throws IllegalArgumentException 接頭辞が空、またはルールの ID が重なる場合
     */
    public <C> ValidationSpecBuilder<T> each(
            Field<T, ? extends List<? extends @Nullable C>> field, ValidationSpec<C> spec, String idPrefix) {
        return addEach(field, spec, requireIdPrefix(idPrefix));
    }

    private <C> ValidationSpecBuilder<T> addEach(
            Field<T, ? extends List<? extends @Nullable C>> field, ValidationSpec<C> spec, @Nullable String idPrefix) {
        Objects.requireNonNull(field, "field");
        Objects.requireNonNull(spec, "spec");
        Nested<T, C> nested = Nested.each(field, spec, idPrefix);
        return addAll(List.of(nested), nested);
    }

    private static String requireIdPrefix(String idPrefix) {
        Objects.requireNonNull(idPrefix, "ID の接頭辞");
        if (idPrefix.isBlank()) {
            throw new IllegalArgumentException("ID の接頭辞が空です");
        }
        return idPrefix;
    }

    /**
     * 直前のルールか {@code when} のまとまりに関わる項目を示す（ルールは {@link #rule} と、キーの関数で作った
     * {@link #unique(String, String, Function)} だけ）。
     *
     * <p>{@code when} では、示した項目のどれかが失敗した項目か、値が {@code null} なら、条件を評価せず、中のまとまりを評価しない。
     *
     * @param fields 関わる項目
     * @return この Builder
     * @throws IllegalStateException 直前がルールでも {@code when} でもない、または項目を示せないルールの場合
     */
    @SafeVarargs
    @SuppressWarnings({"NullableProblems", "ManualArrayToCollectionCopy", "UseBulkOperation"}) // 項目の一覧の受け渡しを IntelliJ が誤検知する（NullAway の JSpecify モードでは問題ない）。写し方は下のコメント
    public final ValidationSpecBuilder<T> on(Field<T, ?>... fields) {
        // 可変引数の配列をほかのメソッドに渡すと javac が警告する（-Xlint:varargs）ので、1 つずつ写す
        List<Field<T, ?>> list = new ArrayList<>(fields.length);
        for (Field<T, ?> field : fields) {
            list.add(field);
        }
        if (!nodes.isEmpty() && nodes.getLast() instanceof Node.When<T> when) {
            nodes.set(nodes.size() - 1, when.withFields(list));
            return this;
        }
        Rule<T> last = last();
        if (!last.fieldsReplaceable) {
            throw new IllegalStateException("ルール " + last.id + " には on(...) で項目を示せません");
        }
        return replaceLast(last.withFields(list));
    }

    /**
     * 直前のルールを警告にする。警告の対象は処理する。
     *
     * @return この Builder
     * @throws IllegalStateException 直前がルールでない場合
     */
    public ValidationSpecBuilder<T> warning() {
        return replaceLast(last().withSeverity(Severity.WARNING));
    }

    /**
     * 直前のルールのメッセージを指定する（既定は、項目の表示名と説明から作る）。
     *
     * @param message メッセージ
     * @return この Builder
     * @throws IllegalStateException 直前がルールでない場合
     */
    public ValidationSpecBuilder<T> message(String message) {
        return replaceLast(last().withMessage(message));
    }

    /**
     * 検査の定義を作る。
     *
     * @return 検査の定義
     */
    public ValidationSpec<T> build() {
        return new ValidationSpec<>(nodes);
    }

    /** 要素の中のルールの ID を確かめてから、要素を加える。ID が重なれば何も加えない。 */
    private ValidationSpecBuilder<T> addAll(List<Node<T>> contents, Node<T> node) {
        List<String> included = new ArrayList<>();
        Node.collectIds(contents, included);
        for (String id : included) {
            if (ids.contains(id)) {
                throw new IllegalArgumentException("ルールの ID が重なっています: " + id);
            }
        }
        ids.addAll(included);
        nodes.add(node);
        return this;
    }

    private ValidationSpecBuilder<T> add(Rule<T> rule) {
        if (!ids.add(rule.id)) {
            throw new IllegalArgumentException("ルールの ID が重なっています: " + rule.id);
        }
        nodes.add(rule);
        return this;
    }

    private Rule<T> last() {
        if (nodes.isEmpty() || !(nodes.getLast() instanceof Rule<T> rule)) {
            throw new IllegalStateException("直前がルールではありません");
        }
        return rule;
    }

    private ValidationSpecBuilder<T> replaceLast(Rule<T> rule) {
        nodes.set(nodes.size() - 1, rule);
        return this;
    }
}
