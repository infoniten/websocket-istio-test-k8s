package com.pivotService.DataDictionaryPathResolver.metadata;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pivotService.DataDictionaryPathResolver.metadata.model.DataDictionaryTreeEntity;
import com.pivotService.DataDictionaryPathResolver.metadata.model.DataDictionaryTreeEntityFields;
import com.pivotService.DataDictionaryPathResolver.metadata.model.ResolvedFieldOld;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
@Slf4j
public class MetaDataLoader implements ApplicationRunner {

    private final ObjectMapper objectMapper;
    private final Map<String, DataDictionaryTreeEntity> roots = new HashMap<>();
    private final List<DataDictionaryTreeEntity> dataDictionaryTreeEntities = new ArrayList<>();

    public MetaDataLoader(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public void run(ApplicationArguments args) {
        String objectsJson = "[]"; // TODO: replace with actual data dictionary client call
        try {
            dataDictionaryTreeEntities.addAll(objectMapper.readValue(
                    objectsJson,
                    new TypeReference<List<DataDictionaryTreeEntity>>() {}
            ));
            // var resolver = new DataDictionaryPathResolver(dataDictionaryTreeEntities); // TODO: restore when DataDictionaryPathResolver is available
            String s = "";//TODO убрать
            //load(objectsJson);
            log.info("Success loaded metadata");
        } catch (JsonProcessingException e) {
            log.info("Error loaded metadata");
            throw new RuntimeException(e);
        }
    }

    public void load(String json) throws JsonProcessingException {
        List<DataDictionaryTreeEntity> classes = objectMapper.readValue(
                json,
                new TypeReference<List<DataDictionaryTreeEntity>>() {}
        );

        roots.clear();

        for (DataDictionaryTreeEntity dataDictionaryTreeEntity : classes) {
            roots.put(dataDictionaryTreeEntity.sourceValue(), dataDictionaryTreeEntity);
        }
    }

    public ResolvedFieldOld resolveField(String path) {
        String[] parts = path.split("\\.");

        if (parts.length < 2) {
            throw new IllegalArgumentException("Invalid field path: " + path);
        }

        String fieldName = parts[parts.length - 1];

        List<DataDictionaryTreeEntity> classChain = resolveClassChain(parts);

        DataDictionaryTreeEntityFields field = findFieldInChain(classChain, fieldName);

        if (field == null) {
            throw new IllegalArgumentException("Field not found: " + path);
        }

        return new ResolvedFieldOld(path, field);
    }

    private List<DataDictionaryTreeEntity> resolveClassChain(String[] parts) {
        List<DataDictionaryTreeEntity> chain = new ArrayList<>();

        DataDictionaryTreeEntity current = roots.get(parts[0]);

        if (current == null) {
            throw new IllegalArgumentException("Root class not found: " + parts[0]);
        }

        chain.add(current);

        for (int i = 1; i < parts.length - 1; i++) {
            String className = parts[i];

            current = current.children().stream()
                    .filter(child -> child.name().equals(className))
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Class not found: " + className));

            chain.add(current);
        }

        return chain;
    }

    private DataDictionaryTreeEntityFields findFieldInChain(List<DataDictionaryTreeEntity> chain, String fieldName) {
        for (int i = chain.size() - 1; i >= 0; i--) {
            DataDictionaryTreeEntity dataDictionaryTreeEntity = chain.get(i);

            for (DataDictionaryTreeEntityFields field : dataDictionaryTreeEntity.fields()) {
                if (field.name().equals(fieldName)) {
                    return field;
                }
            }
        }

        return null;
    }
}
