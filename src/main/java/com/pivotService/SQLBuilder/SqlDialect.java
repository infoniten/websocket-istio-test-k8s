package com.pivotService.SQLBuilder;

import com.pivotService.metadata.FieldKind;

public interface SqlDialect {
    String quoteIdentifier(String identifier);
    String literal(String rawValue, FieldKind kind);
    String stringLiteral(String value);
    String aggregationExpression(String aggFunc, String columnExpression);
    String dateGroupExpression(String columnExpression, String groupBy, FieldKind kind);
    String dateGroupLiteral(String rawValue, String groupBy);
    String quoteTablePart(String part);
    String quoteColumnOrAlias(String identifier);
}
