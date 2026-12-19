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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/** 仕様書の付録 A（使い方の例）。 */
@SuppressWarnings("NonAsciiCharacters") // 試験メソッド名に日本語を使う
class ExamplesTest {

    enum Kind { NORMAL, RETURN }

    record Order(String orderNo, LocalDate orderDate, String customerCode, Kind kind,
            BigDecimal amount, @Nullable String originalNo, @Nullable LocalDate from, @Nullable LocalDate to) {}

    static final Field<Order, String> ORDER_NO = Field.of("orderNo", "受注番号", Order::orderNo);
    static final Field<Order, LocalDate> ORDER_DATE = Field.of("orderDate", "受注日", Order::orderDate);
    static final Field<Order, String> CUSTOMER = Field.of("customerCode", "顧客コード", Order::customerCode);
    static final Field<Order, BigDecimal> AMOUNT = Field.of("amount", "金額", Order::amount);
    static final Field<Order, String> ORIGINAL_NO = Field.of("originalNo", "元受注番号", Order::originalNo);
    static final Field<Order, LocalDate> FROM = Field.of("from", "開始日", Order::from);
    static final Field<Order, LocalDate> TO = Field.of("to", "終了日", Order::to);

    @SuppressWarnings({"NullAway", "DataFlowIssue", "SameParameterValue"}) // 仕様書の例と同じ形にする。from・to は on(FROM, TO) で null でないときだけ評価される
    static ValidationSpec<Order> spec(LocalDate businessDate, Set<String> customers, Set<String> registered) {
        return ValidationSpec.<Order>builder()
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

    static final LocalDate TODAY = LocalDate.of(2026, 12, 20);

    static Order order(String no, LocalDate date, Kind kind) {
        return new Order(no, date, "C001", kind, BigDecimal.TEN, null, null, null);
    }

    @Test
    void バッチでNGの行を飛ばして処理する() {
        ValidationSession<Order> session = spec(TODAY, Set.of("C001"), Set.of("R001")).newSession();
        List<Order> orders = List.of(
                order("A001", TODAY, Kind.NORMAL),
                order("A002", TODAY.plusDays(1), Kind.NORMAL),
                order("A003", LocalDate.of(2026, 11, 30), Kind.NORMAL),
                order("A004", TODAY, Kind.RETURN),
                order("A001", TODAY, Kind.NORMAL),
                order("R001", TODAY, Kind.NORMAL));
        List<List<String>> results = orders.stream()
                .map(o -> session.validate(o).stream().map(v -> v.severity() + ":" + v.ruleId()).toList())
                .toList();
        assertThat(results).containsExactly(
                List.of(),
                // 範囲の外なので、受注日の後のルールは評価しない
                List.of("ERROR:order-date.not-future"),
                List.of("WARNING:order-date.current-month"),
                List.of("ERROR:original-no.required"),
                List.of("ERROR:order-no.unique"),
                List.of("ERROR:order-no.not-registered"));
    }

    @Test
    void ルールの説明の一覧() {
        List<RuleDescriptor> rules = spec(TODAY, Set.of(), Set.of()).rules();
        assertThat(rules).extracting(RuleDescriptor::id).containsExactly(
                "order-date.not-future", "order-date.within-year", "order-date.current-month", "amount.positive",
                "customer.exists", "period.order", "original-no.required", "order-no.not-registered",
                "order-no.unique");
        assertThat(rules.get(6)).isEqualTo(new RuleDescriptor("original-no.required", RuleKind.REQUIRED, List.of("元受注番号"),
                List.of("区分が返品"), "返品なら元受注番号が必須", Severity.ERROR));
    }
}
