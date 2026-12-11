package com.taskmanager.dto.request;

import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.List;

/** Shared contract for PATCH request records that detect non-null fields uniformly. */
public sealed interface PatchRequest permits PatchTaskRequest, PatchUserRequest {

    /** Names of non-null record components present in this PATCH payload. */
    default List<String> changedFields() {
        List<String> fields = new ArrayList<>();
        for (RecordComponent component : getClass().getRecordComponents()) {
            try {
                if (component.getAccessor().invoke(this) != null) {
                    fields.add(component.getName());
                }
            } catch (ReflectiveOperationException ex) {
                throw new IllegalStateException("Could not inspect PATCH field " + component.getName(), ex);
            }
        }
        return fields;
    }
}
