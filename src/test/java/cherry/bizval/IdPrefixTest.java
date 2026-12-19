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

import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/** 子の定義を組み込むときの ID の接頭辞。 */
@SuppressWarnings("NonAsciiCharacters") // 試験メソッド名に日本語を使う
class IdPrefixTest {

    record Address(@Nullable String zip) {}

    record Line(@Nullable String item) {}

    record Order(@Nullable Address billing, @Nullable Address shipping, @Nullable List<Line> lines,
            @Nullable List<Line> gifts) {}

    static final Field<Address, String> ZIP = Field.of("zip", "郵便番号", Address::zip);
    static final Field<Line, String> ITEM = Field.of("item", "商品", Line::item);
    static final Field<Order, Address> BILLING = Field.of("billing", "請求先", Order::billing);
    static final Field<Order, Address> SHIPPING = Field.of("shipping", "配送先", Order::shipping);
    static final Field<Order, List<Line>> LINES = Field.of("lines", "明細", Order::lines);
    static final Field<Order, List<Line>> GIFTS = Field.of("gifts", "贈答品", Order::gifts);

    static final ValidationSpec<Address> ADDRESS = ValidationSpec.<Address>builder()
            .required(ZIP, "zip.required", "必須")
            .build();

    static final ValidationSpec<Line> LINE = ValidationSpec.<Line>builder()
            .required(ITEM, "item.required", "必須")
            .unique(ITEM, "item.unique", "重複しないこと")
            .build();

    final ValidationSpec<Order> spec = ValidationSpec.<Order>builder()
            .include(BILLING, ADDRESS, "billing")
            .include(SHIPPING, ADDRESS, "shipping")
            .each(LINES, LINE, "lines")
            .each(GIFTS, LINE, "gifts")
            .build();

    @Test
    void 同じ子の定義を複数の項目に組み込める() {
        Order order = new Order(new Address(null), new Address(null), List.of(new Line(null)),
                List.of(new Line("X"), new Line("X")));
        assertThat(spec.newSession().validate(order)).containsExactly(
                new Violation("billing.zip.required", List.of("billing.zip"), Severity.ERROR, "請求先: 郵便番号がありません（必須）"),
                new Violation("shipping.zip.required", List.of("shipping.zip"), Severity.ERROR, "配送先: 郵便番号がありません（必須）"),
                new Violation("lines.item.required", List.of("lines[0].item"), Severity.ERROR, "明細 1 行目: 商品がありません（必須）"),
                new Violation("gifts.item.unique", List.of("gifts[1].item"), Severity.ERROR,
                        "贈答品 2 行目: 商品が条件（重複しないこと）に合いません: X", "X"));
    }

    @Test
    void ルールの説明() {
        assertThat(spec.rules()).extracting(RuleDescriptor::id).containsExactly(
                "billing.zip.required", "shipping.zip.required", "lines.item.required", "lines.item.unique",
                "gifts.item.required", "gifts.item.unique");
    }

    @Test
    void 接頭辞を付けたIDで重なりを検査する() {
        assertThatThrownBy(() -> ValidationSpec.<Order>builder()
                .include(BILLING, ADDRESS, "a").include(SHIPPING, ADDRESS, "a"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("ルールの ID が重なっています: a.zip.required");
        assertThatThrownBy(() -> ValidationSpec.<Order>builder()
                .rule("lines.item.unique", "説明", _ -> true).each(LINES, LINE, "lines"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("ルールの ID が重なっています: lines.item.unique");
        // 接頭辞を付けた ID と付けない ID は重ならない
        assertThat(ValidationSpec.<Order>builder().each(LINES, LINE).each(GIFTS, LINE, "gifts").build().rules())
                .extracting(RuleDescriptor::id)
                .containsExactly("item.required", "item.unique", "gifts.item.required", "gifts.item.unique");
    }

    @Test
    @SuppressWarnings({"NullAway", "DataFlowIssue"}) // null を渡したときの例外を確かめるため
    void 接頭辞の検査() {
        ValidationSpecBuilder<Order> b = ValidationSpec.builder();
        assertThatThrownBy(() -> b.include(BILLING, ADDRESS, null))
                .isInstanceOf(NullPointerException.class).hasMessage("ID の接頭辞");
        assertThatThrownBy(() -> b.each(LINES, LINE, " "))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("ID の接頭辞が空です");
        assertThatThrownBy(() -> b.include(BILLING, LINE_LIKE_WITH_UNIQUE, "x"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("項目で組み込む定義に重複のルールがあります: zip.unique");
    }

    static final ValidationSpec<Address> LINE_LIKE_WITH_UNIQUE = ValidationSpec.<Address>builder()
            .unique(ZIP, "zip.unique", "重複しないこと")
            .build();
}
