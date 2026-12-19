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

import java.util.Objects;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * 検査の対象の項目。名前・表示名・取り出し方の組。
 *
 * <p>定数で宣言し、ルールの定義で参照する。名前と型の取り違えをコンパイル時に防ぎ、メッセージの表示名を 1 か所で持つ。
 *
 * <pre>{@code
 * static final Field<Trade, LocalDate> TRADE_DATE = Field.of("tradeDate", "取引日", Trade::tradeDate);
 * }</pre>
 *
 * @param name 項目名（違反の項目として返す。同じ対象の項目の間で重ならないこと）
 * @param label 表示名（メッセージに出す）
 * @param getter 対象から値を取り出す関数（値がなければ {@code null} を返す）
 * @param <T> 検査の対象の型
 * @param <V> 値の型
 */
public record Field<T, V>(String name, String label, Function<? super T, ? extends @Nullable V> getter) {

    /**
     * 項目を作る。
     *
     * @throws IllegalArgumentException 名前・表示名が空の場合
     */
    public Field {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(label, "label");
        Objects.requireNonNull(getter, "getter");
        if (name.isBlank()) {
            throw new IllegalArgumentException("項目名が空です");
        }
        if (label.isBlank()) {
            throw new IllegalArgumentException("表示名が空です: " + name);
        }
    }

    /**
     * 項目を作る。
     *
     * @param name 項目名
     * @param label 表示名
     * @param getter 対象から値を取り出す関数
     * @param <T> 検査の対象の型
     * @param <V> 値の型
     * @return 項目
     */
    public static <T, V> Field<T, V> of(String name, String label, Function<? super T, ? extends @Nullable V> getter) {
        return new Field<>(name, label, getter);
    }

    /**
     * 対象から値を取り出す。
     *
     * @param target 検査の対象
     * @return 値。なければ {@code null}
     */
    public @Nullable V get(T target) {
        return getter.apply(target);
    }
}
