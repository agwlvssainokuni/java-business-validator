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
import java.util.Collections;
import java.util.List;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * 子の対象を、子の定義で検査する要素（{@code each} と、項目を指定した {@code include}）。
 *
 * <p>親の対象 1 件ごとに子のセッションを作り、子の対象を順に検査する（子の重複のルールは親 1 件の中で数える）。
 * 子の違反は、項目名に親の項目の位置を付け、メッセージの先頭に位置を付けて、親の違反にする。
 *
 * @param <T> 親の対象の型
 * @param <C> 子の対象の型
 */
final class Nested<T, C> implements Node<T> {

    /** 親の項目（明細の一覧、または部分の対象）。 */
    final Field<T, ?> field;
    /** 明細（一覧）か。true なら位置に添字を付ける。 */
    private final boolean indexed;
    /** 親の対象から子の対象の一覧を取り出す。値がなければ {@code null}。 */
    private final Function<T, @Nullable List<? extends @Nullable C>> children;
    final ValidationSpec<C> spec;
    /** 子のルールの ID に付ける接頭辞。{@code null} なら付けない。 */
    private final @Nullable String idPrefix;

    private Nested(Field<T, ?> field, boolean indexed, Function<T, @Nullable List<? extends @Nullable C>> children,
            ValidationSpec<C> spec, @Nullable String idPrefix) {
        this.field = field;
        this.indexed = indexed;
        this.children = children;
        this.spec = spec;
        this.idPrefix = idPrefix;
    }

    static <T, C> Nested<T, C> each(Field<T, ? extends List<? extends @Nullable C>> field, ValidationSpec<C> spec,
            @Nullable String idPrefix) {
        return new Nested<>(field, true, field::get, spec, idPrefix);
    }

    static <T, C> Nested<T, C> part(Field<T, ? extends C> field, ValidationSpec<C> spec, @Nullable String idPrefix) {
        return new Nested<>(field, false, target -> {
            C value = field.get(target);
            return value == null ? null : Collections.singletonList(value);
        }, spec, idPrefix);
    }

    /** 子のルールの ID を、この定義の中での ID にする（接頭辞があれば {@code 接頭辞.ID}）。 */
    String ruleId(String childId) {
        return idPrefix == null ? childId : idPrefix + "." + childId;
    }

    /**
     * 子の対象を検査し、親の違反にして返す。値がなければ空。
     *
     * @throws ValidationRuleException 項目の取り出し、または子のルールの判定や条件が例外を投げた場合
     */
    List<Violation> validate(T target) {
        List<? extends @Nullable C> list;
        try {
            list = children.apply(target);
        } catch (RuntimeException e) {
            throw new ValidationRuleException("項目 " + field.name() + " の取り出しが例外を投げました", e);
        }
        if (list == null) {
            return List.of();
        }
        ValidationSession<C> session = spec.newSession();
        List<Violation> result = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            C child = list.get(i);
            if (child == null) {
                continue;
            }
            String path = indexed ? field.name() + "[" + i + "]" : field.name();
            String position = indexed ? field.label() + " " + (i + 1) + " 行目: " : field.label() + ": ";
            for (Violation v : session.validate(child)) {
                List<String> fields = v.fields().isEmpty()
                        ? List.of(path)
                        : v.fields().stream().map(name -> path + "." + name).toList();
                result.add(new Violation(ruleId(v.ruleId()), fields, v.severity(), position + v.message(), v.value()));
            }
        }
        return List.copyOf(result);
    }

    /** 子のルールの説明を、親の項目の表示名を付けて返す。 */
    List<RuleDescriptor> describe(List<String> conditions) {
        List<RuleDescriptor> result = new ArrayList<>();
        for (RuleDescriptor r : spec.rules()) {
            List<String> fields = r.fields().isEmpty()
                    ? List.of(field.label())
                    : r.fields().stream().map(label -> field.label() + "の" + label).toList();
            List<String> nested = new ArrayList<>(conditions);
            nested.addAll(r.conditions());
            result.add(new RuleDescriptor(ruleId(r.id()), r.kind(), fields, nested, r.description(), r.severity()));
        }
        return result;
    }
}
