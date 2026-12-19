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
import java.util.List;
import java.util.Objects;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * ルール。不変。修飾（項目・重さ・メッセージ）を変えるときは、写しを作る。
 *
 * @param <T> 検査の対象の型
 */
@SuppressWarnings("NullableProblems") // 項目の一覧の受け渡しを IntelliJ が誤検知する（NullAway の JSpecify モードでは問題ない）
final class Rule<T> implements Node<T> {

    /** 判定の結果。 */
    record Outcome(boolean passed, @Nullable Object value) {

        static final Outcome PASS = new Outcome(true, null);

        static Outcome fail(@Nullable Object value) {
            return new Outcome(false, value);
        }
    }

    final String id;
    final String description;
    final RuleKind kind;
    final List<Field<T, ?>> fields;
    final Severity severity;
    final @Nullable String message;
    /** CHECK・RULE・REQUIRED の判定。UNIQUE ではキーの取り出し（結果の value がキー）。 */
    private final Function<T, Outcome> probe;
    /** 項目を差し替えられるか（RULE と、キーの関数で作った UNIQUE だけ）。 */
    final boolean fieldsReplaceable;

    private Rule(
            String id,
            String description,
            RuleKind kind,
            List<Field<T, ?>> fields,
            Severity severity,
            @Nullable String message,
            Function<T, Outcome> probe,
            boolean fieldsReplaceable) {
        this.id = requireText(id, "ルールの ID", "ルールの ID が空です");
        this.description = requireText(description, "ルールの説明", "ルールの説明が空です");
        this.kind = kind;
        this.fields = List.copyOf(fields);
        this.severity = severity;
        this.message = message;
        this.probe = probe;
        this.fieldsReplaceable = fieldsReplaceable;
    }

    private static String requireText(String value, String what, String blankMessage) {
        Objects.requireNonNull(value, what);
        if (value.isBlank()) {
            throw new IllegalArgumentException(blankMessage);
        }
        return value;
    }

    static <T, V> Rule<T> check(Field<T, V> field, String id, String description, Predicate<? super V> test) {
        Objects.requireNonNull(test, "test");
        return new Rule<>(id, description, RuleKind.CHECK, List.of(field), Severity.ERROR, null, target -> {
            V value = field.get(target);
            if (value == null) {
                return Outcome.PASS;
            }
            return test.test(value) ? Outcome.PASS : Outcome.fail(value);
        }, false);
    }

    static <T> Rule<T> rule(String id, String description, Predicate<? super T> test) {
        Objects.requireNonNull(test, "test");
        return new Rule<>(id, description, RuleKind.RULE, List.of(), Severity.ERROR, null,
                target -> test.test(target) ? Outcome.PASS : Outcome.fail(null), true);
    }

    static <T, A, B> Rule<T> rule(Field<T, A> first, Field<T, B> second, String id, String description,
            BiPredicate<? super A, ? super B> test) {
        Objects.requireNonNull(test, "test");
        return new Rule<>(id, description, RuleKind.RULE, List.of(first, second), Severity.ERROR, null, target -> {
            // 値が null なら評価しない（セッションが先に確かめる）
            A a = Objects.requireNonNull(first.get(target));
            B b = Objects.requireNonNull(second.get(target));
            return test.test(a, b) ? Outcome.PASS : Outcome.fail(null);
        }, false);
    }

    static <T> Rule<T> required(Field<T, ?> field, String id, String description) {
        return new Rule<>(id, description, RuleKind.REQUIRED, List.of(field), Severity.ERROR, null,
                target -> field.get(target) == null ? Outcome.fail(null) : Outcome.PASS, false);
    }

    static <T> Rule<T> unique(Field<T, ?> field, String id, String description) {
        return new Rule<>(id, description, RuleKind.UNIQUE, List.of(field), Severity.ERROR, null,
                target -> Outcome.fail(field.get(target)), false);
    }

    static <T> Rule<T> unique(String id, String description, Function<? super T, ?> key) {
        Objects.requireNonNull(key, "key");
        return new Rule<>(id, description, RuleKind.UNIQUE, List.of(), Severity.ERROR, null,
                target -> Outcome.fail(key.apply(target)), true);
    }

    static <T> Rule<T> unique(String id, String description, List<Field<T, ?>> fields) {
        return new Rule<>(id, description, RuleKind.UNIQUE, fields, Severity.ERROR, null, target -> {
            List<Object> key = new ArrayList<>(fields.size());
            for (Field<T, ?> field : fields) {
                Object value = field.get(target);
                if (value == null) {
                    return Outcome.fail(null);
                }
                key.add(value);
            }
            return Outcome.fail(List.copyOf(key));
        }, false);
    }

    Rule<T> withFields(List<Field<T, ?>> newFields) {
        return new Rule<>(id, description, kind, newFields, severity, message, probe, fieldsReplaceable);
    }

    Rule<T> withSeverity(Severity newSeverity) {
        return new Rule<>(id, description, kind, fields, newSeverity, message, probe, fieldsReplaceable);
    }

    Rule<T> withMessage(String newMessage) {
        return new Rule<>(id, description, kind, fields, severity, requireText(newMessage, "メッセージ", "メッセージが空です"), probe,
                fieldsReplaceable);
    }

    /** 判定する（UNIQUE ではキーを取り出す）。判定が例外を投げたら {@link ValidationRuleException} にする。 */
    Outcome probe(T target) {
        try {
            return probe.apply(target);
        } catch (RuntimeException e) {
            throw new ValidationRuleException("ルール " + id + " の判定が例外を投げました", e);
        }
    }

    /** 関わる項目のどれかの値が null か。 */
    boolean anyFieldNull(T target) {
        try {
            return fields.stream().anyMatch(field -> field.get(target) == null);
        } catch (RuntimeException e) {
            throw new ValidationRuleException("ルール " + id + " の項目の取り出しが例外を投げました", e);
        }
    }

    /** 違反を作る。 */
    Violation violation(@Nullable Object value) {
        return new Violation(id, fields.stream().map(Field::name).toList(), severity, message(value), value);
    }

    private String message(@Nullable Object value) {
        if (message != null) {
            return message;
        }
        String labels = fields.stream().map(Field::label).collect(Collectors.joining("・"));
        String subject = labels.isEmpty() ? "" : labels + "が";
        return switch (kind) {
            case REQUIRED -> labels + "がありません（" + description + "）";
            case CHECK, UNIQUE -> subject + "条件（" + description + "）に合いません: " + value;
            case RULE -> subject + "条件（" + description + "）に合いません";
        };
    }

    RuleDescriptor describe(List<String> conditions) {
        return new RuleDescriptor(id, kind, fields.stream().map(Field::label).toList(), conditions, description, severity);
    }
}
