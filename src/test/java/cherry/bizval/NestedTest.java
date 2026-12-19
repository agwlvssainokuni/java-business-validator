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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Arrays;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/** 子の対象の検査（{@code each} と、項目を指定した {@code include}）。 */
@SuppressWarnings({"NullAway", "DataFlowIssue", "NonAsciiCharacters"}) // null を渡したときの例外を確かめるため。試験メソッド名に日本語を使う
class NestedTest {

    record Line(@Nullable String itemCode, int quantity) {}

    record Address(@Nullable String zip, @Nullable String city) {}

    record Order(@Nullable String orderNo, @Nullable List<@Nullable Line> lines, @Nullable Address address) {}

    static final Field<Line, String> ITEM = Field.of("itemCode", "商品コード", Line::itemCode);
    static final Field<Line, Integer> QTY = Field.of("quantity", "数量", Line::quantity);

    static final Field<Address, String> ZIP = Field.of("zip", "郵便番号", Address::zip);
    static final Field<Address, String> CITY = Field.of("city", "市区町村", Address::city);

    static final Field<Order, String> ORDER_NO = Field.of("orderNo", "受注番号", Order::orderNo);
    static final Field<Order, List<@Nullable Line>> LINES = Field.of("lines", "明細", Order::lines);
    static final Field<Order, Address> ADDRESS = Field.of("address", "住所", Order::address);

    static final ValidationSpec<Line> LINE = ValidationSpec.<Line>builder()
            .required(ITEM, "item.required", "必須")
            .check(QTY, "qty.positive", "正の数であること", q -> q > 0)
            .unique(ITEM, "item.unique", "受注の中で重複しないこと")
            .build();

    static final ValidationSpec<Address> ADDR = ValidationSpec.<Address>builder()
            .check(ZIP, "zip.format", "7 桁であること", z -> z.matches("\\d{7}"))
            .required(CITY, "city.required", "必須")
            .build();

    static Order order(@Nullable Line... lines) {
        return new Order("A001", Arrays.asList(lines), null);
    }

    static List<String> ids(List<Violation> violations) {
        return violations.stream().map(Violation::ruleId).toList();
    }

    @Nested
    class Each {

        final ValidationSpec<Order> spec = ValidationSpec.<Order>builder()
                .each(LINES, LINE)
                .rule("lines.count", "明細が 3 行以内であること", o -> o.lines().size() <= 3).on(LINES)
                .build();

        @Test
        void 子の違反を位置付きで返す() {
            List<Violation> violations = spec.newSession().validate(order(new Line("X", 1), new Line("Y", 0)));
            assertThat(violations).containsExactly(new Violation("qty.positive", List.of("lines[1].quantity"),
                    Severity.ERROR, "明細 2 行目: 数量が条件（正の数であること）に合いません: 0", 0));
        }

        @Test
        void 子の重複は親1件の中で数える() {
            ValidationSession<Order> session = spec.newSession();
            assertThat(session.validate(order(new Line("X", 1), new Line("Y", 1), new Line("X", 1))))
                    .containsExactly(new Violation("item.unique", List.of("lines[2].itemCode"), Severity.ERROR,
                            "明細 3 行目: 商品コードが条件（受注の中で重複しないこと）に合いません: X", "X"));
            // 別の親では数えない
            assertThat(session.validate(order(new Line("X", 1)))).isEmpty();
        }

        @Test
        void 子のエラーで親の項目が失敗する() {
            assertThat(ids(spec.newSession().validate(order(null, null, null, new Line(null, 1)))))
                    .containsExactly("item.required");
        }

