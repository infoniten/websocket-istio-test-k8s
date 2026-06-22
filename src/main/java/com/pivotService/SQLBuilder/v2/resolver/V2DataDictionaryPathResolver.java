package com.pivotService.SQLBuilder.v2.resolver;

import com.pivotService.SQLBuilder.v2.livebook.V2ResolvedLiveBookField;
import com.pivotService.metadata.FieldKind;
import com.pivotService.metadata.FieldMetadata;
import com.pivotService.metadata.dto.BusinessClassNode;
import com.pivotService.metadata.dto.BusinessField;
import com.pivotService.metadata.dto.BusinessRelation;

import java.util.*;
import java.util.stream.Collectors;

public class V2DataDictionaryPathResolver {

    private record FieldInfo(
            String declaredInClass,
            BusinessField field
    ) {
        String jsonName() { return field.effectiveJsonName(); }
        String type() { return field.type(); }
    }

    private final Map<String, BusinessClassNode> bySourceValue = new HashMap<>();
    private final Map<BusinessClassNode, BusinessClassNode> parentOf = new IdentityHashMap<>();

    public V2DataDictionaryPathResolver(List<BusinessClassNode> roots) {
        for (BusinessClassNode root : roots) {
            index(root, null);
        }
    }

    public V2ResolvedLiveBookField resolveScalar(String path) {
        List<V2ResolvedLiveBookField> resolved = resolve(path);

        if (resolved.size() != 1) {
            throw new IllegalArgumentException(
                    "Path '" + path + "' resolved to " + resolved.size() +
                            " columns. v2/config currently supports only scalar field paths."
            );
        }

        return resolved.get(0);
    }

    public List<V2ResolvedLiveBookField> resolve(String path) {
        if (path == null || path.isBlank()) {
            throw new IllegalArgumentException("Empty LiveBook field path");
        }

        String[] tokens = path.split("\\.");

        if (tokens.length < 2) {
            throw new IllegalArgumentException("Path must have format Class.field or Class.relation.field: " + path);
        }

        BusinessClassNode current = bySourceValue.get(tokens[0]);

        if (current == null) {
            throw new NoSuchElementException(
                    "No entity with sourceValue='" + tokens[0] + "' for path '" + path + "'"
            );
        }

        List<List<String>> segments = new ArrayList<>();
        List<String> segment = new ArrayList<>();

        BusinessClassNode wholeSetTarget = null;
        FieldInfo leaf = null;

        for (int i = 1; i < tokens.length; i++) {
            String token = tokens[i];
            boolean last = i == tokens.length - 1;

            if (last) {
                FieldInfo field = findFieldInherited(current, token);

                if (field != null) {
                    segment.add(field.jsonName());
                    segments.add(segment);
                    leaf = field;
                    break;
                }

                BusinessRelation embeddedSet = findRelationInherited(current, token);

                if (embeddedSet != null && isEmbeddedSet(embeddedSet)) {
                    segment.add(token);
                    segments.add(segment);

                    BusinessClassNode target = bySourceValue.get(embeddedSet.targetClass());

                    if (target == null) {
                        throw new NoSuchElementException(
                                "No targetClass='" + embeddedSet.targetClass() + "' for path '" + path + "'"
                        );
                    }

                    wholeSetTarget = target;
                    break;
                }

                throw new NoSuchElementException(
                        "Field or embedded_set '" + token + "' was not found in '" +
                                current.sourceValue() + "' for path '" + path + "'"
                );
            }

            BusinessRelation relation = findRelationInherited(current, token);

            if (relation == null) {
                throw new NoSuchElementException(
                        "Relation '" + token + "' was not found in '" +
                                current.sourceValue() + "' for path '" + path + "'"
                );
            }

            segment.add(token);

            if (isEmbeddedSet(relation)) {
                segments.add(segment);
                segment = new ArrayList<>();
            }

            BusinessClassNode next = bySourceValue.get(relation.targetClass());

            if (next == null) {
                throw new NoSuchElementException(
                        "No targetClass='" + relation.targetClass() +
                                "' for relation '" + token + "' in path '" + path + "'"
                );
            }

            current = next;
        }

        if (wholeSetTarget == null) {
            if (leaf == null) {
                throw new IllegalArgumentException("Cannot resolve leaf field for path '" + path + "'");
            }

            return List.of(toSingleResolvedField(path, segments, leaf));
        }

        return resolveTerminalEmbeddedSet(path, segments, wholeSetTarget);
    }

