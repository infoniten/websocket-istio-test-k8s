package com.pivotService.metadata;

import com.pivotService.metadata.dto.BusinessClassNode;
import com.pivotService.metadata.dto.BusinessField;
import com.pivotService.metadata.dto.BusinessRelation;

import java.util.*;
import java.util.stream.Collectors;

public final class BusinessMetadataRegistry {

    private final Map<String, BusinessClassMetadata> classesBySourceValue;
    private final Map<String, String> classAliases;

    private final Map<String, List<FieldMetadata>> globalFieldsByName;
    private final Map<String, List<FieldMetadata>> globalFieldsByJsonName;

    private BusinessMetadataRegistry(
            Map<String, BusinessClassMetadata> classesBySourceValue,
            Map<String, String> classAliases,
            Map<String, List<FieldMetadata>> globalFieldsByName,
            Map<String, List<FieldMetadata>> globalFieldsByJsonName
    ) {
        this.classesBySourceValue = Map.copyOf(classesBySourceValue);
        this.classAliases = Map.copyOf(classAliases);
        this.globalFieldsByName = deepCopyListMap(globalFieldsByName);
        this.globalFieldsByJsonName = deepCopyListMap(globalFieldsByJsonName);
    }

    public static BusinessMetadataRegistry empty() {
        return new BusinessMetadataRegistry(
                Map.of(),
                Map.of(),
                Map.of(),
                Map.of()
        );
    }

    public static BusinessMetadataRegistry from(Collection<BusinessClassNode> roots) {
        Map<String, BusinessClassMetadata> classes = new LinkedHashMap<>();
        Map<String, String> aliases = new HashMap<>();

        Map<String, List<FieldMetadata>> globalFieldsByName = new LinkedHashMap<>();
        Map<String, List<FieldMetadata>> globalFieldsByJsonName = new LinkedHashMap<>();

        for (BusinessClassNode root : roots) {
            indexNode(
                    root,
                    new LinkedHashMap<>(),
                    new LinkedHashMap<>(),
                    new LinkedHashMap<>(),
                    List.of(),
                    classes,
                    aliases,
                    globalFieldsByName,
                    globalFieldsByJsonName
            );
        }

        return new BusinessMetadataRegistry(
                classes,
                aliases,
                globalFieldsByName,
                globalFieldsByJsonName
        );
    }

    public boolean isEmpty() { return classesBySourceValue.isEmpty(); }

    public Optional<BusinessClassMetadata> findClass(String classKey) {
        if (!hasText(classKey)) {
            return Optional.empty();
        }

        BusinessClassMetadata exact = classesBySourceValue.get(classKey);

        if (exact != null) {
            return Optional.of(exact);
        }

        String sourceValue = classAliases.get(classKey);

        if (sourceValue == null) {
            sourceValue = classAliases.get(classKey.toLowerCase(Locale.ROOT));
        }

        if (sourceValue == null) {
            return Optional.empty();
        }

        return Optional.ofNullable(classesBySourceValue.get(sourceValue));
    }

    public BusinessClassMetadata requireClass(String classKey) {
        return findClass(classKey)
                .orElseThrow(() -> new IllegalArgumentException("Unknown business class: " + classKey));
    }

    /**
     * Глобальный поиск поля для SetViewConfiguration.
     *
     * Сначала ищем по field.name.
     * Если не нашли — ищем по field.jsonName.
     */
    public Optional<FieldMetadata> findGlobalField(String fieldKey) {
        if (!hasText(fieldKey)) {
            return Optional.empty();
        }

        List<FieldMetadata> byName = globalFieldsByName.get(fieldKey);

        if (byName != null && !byName.isEmpty()) {
            return Optional.of(resolveGlobalCandidate(fieldKey, byName));
        }

        List<FieldMetadata> byJsonName = globalFieldsByJsonName.get(fieldKey);

        if (byJsonName != null && !byJsonName.isEmpty()) {
            return Optional.of(resolveGlobalCandidate(fieldKey, byJsonName));
        }

        return Optional.empty();
    }

    public Collection<FieldMetadata> allGlobalFields() {
        return globalFieldsByName.values().stream()
                .flatMap(List::stream)
                .distinct()
                .toList();
    }