        @Test
        void 子の警告では親の項目は失敗しない() {
            ValidationSpec<Line> warn = ValidationSpec.<Line>builder()
                    .check(QTY, "qty.small", "10 以下であること", q -> q <= 10).warning()
                    .build();
            ValidationSpec<Order> s = ValidationSpec.<Order>builder()
                    .each(LINES, warn)
                    .rule("lines.count", "明細が 1 行以内であること", o -> o.lines().size() <= 1).on(LINES)
                    .build();
            assertThat(ids(s.newSession().validate(order(new Line("X", 11), new Line("Y", 1)))))
                    .containsExactly("qty.small", "lines.count");
        }

        @Test
        void 親の項目が失敗していれば評価しない() {
            ValidationSpec<Order> s = ValidationSpec.<Order>builder()
                    .rule("lines.count", "明細が 1 行以内であること", o -> o.lines().size() <= 1).on(LINES)
                    .each(LINES, LINE)
                    .build();
            assertThat(ids(s.newSession().validate(order(new Line(null, 0), new Line(null, 0)))))
                    .containsExactly("lines.count");
        }

        @Test
        void 一覧がnullや空なら評価しない_nullの行は飛ばす() {
            ValidationSession<Order> session = spec.newSession();
            assertThat(session.validate(new Order("A", null, null))).isEmpty();
            assertThat(session.validate(new Order("A", List.of(), null))).isEmpty();
            assertThat(session.validate(order(null, new Line("X", 1)))).isEmpty();
        }

        @Test
        void 項目のない子のルールは行の位置を項目名にする() {
            ValidationSpec<Line> noField = ValidationSpec.<Line>builder()
                    .rule("line.ng", "常に NG", _ -> false)
                    .build();
            ValidationSpec<Order> s = ValidationSpec.<Order>builder().each(LINES, noField).build();
            assertThat(s.newSession().validate(order(new Line("X", 1))))
                    .containsExactly(new Violation("line.ng", List.of("lines[0]"), Severity.ERROR,
                            "明細 1 行目: 条件（常に NG）に合いません", null));
            assertThat(s.rules()).containsExactly(new RuleDescriptor("line.ng", RuleKind.RULE, List.of("明細"),
                    List.of(), "常に NG", Severity.ERROR));
        }

        @Test
        void ルールの説明() {
            ValidationSpec<Line> conditional = ValidationSpec.<Line>builder()
                    .when("数量が 2 以上", l -> l.quantity() >= 2, b -> b
                            .required(ITEM, "item.required", "必須"))
                    .build();
            ValidationSpec<Order> s = ValidationSpec.<Order>builder()
                    .when("受注番号がある", o -> o.orderNo() != null, b -> b.each(LINES, conditional))
                    .build();
            assertThat(s.rules()).containsExactly(new RuleDescriptor("item.required", RuleKind.REQUIRED,
                    List.of("明細の商品コード"), List.of("受注番号がある", "数量が 2 以上"), "必須", Severity.ERROR));
        }

        @Test
        void IDの重なり() {
            ValidationSpecBuilder<Order> b = ValidationSpec.<Order>builder().required(ORDER_NO, "item.unique", "必須");
            assertThatThrownBy(() -> b.each(LINES, LINE))
                    .isInstanceOf(IllegalArgumentException.class).hasMessage("ルールの ID が重なっています: item.unique");
            // 何も加えていない
            assertThat(b.build().rules()).extracting(RuleDescriptor::id).containsExactly("item.unique");
            assertThatThrownBy(() -> ValidationSpec.<Order>builder().each(LINES, LINE).required(ORDER_NO, "item.required", "必須"))
                    .isInstanceOf(IllegalArgumentException.class).hasMessage("ルールの ID が重なっています: item.required");
        }