    private V2ResolvedLiveBookField toSingleResolvedField(
            String originalPath,
            List<List<String>> segments,
            FieldInfo leaf
    ) {
        if (segments.size() == 1) {
            List<String> jsonPath = segments.get(0);
            String columnName = String.join(".", jsonPath);

            return toResolvedField(
                    originalPath,
                    columnName,
                    leaf,
                    jsonPath,
                    false
            );
        }

        List<String> firstArray = segments.get(0);
        List<List<String>> inner = new ArrayList<>(segments.subList(1, segments.size()));

        String group = String.join(".", firstArray);
        String subName = inner.stream()
                .flatMap(List::stream)
                .collect(Collectors.joining("."));

        String columnName = group + "." + subName;

        List<String> flatJsonPath = segments.stream()
                .flatMap(List::stream)
                .toList();

        return toResolvedField(
                originalPath,
                columnName,
                leaf,
                flatJsonPath,
                true
        );
    }

    private List<V2ResolvedLiveBookField> resolveTerminalEmbeddedSet(
            String originalPath,
            List<List<String>> segments,
            BusinessClassNode wholeSetTarget
    ) {
        List<String> firstArray = segments.get(0);
        List<List<String>> midInner = new ArrayList<>(segments.subList(1, segments.size()));

        String group = String.join(".", firstArray);

        List<V2ResolvedLiveBookField> result = new ArrayList<>();

        for (FieldInfo fieldInfo : collectInheritedFields(wholeSetTarget)) {
            List<List<String>> inner = new ArrayList<>(midInner);
            inner.add(List.of(fieldInfo.jsonName()));

            String subName = inner.stream()
                    .flatMap(List::stream)
                    .collect(Collectors.joining("."));

            String columnName = group + "." + subName;

            String syntheticPath = originalPath + "." + fieldInfo.jsonName();

            List<String> flatJsonPath = inner.stream()
                    .flatMap(List::stream)
                    .toList();

            result.add(toResolvedField(
                    syntheticPath,
                    columnName,
                    fieldInfo,
                    flatJsonPath,
                    true
            ));
        }

        if (result.isEmpty()) {
            throw new NoSuchElementException(
                    "Target class '" + wholeSetTarget.sourceValue() +
                            "' has no fields for path '" + originalPath + "'"
            );
        }

        return result;
    }

    private V2ResolvedLiveBookField toResolvedField(
            String fieldPath,
            String columnName,
            FieldInfo fieldInfo,
            List<String> jsonPath,
            boolean nested
    ) {
        FieldKind kind = FieldKind.from(fieldInfo.type());

        FieldMetadata metadata = new FieldMetadata(
                fieldInfo.declaredInClass(),
                fieldInfo.field(),
                kind
        );

        return new V2ResolvedLiveBookField(
                fieldPath,
                columnName,
                fieldPath,
                fieldInfo.type(),
                kind,
                metadata,
                List.copyOf(jsonPath),
                nested
        );
    }

    private void index(BusinessClassNode entity, BusinessClassNode parent) {
        if (entity == null) {
            return;
        }

        if (hasText(entity.sourceValue())) {
            bySourceValue.putIfAbsent(entity.sourceValue(), entity);
        }

        if (parent != null) {
            parentOf.put(entity, parent);
        }

        for (BusinessClassNode child : entity.children()) {
            index(child, entity);
        }
    }

    private FieldInfo findFieldInherited(BusinessClassNode entity, String jsonName) {
        for (BusinessClassNode current = entity; current != null; current = parentOf.get(current)) {
            for (BusinessField field : current.fields()) {
                if (jsonName.equals(field.effectiveJsonName())) {
                    String declaredInClass = hasText(current.sourceValue())
                            ? current.sourceValue()
                            : current.name();

                    return new FieldInfo(declaredInClass, field);
                }
            }
        }

        return null;
    }

    private List<FieldInfo> collectInheritedFields(BusinessClassNode entity) {
        LinkedHashMap<String, FieldInfo> result = new LinkedHashMap<>();

        for (BusinessClassNode current = entity; current != null; current = parentOf.get(current)) {
            String declaredInClass = hasText(current.sourceValue())
                    ? current.sourceValue()
                    : current.name();

            for (BusinessField field : current.fields()) {
                result.putIfAbsent(
                        field.effectiveJsonName(),
                        new FieldInfo(declaredInClass, field)
                );
            }
        }

        return new ArrayList<>(result.values());
    }

    private BusinessRelation findRelationInherited(BusinessClassNode entity, String token) {
        for (BusinessClassNode current = entity; current != null; current = parentOf.get(current)) {
            for (BusinessRelation relation : current.relations()) {
                if (relationMatches(relation, token)) {
                    return relation;
                }
            }
        }

        return null;
    }

    private boolean relationMatches(BusinessRelation relation, String token) {
        if (isEmbeddedSet(relation)) {
            return token.equals(relation.name());
        }

        if (hasText(relation.alias())) {
            return token.equals(relation.alias());
        }

        return token.equals(relation.name());
    }

    private boolean isEmbeddedSet(BusinessRelation relation) {
        return "embedded_set".equalsIgnoreCase(relation.type());
    }

    private static boolean hasText(String value) { return value != null && !value.isBlank(); }
}
