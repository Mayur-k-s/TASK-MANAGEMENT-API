package com.taskmanager.dto.request;

import com.taskmanager.exception.unchecked.BadRequestException;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.List;

/** Shared contract for PATCH request records that detect non-null fields uniformly. */
public sealed interface PatchRequest permits PatchTaskRequest, PatchUserRequest {

    /** Returns non-null field names, or throws 400 when all PATCH fields are null. */
    default List<String> requireChangedFields() {
        List<String> fields = changedFields();
        if (fields.isEmpty()) {
            throw new BadRequestException("At least one field must be provided");
        }
        return fields;
    }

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