        @Test
        void 例外() {
            Field<Order, List<Line>> boom = Field.of("boom", "爆発", _ -> {
                throw new IllegalStateException("boom");
            });
            ValidationSpec<Order> s = ValidationSpec.<Order>builder().each(boom, LINE).build();
            assertThatThrownBy(() -> s.newSession().validate(order()))
                    .isInstanceOf(ValidationRuleException.class).hasMessage("項目 boom の取り出しが例外を投げました")
                    .hasCauseInstanceOf(IllegalStateException.class);
            ValidationSpec<Line> failing = ValidationSpec.<Line>builder()
                    .rule("line.boom", "例外", _ -> {
                        throw new IllegalStateException("boom");
                    })
                    .build();
            ValidationSpec<Order> s2 = ValidationSpec.<Order>builder().each(LINES, failing).build();
            assertThatThrownBy(() -> s2.newSession().validate(order(new Line("X", 1))))
                    .isInstanceOf(ValidationRuleException.class).hasMessage("ルール line.boom の判定が例外を投げました");
        }

        @Test
        void 修飾とnull() {
            ValidationSpecBuilder<Order> b = ValidationSpec.<Order>builder().each(LINES, LINE);
            assertThatThrownBy(b::warning)
                    .isInstanceOf(IllegalStateException.class).hasMessage("直前がルールではありません");
            assertThatThrownBy(() -> b.on(LINES))
                    .isInstanceOf(IllegalStateException.class).hasMessage("直前がルールではありません");
            assertThatThrownBy(() -> b.each(null, LINE))
                    .isInstanceOf(NullPointerException.class).hasMessage("field");
            assertThatThrownBy(() -> b.each(LINES, null))
                    .isInstanceOf(NullPointerException.class).hasMessage("spec");
        }
    }

    @Nested
    class IncludeByField {

        final ValidationSpec<Order> spec = ValidationSpec.<Order>builder()
                .include(ADDRESS, ADDR)
                .rule("address.area", "対象地域であること", _ -> false).on(ADDRESS)
                .build();

        @Test
        void 部分の違反を項目付きで返す() {
            assertThat(spec.newSession().validate(new Order("A", null, new Address("123", null))))
                    .containsExactly(
                            new Violation("zip.format", List.of("address.zip"), Severity.ERROR,
                                    "住所: 郵便番号が条件（7 桁であること）に合いません: 123", "123"),
                            new Violation("city.required", List.of("address.city"), Severity.ERROR,
                                    "住所: 市区町村がありません（必須）", null));
        }

        @Test
        void 部分にエラーがなければ親のルールを評価する() {
            assertThat(ids(spec.newSession().validate(new Order("A", null, new Address("1234567", "札幌市")))))
                    .containsExactly("address.area");
        }

        @Test
        void 値がnullなら評価しない() {
            ValidationSpec<Order> s = ValidationSpec.<Order>builder().include(ADDRESS, ADDR).build();
            assertThat(s.newSession().validate(new Order("A", null, null))).isEmpty();
        }

        @Test
        void ルールの説明() {
            assertThat(spec.rules()).extracting(RuleDescriptor::id, RuleDescriptor::fields).containsExactly(
                    org.assertj.core.groups.Tuple.tuple("zip.format", List.of("住所の郵便番号")),
                    org.assertj.core.groups.Tuple.tuple("city.required", List.of("住所の市区町村")),
                    org.assertj.core.groups.Tuple.tuple("address.area", List.of("住所")));
        }

        @Test
        void 重複のルールを含む定義は組み込めない() {
            ValidationSpec<Address> withUnique = ValidationSpec.<Address>builder()
                    .unique(ZIP, "zip.unique", "重複しないこと")
                    .build();
            assertThatThrownBy(() -> ValidationSpec.<Order>builder().include(ADDRESS, withUnique))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("項目で組み込む定義に重複のルールがあります: zip.unique");
        }

        @Test
        void nullの引数() {
            ValidationSpecBuilder<Order> b = ValidationSpec.builder();
            assertThatThrownBy(() -> b.include(null, ADDR))
                    .isInstanceOf(NullPointerException.class).hasMessage("field");
            assertThatThrownBy(() -> b.include(ADDRESS, null))
                    .isInstanceOf(NullPointerException.class).hasMessage("spec");
        }
    }
}