    private static void indexNode(
            BusinessClassNode node,
            Map<String, FieldMetadata> inheritedByJsonName,
            Map<String, FieldMetadata> inheritedByName,
            Map<String, BusinessRelation> inheritedRelationsByAlias,
            List<String> ancestors,
            Map<String, BusinessClassMetadata> classes,
            Map<String, String> aliases,
            Map<String, List<FieldMetadata>> globalFieldsByName,
            Map<String, List<FieldMetadata>> globalFieldsByJsonName
    ) {
        String sourceValue = hasText(node.sourceValue()) ? node.sourceValue() : node.name();

        Map<String, FieldMetadata> fieldsByJsonName = new LinkedHashMap<>(inheritedByJsonName);
        Map<String, FieldMetadata> fieldsByName = new LinkedHashMap<>(inheritedByName);

        for (BusinessField field : node.fields()) {
            FieldMetadata metadata = new FieldMetadata(
                    sourceValue,
                    field,
                    FieldKind.from(field.type())
            );

            if (hasText(field.effectiveJsonName())) {
                fieldsByJsonName.put(field.effectiveJsonName(), metadata);

                addGlobalField(
                        globalFieldsByJsonName,
                        field.effectiveJsonName(),
                        metadata
                );
            }

            if (hasText(field.effectiveName())) {
                fieldsByName.put(field.effectiveName(), metadata);

                addGlobalField(
                        globalFieldsByName,
                        field.effectiveName(),
                        metadata
                );
            }
        }

        Map<String, BusinessRelation> relationsByAlias =
                new LinkedHashMap<>(inheritedRelationsByAlias);

        for (BusinessRelation relation : node.relations()) {
            if (hasText(relation.alias())) {
                relationsByAlias.put(relation.alias(), relation);
            }
        }

        BusinessClassMetadata classMetadata = new BusinessClassMetadata(
                node.name(),
                sourceValue,
                fieldsByJsonName,
                fieldsByName,
                relationsByAlias,
                ancestors
        );

        classes.put(sourceValue, classMetadata);

        putAlias(aliases, sourceValue, sourceValue);
        putAlias(aliases, node.name(), sourceValue);

        List<String> childAncestors = new ArrayList<>(ancestors);
        childAncestors.add(sourceValue);

        for (BusinessClassNode child : node.children()) {
            indexNode(
                    child,
                    fieldsByJsonName,
                    fieldsByName,
                    relationsByAlias,
                    childAncestors,
                    classes,
                    aliases,
                    globalFieldsByName,
                    globalFieldsByJsonName
            );
        }
    }

    private static void addGlobalField(
            Map<String, List<FieldMetadata>> index,
            String key,
            FieldMetadata field
    ) {
        if (!hasText(key)) {
            return;
        }

        index.computeIfAbsent(key, ignored -> new ArrayList<>())
                .add(field);
    }

    private static FieldMetadata resolveGlobalCandidate(
            String fieldKey,
            List<FieldMetadata> candidates
    ) {
        FieldMetadata first = candidates.get(0);

        //TODO: Убрал валидацию чтобы собирался SQL
        boolean allCompatible = candidates.stream()
                .allMatch(candidate -> sameFieldDefinition(first, candidate));
        boolean allCompatible2 = true;

        if (allCompatible) {
            return first;
        }

        String candidatesDescription = candidates.stream()
                .map(BusinessMetadataRegistry::describeCandidate)
                .distinct()
                .collect(Collectors.joining("; "));

        throw new IllegalArgumentException(
                "Ambiguous fieldKey '" + fieldKey + "'. Found different field definitions: " +
                candidatesDescription +
                ". Use class-qualified field reference or LiveBook-specific schema."
        );
    }

    private static boolean sameFieldDefinition(FieldMetadata left, FieldMetadata right) {
        return Objects.equals(left.name(), right.name())
                && Objects.equals(left.jsonName(), right.jsonName())
                && left.kind() == right.kind()
                && Objects.equals(left.field().restrictions(), right.field().restrictions());
    }

    private static String describeCandidate(FieldMetadata field) {
        return field.declaredInClass() +
                "." +
                field.name() +
                " jsonName=" +
                field.jsonName() +
                " type=" +
                field.rawType();
    }

    private static void putAlias(
            Map<String, String> aliases,
            String alias,
            String sourceValue
    ) {
        if (!hasText(alias)) {
            return;
        }

        aliases.put(alias, sourceValue);
        aliases.put(alias.toLowerCase(Locale.ROOT), sourceValue);
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static Map<String, List<FieldMetadata>> deepCopyListMap(
            Map<String, List<FieldMetadata>> source
    ) {
        Map<String, List<FieldMetadata>> result = new LinkedHashMap<>();

        for (Map.Entry<String, List<FieldMetadata>> entry : source.entrySet()) {
            result.put(entry.getKey(), List.copyOf(entry.getValue()));
        }

        return Map.copyOf(result);
    }
}
