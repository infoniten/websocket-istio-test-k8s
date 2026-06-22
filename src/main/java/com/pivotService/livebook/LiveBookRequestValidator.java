package com.pivotService.livebook;

import com.pivotService.metadata.BusinessPathResolver;
import com.pivotService.metadata.FieldKind;
import com.pivotService.metadata.ResolvedFieldPath;
import com.pivotService.validation.FieldValueValidator;
import com.pivotService.validation.ValidationErrors;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;

@Service
public class LiveBookRequestValidator {

    private static final Set<String> EQUALITY_OPERATORS = Set.of("==", "!=");
    private static final Set<String> ORDER_OPERATORS = Set.of(">", "<", ">=", "<=");

    private final BusinessPathResolver pathResolver;
    private final LiveBookFilterParser filterParser;
    private final FieldValueValidator fieldValueValidator;

    public LiveBookRequestValidator(
            BusinessPathResolver pathResolver,
            LiveBookFilterParser filterParser,
            FieldValueValidator fieldValueValidator
    ) {
        this.pathResolver = pathResolver;
        this.filterParser = filterParser;
        this.fieldValueValidator = fieldValueValidator;
    }

    public void validate(CreateLiveBookRequest request) {
        ValidationErrors errors = new ValidationErrors();

        if (request == null) {
            errors.reject("$", "REQUEST_NULL", "Request body is required");
            errors.throwIfAny();
        }

        validateFields(request.fields(), errors);
        validateFilter(request.filter(), errors);

        errors.throwIfAny();
    }

    private void validateFields(List<String> fields, ValidationErrors errors) {
        if (fields == null || fields.isEmpty()) {
            errors.reject("$.fields", "FIELDS_EMPTY", "fields must not be empty");
            return;
        }

        for (int i = 0; i < fields.size(); i++) {
            String fieldPath = fields.get(i);

            if (fieldPath == null || fieldPath.isBlank()) {
                errors.reject("$.fields[" + i + "]", "FIELD_EMPTY", "Field path must not be empty");
                continue;
            }

            try {
                pathResolver.resolveByJsonPath(fieldPath);
            } catch (Exception e) {
                errors.reject("$.fields[" + i + "]", "UNKNOWN_FIELD_PATH", e.getMessage());
            }
        }
    }

    private void validateFilter(String filter, ValidationErrors errors) {
        List<ParsedFilterCondition> conditions;

        try {
            conditions = filterParser.parse(filter);
        } catch (Exception e) {
            errors.reject("$.filter", "INVALID_FILTER_SYNTAX", e.getMessage());
            return;
        }

        for (ParsedFilterCondition condition : conditions) {
            ResolvedFieldPath resolved;

            try {
                resolved = pathResolver.resolveByJsonPath(condition.fieldPath());
            } catch (Exception e) {
                errors.reject("$.filter", "UNKNOWN_FILTER_FIELD", e.getMessage());
                continue;
            }

            validateOperator(resolved, condition.operator(), errors);

            fieldValueValidator.validateLiteral(
                    resolved.field(),
                    condition.rawValue(),
                    "$.filter",
                    errors
            );
        }
    }

    private void validateOperator(
            ResolvedFieldPath resolved,
            String operator,
            ValidationErrors errors
    ) {
        FieldKind kind = resolved.field().kind();

        if (kind == FieldKind.BOOLEAN && !EQUALITY_OPERATORS.contains(operator)) {
            errors.reject(
                    "$.filter",
                    "INVALID_OPERATOR",
                    "Boolean field '" + resolved.originalPath() +
                    "' supports only operators " + EQUALITY_OPERATORS
            );
        }

        if (kind == FieldKind.STRING && ORDER_OPERATORS.contains(operator)) {
            errors.reject(
                    "$.filter",
                    "INVALID_OPERATOR",
                    "String field '" + resolved.originalPath() +
                    "' does not support operator '" + operator + "'"
            );
        }
    }
}
