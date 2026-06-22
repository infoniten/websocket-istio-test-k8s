package com.pivotService.livebook;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Базовый парсер. Он поддерживает условия вида:
 * Trade.portfolioId==6052
 * Trade.portfolioId>=100 AND Trade.status=="ACTIVE"
 */
@Component
public class LiveBookFilterParser {

    private static final Pattern SIMPLE_CONDITION = Pattern.compile(
            "\\s*(?<path>[A-Za-z_][A-Za-z0-9_.]*[A-Za-z_][A-Za-z0-9_.]*)\\s*" +
            "(?<op>==|!=|>=|<=|>|<)\\s*" +
            "(?<value>.+?)\\s*"
    );

    public List<ParsedFilterCondition> parse(String filter) {
        if (filter == null || filter.isBlank()) {
            return List.of();
        }

        List<String> conditionStrings = splitByLogicalOperators(filter);
        List<ParsedFilterCondition> result = new ArrayList<>();

        for (String conditionString : conditionStrings) {
            Matcher matcher = SIMPLE_CONDITION.matcher(conditionString);

            if (!matcher.matches()) {
                throw new IllegalArgumentException("Invalid filter condition: " + conditionString);
            }

            result.add(new ParsedFilterCondition(
                    matcher.group("path"),
                    matcher.group("op"),
                    matcher.group("value")
            ));
        }

        return result;
    }

    private List<String> splitByLogicalOperators(String filter) {
        // Базовый вариант. Если фильтры станут сложнее, лучше перейти на RSQL/FIQL/parser combinators.
        return List.of(filter.split("(?i)\\s+(?:AND|OR)\\s+"));
    }
}
